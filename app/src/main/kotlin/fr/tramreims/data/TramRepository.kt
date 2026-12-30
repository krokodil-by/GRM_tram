package fr.tramreims.data

import android.util.Log
import fr.tramreims.engine.DepartureBoardBuilder
import fr.tramreims.engine.GeoPoint
import fr.tramreims.engine.StationSearch
import fr.tramreims.engine.StopSelector
import fr.tramreims.engine.nextChangeAfter
import fr.tramreims.engine.summary
import fr.tramreims.gtfs.GtfsFormatException
import fr.tramreims.gtfs.GtfsTimetableReader
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.Timetable
import fr.tramreims.realtime.MalformedFeedException
import fr.tramreims.realtime.RealtimeFeed
import fr.tramreims.realtime.RealtimeFeedReader
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Tout ce que l'application affiche, quel que soit l'écran. */
data class TramState(
    val favorites: List<Favorite> = emptyList(),
    /** Favori affiché ; null seulement si l'utilisateur n'en a aucun. */
    val favorite: Favorite? = favorites.firstOrNull(),
    val automatic: Boolean = true,
    val display: Display = Display(),
    /** Réseau complet et horaires théoriques ; null tant qu'ils n'ont pas été téléchargés. */
    val timetable: Timetable? = null,
    /** Dernière vérification réussie des horaires théoriques auprès du serveur. */
    val timetableCheckedAt: Instant? = null,
    val updatingTimetable: Boolean = false,
    /** Vrai si la dernière tentative de vérification a échoué. */
    val timetableFailed: Boolean = false,
    /** Prochains passages du favori affiché ; null s'ils ne peuvent pas être calculés. */
    val board: DepartureBoard? = null,
    /** Prochains passages des autres arrêts montrés par l'application, par identifiant ; vide pour le widget seul. */
    val others: Map<String, DepartureBoard> = emptyMap(),
    /** Dernière fois que le temps réel affiché a été confirmé comme étant le plus récent. */
    val refreshedAt: Instant? = null,
    val refreshing: Boolean = false,
    val issue: Issue? = null,
) {
    val zone: ZoneId get() = timetable?.zone ?: ZoneId.of("Europe/Paris")

    fun favorite(stationId: String): Favorite? = favorites.find { it.stationId == stationId }

    fun boardOf(stationId: String): DepartureBoard? = if (stationId == favorite?.stationId) board else others[stationId]
}

enum class Issue {
    /** Premier lancement sans connexion : aucun horaire en mémoire. */
    NO_TIMETABLE,

    /** La grille enregistrée ne couvre plus la date du jour. */
    TIMETABLE_EXPIRED,

    /** Aucun favori : première ouverture, ou favoris tous supprimés. */
    NO_FAVORITE,

    /** L'arrêt n'existe plus dans les données du réseau. */
    STOP_REMOVED,

    /** Le flux temps réel n'a pas pu être lu : seuls les horaires théoriques sont affichés. */
    REALTIME_UNAVAILABLE,
}

/**
 * Point central de l'application : charge les données, choisit l'arrêt et publie l'état affiché.
 *
 * [onState] est appelé à chaque changement ; c'est par lui que le widget est redessiné.
 */
