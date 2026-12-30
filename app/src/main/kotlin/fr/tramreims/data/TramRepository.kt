package fr.tramreims.data

import android.util.Log
import fr.tramreims.engine.DepartureBoardBuilder
import fr.tramreims.engine.GeoPoint
import fr.tramreims.engine.StopSelector
import fr.tramreims.engine.nextChangeAfter
import fr.tramreims.engine.summary
import fr.tramreims.gtfs.GtfsFormatException
import fr.tramreims.gtfs.GtfsTimetableReader
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Timetable
import fr.tramreims.model.TramStop
import fr.tramreims.realtime.MalformedFeedException
import fr.tramreims.realtime.RealtimeFeed
import fr.tramreims.realtime.RealtimeFeedReader
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.InstantSource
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
    val stop: TramStop,
    val automatic: Boolean,
    /** Null tant qu'aucune grille théorique n'est disponible. */
    val board: DepartureBoard? = null,
    val zone: ZoneId = ZoneId.of("Europe/Paris"),
    /** Heure de production du dernier flux temps réel reçu. */
    val realtimeAt: Instant? = null,
    val refreshing: Boolean = false,
    val issue: Issue? = null,
)

enum class Issue {
    /** Premier lancement sans connexion : aucun horaire en mémoire. */
    NO_TIMETABLE,

