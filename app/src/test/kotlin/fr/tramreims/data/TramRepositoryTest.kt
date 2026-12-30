package fr.tramreims.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.FakeFeed
import fr.tramreims.FakeGtfs
import fr.tramreims.FakeSource
import fr.tramreims.Samples
import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.engine.GeoPoint
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus.REALTIME
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.Theme
import fr.tramreims.realtime.RealtimeFeed
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Scénarios complets, avec une source de données, une position et une horloge simulées. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TramRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = Settings(context).apply { favorites = Samples.favorites }
    private val source = FakeSource(
        FakeGtfs.archive(
            FakeGtfs.north("N1", "14:16"),
            FakeGtfs.north("N2", "14:26"),
            FakeGtfs.south("S1", "14:29"),
            FakeGtfs.bus("B1", "14:40"),
        ),
    )
    private val states = ArrayList<TramState>()

    private var now: Instant = at(TUESDAY, "14:32:00")
    private var position: GeoPoint? = null

    private val nearDanton = GeoPoint(49.2712, 4.0220)
    private val nearGareTgv = GeoPoint(49.2166, 3.9970)

    private val danton = "Danton-Rauseo"
    private val gareTgv = "Gare Champagne TGV"
    private val gareFavorite = Samples.gareFavorite

    private fun TestScope.repository() = TramRepository(
        settings = settings,
        store = TimetableStore(context.filesDir),
        source = source,
        locate = { position },
        cacheDirectory = context.cacheDir,
        clock = { now },
        io = StandardTestDispatcher(testScheduler),
        onState = { states += it },
    )

    /** N1 (théorique 14:36) annoncé avec deux minutes de retard. */
    private fun lateNorthbound(): ByteArray = FakeFeed.bytes(
        now, FakeFeed.trip("N1", FakeFeed.stop(sequence = 3, departure = at(TUESDAY, "14:38:00"))),
    )

    private fun TramState.next(destination: String): Passage =
        board!!.directions.first { it.direction.destination == destination }.upcoming.first()

    private val TramState.stop get() = favorite?.name
    private val TramState.shown get() = board!!.directions.map { "${it.direction.line.name} ${it.direction.destination}" }

    @Test
    fun `premier lancement - télécharge la grille puis applique le temps réel`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()

        val state = repository.state.value
        assertEquals(danton, state.stop)
        assertEquals(at(TUESDAY, "14:38:00"), state.next("Neufchâtel").expected)
        assertEquals(REALTIME, state.next("Neufchâtel").status)
        assertEquals(SCHEDULED, state.next("Gare Champagne TGV").status)
        assertNull(state.issue)
        assertFalse(state.refreshing)
        assertTrue(states.any { it.refreshing })
    }

    @Test
    fun `premier lancement hors connexion - le signale, puis se rétablit`() = runTest {
        source.online = false
        val repository = repository()
        repository.refresh()
        assertNull(repository.state.value.board)
        assertEquals(Issue.NO_TIMETABLE, repository.state.value.issue)
        assertTrue(repository.state.value.timetableFailed)

        source.online = true
        repository.refresh()
        assertFalse(repository.state.value.timetableFailed)
        assertEquals(2, repository.state.value.board!!.directions.size)
    }

    @Test
    fun `temps réel coupé - repasse en théorique dès que les données ne sont plus fraîches`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()

        source.online = false
        now += Duration.ofMinutes(1)
        repository.refresh()
        assertEquals("encore frais", REALTIME, repository.state.value.next("Neufchâtel").status)

        now += RealtimeFeed.MAX_AGE
        repository.refresh()
        val state = repository.state.value
        assertFalse(state.board!!.realtimeAvailable)
        assertEquals(Issue.REALTIME_UNAVAILABLE, state.issue)
        assertTrue(state.board.directions.flatMap { it.passages }.all { it.status == SCHEDULED })
    }

    @Test
    fun `réponse temps réel illisible - garde la grille théorique`() = runTest {
        source.realtime = { "<html>Erreur</html>".toByteArray() }
        val repository = repository()
        repository.refresh()
        assertEquals(Issue.REALTIME_UNAVAILABLE, repository.state.value.issue)
        assertEquals(at(TUESDAY, "14:36:00"), repository.state.value.next("Neufchâtel").expected)
    }

    @Test
    fun `hors connexion après un redémarrage - utilise les données enregistrées`() = runTest {
        source.realtime = ::lateNorthbound
        repository().refresh()

        source.online = false
        now += Duration.ofMinutes(1)
        val restarted = repository()
        restarted.render()
        assertEquals(REALTIME, restarted.state.value.next("Neufchâtel").status)

        now += Duration.ofDays(1)
        restarted.render()
        assertEquals(SCHEDULED, restarted.state.value.next("Neufchâtel").status)
    }

    @Test
    fun `change d'arrêt avec la position, le garde sans elle`() = runTest {
        val repository = repository()
        position = nearGareTgv
        repository.refresh()
        assertEquals(gareTgv, repository.state.value.stop)
        assertEquals("le bus 21 n'a pas été choisi", listOf("TRAM Neufchâtel"), repository.state.value.shown)

        position = null
        repository.refresh()
        assertEquals(gareTgv, repository.state.value.stop)
        assertEquals("même après un redémarrage", gareTgv, repository().apply { render() }.state.value.stop)

        position = nearDanton
        repository.refresh()
        assertEquals(danton, repository.state.value.stop)
    }

    @Test
    fun `un favori imposé ignore la position, jusqu'au retour en automatique`() = runTest {
        position = nearDanton
        val repository = repository()
        repository.choose(gareFavorite)
        repository.refresh()
        assertEquals(gareTgv, repository.state.value.stop)
        assertFalse(repository.state.value.automatic)

        repository.choose(null)
        assertEquals(danton, repository.state.value.stop)
        assertTrue(repository.state.value.automatic)
    }

    @Test
    fun `ajouter, modifier puis supprimer un favori`() = runTest {
        val repository = repository()
        repository.refresh()
        val debre = Favorite.of(repository.state.value.timetable!!.stations.single { it.name == "Hôpital Debré" })
        position = GeoPoint(debre.latitude, debre.longitude)

        repository.save(debre)
        assertEquals(3, repository.state.value.favorites.size)
        assertEquals("le plus proche est affiché aussitôt", "Hôpital Debré", repository.state.value.stop)
        assertEquals(listOf("TRAM Neufchâtel", "TRAM Gare Champagne TGV", "21 C.C. Cormontreuil"), repository.state.value.shown)

        repository.save(debre.copy(customName = "Hôpital", lineIds = setOf("U21")))
        assertEquals(3, repository.state.value.favorites.size)
        assertEquals("Hôpital", repository.state.value.stop)
        assertEquals(listOf("21 C.C. Cormontreuil"), repository.state.value.shown)

        repository.delete(debre)
        assertEquals(Samples.favorites.map { it.name }, repository.state.value.favorites.map { it.name })
        assertTrue(repository.state.value.stop in listOf(danton, gareTgv))
    }

    @Test
    fun `une direction choisie est seule affichée, temps réel compris`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        assertEquals(listOf("TRAM Neufchâtel", "TRAM Gare Champagne TGV"), repository.state.value.shown)
        assertFalse(repository.state.value.board!!.restricted)

        val station = repository.state.value.timetable!!.station(FakeGtfs.DANTON)!!
        val north = station.directions.single { it.destination == "Neufchâtel" }
        repository.save(repository.state.value.favorite!!.choosing(station, setOf(north)))
        assertEquals(listOf("TRAM Neufchâtel"), repository.state.value.shown)
        assertEquals(REALTIME, repository.state.value.next("Neufchâtel").status)
        assertTrue(repository.state.value.board!!.restricted)

        val restarted = repository()
        restarted.refresh()
        assertEquals("le choix survit au redémarrage", listOf("TRAM Neufchâtel"), restarted.state.value.shown)
    }

    @Test
    fun `sans aucun favori, l'application le dit et reste utilisable`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        Samples.favorites.forEach { repository.delete(it) }
        assertNull(repository.state.value.favorite)
        assertEquals(Issue.NO_FAVORITE, repository.state.value.issue)
        repository.refresh()
        assertNull(repository.state.value.board)

        repository.save(gareFavorite)
        assertEquals(gareTgv, repository.state.value.stop)
        assertNull(repository.state.value.issue)
    }

    @Test
    fun `première ouverture - les horaires se chargent, sans choisir d'arrêt`() = runTest {
        settings.favorites = emptyList()
        val repository = repository()
        repository.refresh()
        assertEquals(Issue.NO_FAVORITE, repository.state.value.issue)
        assertEquals("la recherche d'un arrêt est possible", 4, repository.state.value.timetable!!.stations.size)
    }

    @Test
    fun `un favori retiré par erreur retrouve sa place`() = runTest {
        val repository = repository()
        repository.refresh()
        val first = settings.favorites.first()
        repository.delete(first)
        repository.save(first, index = 0)
        assertEquals(Samples.favorites.map { it.stationId }, settings.favorites.map { it.stationId })
    }

    @Test
    fun `application ouverte - tous les favoris et l'arrêt consulté, fermée - le seul arrêt du widget`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        assertTrue(repository.state.value.others.isEmpty())

        repository.open = true
        repository.render()
        assertEquals(setOf(gareFavorite.stationId), repository.state.value.others.keys)
        assertEquals(1, repository.state.value.boardOf(gareFavorite.stationId)!!.directions.size)

        val debre = repository.state.value.timetable!!.stations.single { it.name == "Hôpital Debré" }
        repository.visited = debre.id
        repository.render()
        assertEquals("un arrêt consulté montre toutes ses lignes", 3, repository.state.value.boardOf(debre.id)!!.directions.size)
        assertEquals("le widget ne change pas d'arrêt", danton, repository.state.value.stop)
        repository.visited = null
        repository.render()
        assertNull(repository.state.value.boardOf(debre.id))

        repository.open = false
        repository.render()
        assertTrue(repository.state.value.others.isEmpty())
    }

    @Test
    fun `les préférences d'affichage s'appliquent aussitôt et sont conservées`() = runTest {
        val display = Display(rows = 2, second = false, theme = Theme.LIGHT)
        repository().setDisplay(display)
        assertEquals(display, states.last().display)
        assertEquals(display, repository().state.value.display)
    }

    @Test
    fun `une ligne choisie qui ne dessert plus l'arrêt laisse la place aux autres`() = runTest {
        settings.favorites = listOf(gareFavorite.copy(lineIds = setOf("ANCIENNE")))
        val repository = repository()
        repository.refresh()
        assertEquals(listOf("TRAM Neufchâtel", "21 C.C. Cormontreuil"), repository.state.value.shown)
        assertEquals("le choix reste enregistré", setOf("ANCIENNE"), settings.favorites.single().lineIds)
    }

    @Test
    fun `les favoris suivent un arrêt renuméroté, sans perdre leurs réglages`() = runTest {
        settings.automatic = false
        settings.chosen = gareFavorite
        val repository = repository()
        repository.refresh()

        val renumbered = FakeGtfs.base.getValue("stops.txt").replace("151784", "999999").replace("208401", "888888")
        source.archive = FakeGtfs.archive(FakeGtfs.north("N1", "14:16"), overrides = mapOf("stops.txt" to renumbered))
        settings.timetableValidators = null
        assertTrue(repository.updateTimetable())

        assertEquals(listOf("888888", "999999"), settings.favorites.map { it.stationId })
        assertEquals("999999", repository.state.value.favorite?.stationId)
        assertEquals(gareTgv, repository.state.value.stop)
        assertEquals(setOf("TRAM"), settings.favorites[1].lineIds)
    }

    @Test
    fun `un arrêt disparu du réseau est signalé, pas les autres`() = runTest {
        val gone = Favorite("1", "Ancien arrêt", 48.0, 4.0)
        settings.favorites = listOf(gone, gareFavorite)
        settings.automatic = false
        val repository = repository()
        repository.refresh()
        assertEquals(Issue.STOP_REMOVED, repository.state.value.issue)
        assertNull(repository.state.value.board)

        repository.choose(gareFavorite)
        assertEquals(listOf("TRAM Neufchâtel"), repository.state.value.shown)
    }

    @Test
    fun `n'interroge pas le réseau si les données sont assez récentes`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh(Duration.ofSeconds(30))
        now += Duration.ofSeconds(20)
        repository.refresh(Duration.ofSeconds(30))
        assertEquals(1, source.realtimeRequests)
        assertEquals("les minutes sont tout de même recalculées", now, repository.state.value.board!!.computedAt)

        now += Duration.ofSeconds(10)
        repository.refresh(Duration.ofSeconds(30))
        assertEquals(2, source.realtimeRequests)
        assertEquals("un geste de l'utilisateur passe toujours", 3, source.run { repository.refresh(); realtimeRequests })
    }

    @Test
    fun `une actualisation interrompue reprend dès la demande suivante`() = runTest {
        source.realtime = { throw CancellationException("écran quitté") }
        val repository = repository()
        assertTrue(runCatching { repository.refresh(Duration.ofSeconds(30)) }.exceptionOrNull() is CancellationException)
        assertFalse(repository.state.value.refreshing)

        source.realtime = ::lateNorthbound
        repository.refresh(Duration.ofSeconds(30))
        assertEquals(REALTIME, repository.state.value.next("Neufchâtel").status)
    }

    @Test
    fun `flux inchangé - confirme les données sans les relire`() = runTest {
        val bytes = lateNorthbound()
        source.realtime = { bytes }
        val repository = repository()
        repository.refresh()
        now += Duration.ofSeconds(60)
        repository.refresh()
        assertEquals("l'heure d'actualisation avance", now, repository.state.value.refreshedAt)
        assertEquals(REALTIME, repository.state.value.next("Neufchâtel").status)

        // Un serveur figé finit par être reconnu comme tel, même s'il répond toujours.
        now += RealtimeFeed.MAX_AGE
        repository.refresh()
        assertEquals(SCHEDULED, repository.state.value.next("Neufchâtel").status)
        assertEquals(Issue.REALTIME_UNAVAILABLE, repository.state.value.issue)
    }

    @Test
    fun `des courses inconnues dans le temps réel déclenchent une seule vérification des horaires`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        assertEquals(1, source.timetableDownloads)

        now += Duration.ofHours(7)
        source.realtime = { FakeFeed.bytes(now, FakeFeed.trip("NOUVELLE_1"), FakeFeed.trip("NOUVELLE_2"), FakeFeed.trip("N1")) }
        repository.refresh()
        assertEquals(2, source.timetableDownloads)
        now += Duration.ofMinutes(1)
        repository.refresh()
        assertEquals(2, source.timetableDownloads)
    }

    @Test
    fun `sans vérification depuis une semaine, n'attend plus le Wi-Fi`() = runTest {
        val repository = repository()
        repository.refresh()
        now += Duration.ofDays(6)
        repository.refresh()
        assertEquals(1, source.timetableDownloads)
        now += Duration.ofDays(2)
        repository.refresh()
        assertEquals(2, source.timetableDownloads)
    }

    @Test
    fun `une grille publiée en avance ne remplace pas celle en vigueur`() = runTest {
        val repository = repository()
        repository.refresh()
        val calendar = FakeGtfs.base.getValue("calendar.txt").replace("20270101", "20270601").replace("20270331", "20270831")
        source.archive = FakeGtfs.archive(
            FakeGtfs.north("ETE", "14:16"),
            overrides = mapOf("calendar.txt" to calendar, "calendar_dates.txt" to "service_id,date,exception_type\n"),
        )
        settings.timetableValidators = null
        assertTrue(repository.updateTimetable())
        assertEquals("N1", repository.state.value.next("Neufchâtel").tripId)
        assertNull("sera redemandée", settings.timetableValidators)
    }

    @Test
    fun `une actualisation de routine reste invisible, un geste de l'utilisateur non`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        states.clear()

        now += Duration.ofSeconds(40)
        repository.refresh(Duration.ofSeconds(30))
        assertTrue(states.none { it.refreshing })

        repository.refresh()
        assertTrue(states.any { it.refreshing })
    }

    @Test
    fun `grille inchangée - n'est pas relue, et la vérification est notée`() = runTest {
        val repository = repository()
        repository.refresh()
        source.archive = null
        now += Duration.ofDays(1)
        assertTrue(repository.updateTimetable())
        assertEquals(2, source.timetableDownloads)
        assertEquals(now, repository.state.value.timetableCheckedAt)
        assertFalse(repository.state.value.timetableFailed)
    }

    @Test
    fun `grille périmée - le signale sans solliciter le réseau à chaque fois`() = runTest {
        val repository = repository()
        repository.refresh()
        assertEquals(1, source.timetableDownloads)

        now = at(TUESDAY.plusYears(1), "14:32:00")
        repository.refresh()
        assertEquals(Issue.TIMETABLE_EXPIRED, repository.state.value.issue)
        assertTrue(repository.state.value.board!!.directions.isEmpty())
        assertEquals(2, source.timetableDownloads)

        now += Duration.ofMinutes(5)
        repository.refresh()
        assertEquals(2, source.timetableDownloads)
    }

    @Test
    fun `archive illisible - conserve la grille précédente`() = runTest {
        val repository = repository()
        repository.refresh()
        settings.timetableValidators = null
        source.archive = File.createTempFile("gtfs", ".zip").apply { writeText("pas une archive") }
        now += Duration.ofMinutes(1)
        assertFalse(repository.updateTimetable())
        assertTrue(repository.state.value.timetableFailed)
        assertFalse(repository.state.value.updatingTimetable)
        assertEquals(2, repository.state.value.board!!.directions.size)
    }

    @Test
    fun `prochaine mise à jour - au changement de minute ou à l'échéance des données`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        // 14:32:00, tram à 14:38:00 : « 6 min » devient « 5 min » dès l'instant suivant, mais rien ne presse.
        assertEquals(Duration.ofSeconds(10), repository.timeToNextUpdate(Duration.ofSeconds(30)))
        now += Duration.ofSeconds(10)
        assertEquals(Duration.ofSeconds(20), repository.timeToNextUpdate(Duration.ofSeconds(30)))
        now += Duration.ofSeconds(35)
        assertEquals("le changement de 14:33:00", 15_001, repository.timeToNextUpdate(Duration.ofMinutes(4)).toMillis())
    }
}