class TramRepository(
    private val settings: Settings,
    private val store: TimetableStore,
    private val source: TransitSource,
    private val locate: suspend () -> GeoPoint?,
    private val cacheDirectory: File,
    private val clock: () -> Instant = Instant::now,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val onState: (TramState) -> Unit = {},
) {
    private val _state = MutableStateFlow(
        TramState(settings.favorites, settings.displayed, settings.automatic, settings.display),
    )
    val state: StateFlow<TramState> = _state.asStateFlow()

    private val refreshLock = Mutex()
    private val timetableLock = Mutex()
    private val favoritesLock = Mutex()
    private val realtimeCache = File(cacheDirectory, "temps_reel.pb")

    /** Va de pair avec sa grille : jamais l'une sans l'autre lors d'une mise à jour des horaires. */
    @Volatile private var builder: DepartureBoardBuilder? = null
    @Volatile private var feed: RealtimeFeed? = null
    @Volatile private var feedValidators: Validators? = null
    @Volatile private var refreshedAt: Instant? = null
    @Volatile private var realtimeFailed = false
    @Volatile private var refreshing = false
    @Volatile private var updatingTimetable = false
    @Volatile private var timetableFailedAt: Instant = Instant.EPOCH
    @Volatile private var lastAttempt: Instant = Instant.EPOCH

    /** Vrai tant que l'application est à l'écran : elle montre tous les favoris, et non le seul arrêt du widget. */
    @Volatile var open = false

    /** Arrêt consulté dans l'application, qu'il soit favori ou non : ses passages sont calculés aussi. */
    @Volatile var visited: String? = null

    private val timetable: Timetable? get() = builder?.timetable

    /**
     * Met à jour la position, le temps réel puis l'affichage.
     *
     * Rien n'est téléchargé si la dernière actualisation date de moins de [maxAge]. Dans tous les
     * cas, l'affichage est d'abord recalculé avec les données déjà connues : les minutes sont
     * justes immédiatement, même si le réseau tarde ou manque.
     */
    suspend fun refresh(maxAge: Duration = Duration.ZERO) {
        if (isRecent(maxAge)) return render()
        refreshLock.withLock {
            // Une actualisation concurrente a pu aboutir pendant l'attente du verrou.
            if (isRecent(maxAge)) return@withLock publish()
            lastAttempt = clock()
            loadFromDisk()
            // L'indicateur d'activité n'apparaît que s'il est utile : geste de l'utilisateur, ou
            // données affichées trop anciennes. Les actualisations de routine restent invisibles.
            refreshing = maxAge.isZero || feed?.isFresh(clock()) != true
            publish()
            var completed = false
            try {
                coroutineScope {
                    val located = async { updateStop() }
                    if (!timetableIsUsable() && mayCheckTimetable()) updateTimetable()
                    // Le flux couvre tout le réseau : changer d'arrêt ne demande aucun téléchargement.
                    updateRealtime()
                    if (!located.isCompleted) publish()
                    located.await()
                }
                if (timetableLooksOutdated() && mayCheckTimetable()) {
                    refreshing = false
                    updateTimetable()
                }
                completed = true
            } finally {
                // Interrompue en route, elle reste à faire : la prochaine demande ne doit pas attendre.
                if (!completed) lastAttempt = Instant.EPOCH
                refreshing = false
                publish()
            }
        }
    }

    /** Délai avant que l'affichage ne change ou que les données ne dépassent [maxAge]. */
    fun timeToNextUpdate(maxAge: Duration): Duration {
        val now = clock()
        val change = _state.value.board?.summary()?.nextChangeAfter(now)
        val next = minOf(change ?: Instant.MAX, lastAttempt + maxAge)
        return Duration.between(now, next).coerceIn(MIN_PAUSE, maxOf(maxAge, MIN_PAUSE))
    }

    private fun isRecent(maxAge: Duration): Boolean {
        val age = Duration.between(lastAttempt, clock())
        return !age.isNegative && age < maxAge
    }

    /** Recalcule l'affichage sans aucun accès réseau. */
    suspend fun render() {
        loadFromDisk()
        publish()
    }

    /** Impose un favori, ou revient au plus proche si [favorite] est null. */
    suspend fun choose(favorite: Favorite?) {
        settings.automatic = favorite == null
        if (favorite != null) settings.chosen = favorite
        renderNearest()
    }

    /** Ajoute un favori, à la fin ou à la place [index], ou remplace celui qui concerne le même arrêt. */
    suspend fun save(favorite: Favorite, index: Int? = null) {
        var added = false
        editFavorites { favorites ->
            val existing = favorites.indexOfFirst { it.stationId == favorite.stationId }
            added = existing < 0
            favorites.toMutableList().also {
                if (added) it.add(minOf(index ?: it.size, it.size), favorite) else it[existing] = favorite
            }
        }
        if (added) renderNearest() else render()
    }

    suspend fun delete(favorite: Favorite) {
        editFavorites { favorites -> favorites.filter { it.stationId != favorite.stationId } }
        renderNearest()
    }

    suspend fun setDisplay(display: Display) {
        settings.display = display
        render()
    }

    /** Affiche aussitôt l'état enregistré, puis change d'arrêt si un autre favori est plus proche. */
    private suspend fun renderNearest() {
        render()
        if (settings.automatic) {
            updateStop()
            render()
        }
    }

    private suspend fun editFavorites(edit: (List<Favorite>) -> List<Favorite>) = favoritesLock.withLock {
        val current = settings.favorites
        val edited = edit(current)
        if (edited != current) settings.favorites = edited
    }

    /**
     * Vérifie si une nouvelle grille théorique est disponible.
     *
     * @return faux si la vérification a échoué et mérite d'être retentée.
     */
    suspend fun updateTimetable(): Boolean = timetableLock.withLock {
        loadFromDisk()
        updatingTimetable = true
        publish()
        try {
            downloadTimetable()
        } finally {
            updatingTimetable = false
            publish()
        }
    }

    private suspend fun downloadTimetable(): Boolean =
        withContext(io) {
            // Un nom fixe : si l'application est tuée pendant la lecture, le reste est écrasé au prochain essai.
            val archive = File(cacheDirectory, "horaires.zip")
            try {
                // Sans grille en mémoire, on ignore les jetons pour forcer un téléchargement complet.
                val known = settings.timetableValidators.takeIf { timetable != null }
                val validators = source.downloadTimetable(archive, known)
                if (validators != null) {
                    val updated = GtfsTimetableReader.read(archive)
                    // Une grille publiée en avance ne remplace pas celle qui est encore en vigueur.
                    if (updated.covers(today()) || !timetableIsUsable()) {
                        store.save(updated)
                        // Relue depuis le stockage, la grille n'occupe presque plus de mémoire.
                        use(store.load() ?: updated)
                        settings.timetableValidators = validators
                    }
                }
                settings.timetableCheckedAt = clock()
                true
            } catch (e: IOException) {
                Log.w(TAG, "Horaires théoriques inaccessibles : ${e.message}")
                timetableFailedAt = clock()
                false
            } catch (e: GtfsFormatException) {
                Log.w(TAG, "Horaires théoriques illisibles : ${e.message}")
                timetableFailedAt = clock()
                false
            } finally {
                archive.delete()
            }
        }

    /** Faux si rien de juste ne peut être affiché sans télécharger une nouvelle grille. */
    private fun timetableIsUsable(): Boolean = timetable?.covers(today()) == true

    /**
     * Vrai s'il ne faut pas attendre la vérification quotidienne, réservée au Wi‑Fi : elle n'a pas
     * eu lieu depuis longtemps, ou le temps réel parle de courses inconnues, signe que l'exploitant
     * a publié une nouvelle grille.
     */
    private fun timetableLooksOutdated(): Boolean {
        val timetable = timetable ?: return false
        val checkedAt = settings.timetableCheckedAt ?: return true
        if (Duration.between(checkedAt, clock()) > UNCHECKED_LIMIT) return true
        val trips = feed?.takeIf { it.isFresh(clock()) }?.trips.orEmpty()
        return trips.count { !timetable.hasTrip(it.tripId) } > trips.size / 2
    }

    /** Une grille périmée côté serveur n'est redemandée que de temps en temps. */
    private fun mayCheckTimetable(): Boolean {
        if (timetable == null) return true
        val now = clock()
        val checkedAt = settings.timetableCheckedAt ?: Instant.EPOCH
        return now > checkedAt + RECHECK_PAUSE && now > timetableFailedAt + FAILURE_PAUSE
    }

    private suspend fun updateStop() {
        if (!settings.automatic) return
        val position = locate() ?: return
        settings.chosen = StopSelector.select(settings.chosen, settings.favorites, position)
    }

    private suspend fun updateRealtime() {
        if (timetable == null) return
        withContext(io) {
            realtimeFailed = try {
                source.fetchRealtime(feedValidators)?.let { download ->
                    feed = RealtimeFeedReader.read(download.bytes)
                    feedValidators = download.validators
                    realtimeCache.writeBytes(download.bytes)
                }
                refreshedAt = clock()
                feed?.isFresh(clock()) != true
            } catch (e: IOException) {
                Log.w(TAG, "Temps réel inaccessible : ${e.message}")
                true
            } catch (e: MalformedFeedException) {
                Log.w(TAG, "Temps réel illisible : ${e.message}")
                true
            }
        }
    }

    private suspend fun loadFromDisk() {
        if (timetable != null) return
        withContext(io) {
            val stored = store.load() ?: return@withContext
            use(stored)
            feed = try {
                RealtimeFeedReader.read(realtimeCache.readBytes())
            } catch (_: IOException) {
                null
            } catch (_: MalformedFeedException) {
                null
            }
            refreshedAt = feed?.timestamp
        }
    }

    private suspend fun use(timetable: Timetable) {
        builder = DepartureBoardBuilder(timetable)
        followStations(timetable)
    }

    /** Reporte sur les favoris les changements du réseau : nom, position ou identifiant d'un arrêt. */
    private suspend fun followStations(timetable: Timetable) {
        val chosen = settings.chosen
        editFavorites { favorites ->
            favorites.map { favorite ->
                val station = StationSearch.match(timetable.stations, favorite) ?: return@map favorite
                favorite.copy(
                    stationId = station.id,
                    stationName = station.name,
                    latitude = station.latitude,
                    longitude = station.longitude,
                ).also { if (chosen?.stationId == favorite.stationId) settings.chosen = it }
            }.distinctBy { it.stationId }
        }
    }

    private fun today() = clock().atZone(timetable?.zone ?: _state.value.zone).toLocalDate()

    /** Un seul calcul à la fois : le dernier état publié est toujours le plus récent. */
    @Synchronized
    private fun publish() {
        val now = clock()
        val builder = builder
        val timetable = builder?.timetable
        val favorite = settings.displayed
        val favorites = settings.favorites
        val board = favorite?.let { builder?.board(it.stationId, it, now) }
        val shown = if (open) favorites.map { it.stationId } + listOfNotNull(visited) else emptyList()
        val others = (shown - favorite?.stationId).filterNotNull().distinct().mapNotNull { id ->
            builder?.board(id, favorites.find { it.stationId == id }, now)?.let { id to it }
        }
        val state = TramState(
            favorites = favorites,
            favorite = favorite,
            automatic = settings.automatic,
            display = settings.display,
            timetable = timetable,
            timetableCheckedAt = settings.timetableCheckedAt,
            updatingTimetable = updatingTimetable,
            timetableFailed = timetableFailedAt > (settings.timetableCheckedAt ?: Instant.EPOCH),
            board = board,
            others = others.toMap(),
            refreshedAt = refreshedAt,
            refreshing = refreshing,
            issue = when {
                favorite == null -> Issue.NO_FAVORITE
                timetable == null -> Issue.NO_TIMETABLE
                !timetable.covers(today()) -> Issue.TIMETABLE_EXPIRED
                board == null -> Issue.STOP_REMOVED
                realtimeFailed && !board.realtimeAvailable -> Issue.REALTIME_UNAVAILABLE
                else -> null
            },
        )
        _state.value = state
        onState(state)
    }

    /** Passages d'un arrêt, réduits aux choix du favori s'il en est un ; null si l'arrêt n'existe plus. */
    private fun DepartureBoardBuilder.board(stationId: String, favorite: Favorite?, now: Instant): DepartureBoard? {
        val station = timetable.station(stationId) ?: return null
        // Si aucune des lignes choisies ne dessert plus l'arrêt, mieux vaut les montrer toutes.
        val chosen = favorite?.takeIf { station.directions.any(it::shows) }
        return build(station, now, feed) { chosen == null || chosen.shows(it) }
    }

    private companion object {
        const val TAG = "TramReims"

        /**
         * À un arrêt très desservi, une attente change toutes les deux ou trois secondes : ces changements
         * sont regroupés. Une minute affichée dix secondes de trop passe inaperçue, pas la batterie.
         */
        val MIN_PAUSE: Duration = Duration.ofSeconds(10)

        /** Délais entre deux vérifications de la grille en dehors de la tâche quotidienne. */
        val RECHECK_PAUSE: Duration = Duration.ofHours(6)
        val FAILURE_PAUSE: Duration = Duration.ofMinutes(10)
        val UNCHECKED_LIMIT: Duration = Duration.ofDays(7)
    }
}