    /** La grille enregistrée ne couvre plus la date du jour. */
    TIMETABLE_EXPIRED,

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
    private val clock: InstantSource = InstantSource.system(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val onState: (TramState) -> Unit = {},
) {
    private val _state = MutableStateFlow(TramState(settings.stop, settings.automatic))
    val state: StateFlow<TramState> = _state.asStateFlow()

    private val refreshLock = Mutex()
    private val timetableLock = Mutex()
    private val realtimeCache = File(cacheDirectory, "temps_reel.pb")

    @Volatile private var timetable: Timetable? = null
    @Volatile private var builder: DepartureBoardBuilder? = null
    @Volatile private var feed: RealtimeFeed? = null
    @Volatile private var realtimeFailed = false
    @Volatile private var lastAttempt: Instant = Instant.EPOCH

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
            if (isRecent(maxAge)) return@withLock publish(refreshing = false)
            lastAttempt = clock.instant()
            loadFromDisk()
            // L'indicateur d'activité n'apparaît que s'il est utile : geste de l'utilisateur, ou
            // données affichées trop anciennes. Les actualisations de routine restent invisibles.
            val visible = maxAge.isZero || feed?.isFresh(clock.instant()) != true
            publish(refreshing = visible)
            try {
                coroutineScope {
                    val located = async { updateStop() }
                    if (timetableIsMissing()) updateTimetable()
                    // Le flux contient les deux arrêts : un changement d'arrêt ne coûte rien de plus.
                    updateRealtime()
                    if (!located.isCompleted) publish(refreshing = visible)
                    located.await()
                }
            } finally {
                publish(refreshing = false)
            }
        }
    }

    /** Délai avant que l'affichage ne change ou que les données ne dépassent [maxAge]. */
    fun timeToNextUpdate(maxAge: Duration): Duration {
        val now = clock.instant()
        val change = _state.value.board?.summary()?.nextChangeAfter(now)
        val next = minOf(change ?: Instant.MAX, lastAttempt + maxAge)
        return Duration.between(now, next).coerceIn(MIN_PAUSE, maxOf(maxAge, MIN_PAUSE))
    }

    private fun isRecent(maxAge: Duration): Boolean {
        val age = Duration.between(lastAttempt, clock.instant())
        return !age.isNegative && age < maxAge
    }

    /** Recalcule l'affichage sans aucun accès réseau. */
    suspend fun render() {
        loadFromDisk()
        publish(_state.value.refreshing)
    }

    /** Impose un arrêt, ou revient au choix automatique si [stop] est null. */
    suspend fun chooseStop(stop: TramStop?) {
        settings.automatic = stop == null
        if (stop != null) settings.stop = stop
        render()
        if (stop == null) {
            updateStop()
            render()
        }
    }

    /**
     * Vérifie si une nouvelle grille théorique est disponible.
     *
     * @return faux si la vérification a échoué et mérite d'être retentée.
     */
    suspend fun updateTimetable(): Boolean = timetableLock.withLock {
        loadFromDisk()
        withContext(io) {
            val archive = File.createTempFile("gtfs", ".zip", cacheDirectory)
            try {
                // Sans grille en mémoire, on ignore les jetons pour forcer un téléchargement complet.
                val known = settings.timetableValidators.takeIf { timetable != null }
                val validators = source.downloadTimetable(archive, known)
                if (validators != null) {
                    val updated = GtfsTimetableReader.read(archive)
                    store.save(updated)
                    use(updated)
                    settings.timetableValidators = validators
                }
                settings.timetableCheckedAt = clock.instant()
                true
            } catch (e: IOException) {
                Log.w(TAG, "Horaires théoriques inaccessibles : ${e.message}")
                false
            } catch (e: GtfsFormatException) {
                Log.w(TAG, "Horaires théoriques illisibles : ${e.message}")
                false
            } finally {
                archive.delete()
            }
        }
    }

    /**
     * Vrai si l'on ne peut rien afficher de juste sans télécharger la grille théorique. Une grille
     * périmée côté serveur n'est redemandée que de temps en temps, pour ménager le forfait mobile.
     */
    private fun timetableIsMissing(): Boolean {
        val timetable = timetable ?: return true
        if (timetable.covers(today())) return false
        val checkedAt = settings.timetableCheckedAt ?: return true
        return Duration.between(checkedAt, clock.instant()) > EXPIRED_RETRY
    }

    private suspend fun updateStop() {
        if (!settings.automatic) return
        val position = locate() ?: return
        settings.stop = StopSelector.select(settings.storedStop, position)
    }

    private suspend fun updateRealtime() {
        val timetable = timetable ?: return
        withContext(io) {
            try {
                val received = reader(timetable).read(source.fetchRealtime())
                feed = received
                realtimeFailed = !received.isFresh(clock.instant())
                realtimeCache.writeBytes(received.compact)
            } catch (e: IOException) {
                Log.w(TAG, "Temps réel inaccessible : ${e.message}")
                realtimeFailed = true
            } catch (e: MalformedFeedException) {
                Log.w(TAG, "Temps réel illisible : ${e.message}")
                realtimeFailed = true
            }
        }
    }

    private suspend fun loadFromDisk() {
        if (timetable != null) return
        withContext(io) {
            val stored = store.load() ?: return@withContext
            use(stored)
            feed = try {
                reader(stored).read(realtimeCache.readBytes())
            } catch (_: IOException) {
                null
            } catch (_: MalformedFeedException) {
                null
            }
        }
    }

    private fun reader(timetable: Timetable) =
        RealtimeFeedReader { tripId, routeId -> tripId in timetable.tripIds || routeId in timetable.routeIds }

    private fun use(timetable: Timetable) {
        this.timetable = timetable
        builder = DepartureBoardBuilder(timetable)
    }

    private fun today() = clock.instant().atZone(timetable?.zone ?: _state.value.zone).toLocalDate()

    private fun publish(refreshing: Boolean) {
        val now = clock.instant()
        val timetable = timetable
        val board = builder?.build(settings.stop, now, feed)
        val state = TramState(
            stop = settings.stop,
            automatic = settings.automatic,
            board = board,
            zone = timetable?.zone ?: _state.value.zone,
            realtimeAt = feed?.timestamp,
            refreshing = refreshing,
            issue = when {
                timetable == null -> Issue.NO_TIMETABLE
                !timetable.covers(today()) -> Issue.TIMETABLE_EXPIRED
                realtimeFailed && board?.realtimeAvailable == false -> Issue.REALTIME_UNAVAILABLE
                else -> null
            },
        )
        _state.value = state
        onState(state)
    }

    private companion object {
        const val TAG = "TramReims"

        /** Garde-fou contre une boucle d'affichage trop rapide. */
        val MIN_PAUSE: Duration = Duration.ofSeconds(1)
        val EXPIRED_RETRY: Duration = Duration.ofHours(6)
    }
}
