package fr.tramreims.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.FakeFeed
import fr.tramreims.FakeGtfs
import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.engine.GeoPoint
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus.REALTIME
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.TramStop.DANTON_RAUSEO
import fr.tramreims.model.TramStop.GARE_CHAMPAGNE_TGV
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.InstantSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
    private val settings = Settings(context)
    private val source = FakeSource()
    private val states = ArrayList<TramState>()

    private var now: Instant = at(TUESDAY, "14:32:00")
    private var position: GeoPoint? = null

    private val nearDanton = GeoPoint(49.2712, 4.0220)
    private val nearGareTgv = GeoPoint(49.2166, 3.9970)

    private class FakeSource : TransitSource {
        var online = true
        var realtime: () -> ByteArray = { throw IOException("temps réel coupé") }
        var archive: File? = FakeGtfs.archive(
            FakeGtfs.north("N1", "14:16"),
            FakeGtfs.north("N2", "14:26"),
            FakeGtfs.south("S1", "14:29"),
        )
        var timetableDownloads = 0
        var realtimeDownloads = 0

        override fun fetchRealtime(): ByteArray {
            if (!online) throw IOException("hors connexion")
            realtimeDownloads++
            return realtime()
        }

        override fun downloadTimetable(target: File, known: Validators?): Validators? {
            if (!online) throw IOException("hors connexion")
            timetableDownloads++
            if (known != null) return null
            (archive ?: throw IOException("Réponse HTTP 500")).copyTo(target, overwrite = true)
            return Validators("v1", null)
        }
    }

    private fun TestScope.repository() = TramRepository(
        settings = settings,
        store = TimetableStore(context.filesDir),
        source = source,
        locate = { position },
        cacheDirectory = context.cacheDir,
        clock = InstantSource { now },
        io = StandardTestDispatcher(testScheduler),
        onState = { states += it },
    )

    /** N1 (théorique 14:36) annoncé avec deux minutes de retard. */
    private fun lateNorthbound(): ByteArray = FakeFeed.bytes(
        now, FakeFeed.trip("N1", FakeFeed.stop(sequence = 3, departure = at(TUESDAY, "14:38:00"))),
    )

    private fun TramState.next(destination: String): Passage =
        board!!.destinations.first { it.destination == destination }.upcoming.first()

    @Test
    fun `premier lancement - télécharge la grille puis applique le temps réel`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()

        val state = repository.state.value
        assertEquals(DANTON_RAUSEO, state.stop)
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

        source.online = true
        repository.refresh()
        assertEquals(2, repository.state.value.board!!.destinations.size)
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

        now += Duration.ofMinutes(3)
        repository.refresh()
        val state = repository.state.value
        assertFalse(state.board!!.realtimeAvailable)
        assertEquals(Issue.REALTIME_UNAVAILABLE, state.issue)
        assertTrue(state.board.destinations.flatMap { it.passages }.all { it.status == SCHEDULED })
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
        assertEquals(GARE_CHAMPAGNE_TGV, repository.state.value.stop)
        assertEquals(listOf("Neufchâtel"), repository.state.value.board!!.destinations.map { it.destination })

        position = null
        repository.refresh()
        assertEquals(GARE_CHAMPAGNE_TGV, repository.state.value.stop)

        position = nearDanton
        repository.refresh()
        assertEquals(DANTON_RAUSEO, repository.state.value.stop)
    }

    @Test
    fun `un arrêt imposé ignore la position, jusqu'au retour en automatique`() = runTest {
        position = nearDanton
        val repository = repository()
        repository.chooseStop(GARE_CHAMPAGNE_TGV)
        repository.refresh()
        assertEquals(GARE_CHAMPAGNE_TGV, repository.state.value.stop)
        assertFalse(repository.state.value.automatic)

        repository.chooseStop(null)
        assertEquals(DANTON_RAUSEO, repository.state.value.stop)
        assertTrue(repository.state.value.automatic)
    }

    @Test
    fun `n'interroge pas le réseau si les données sont assez récentes`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh(Duration.ofSeconds(30))
        now += Duration.ofSeconds(20)
        repository.refresh(Duration.ofSeconds(30))
        assertEquals(1, source.realtimeDownloads)
        assertEquals("les minutes sont tout de même recalculées", now, repository.state.value.board!!.computedAt)

        now += Duration.ofSeconds(10)
        repository.refresh(Duration.ofSeconds(30))
        assertEquals(2, source.realtimeDownloads)
        assertEquals("un geste de l'utilisateur passe toujours", 3, source.run { repository.refresh(); realtimeDownloads })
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
        assertEquals(now, settings.timetableCheckedAt)
    }

    @Test
    fun `grille périmée - le signale sans solliciter le réseau à chaque fois`() = runTest {
        val repository = repository()
        repository.refresh()
        assertEquals(1, source.timetableDownloads)

        now = at(TUESDAY.plusYears(1), "14:32:00")
        repository.refresh()
        assertEquals(Issue.TIMETABLE_EXPIRED, repository.state.value.issue)
        assertTrue(repository.state.value.board!!.destinations.isEmpty())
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
        assertFalse(repository.updateTimetable())
        assertEquals(2, repository.state.value.board!!.destinations.size)
    }

    @Test
    fun `prochaine mise à jour - au changement de minute ou à l'échéance des données`() = runTest {
        source.realtime = ::lateNorthbound
        val repository = repository()
        repository.refresh()
        // 14:32:00, tram à 14:38:00 : « 6 min » devient « 5 min » dès l'instant suivant.
        assertEquals(Duration.ofSeconds(1), repository.timeToNextUpdate(Duration.ofSeconds(30)))
        now += Duration.ofSeconds(10)
        assertEquals(Duration.ofSeconds(20), repository.timeToNextUpdate(Duration.ofSeconds(30)))
    }
}
