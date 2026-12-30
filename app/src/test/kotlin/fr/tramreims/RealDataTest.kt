package fr.tramreims

import fr.tramreims.data.TimetableStore
import fr.tramreims.engine.DepartureBoardBuilder
import fr.tramreims.gtfs.GtfsTimetableReader
import fr.tramreims.model.Mode
import fr.tramreims.model.PassageStatus
import fr.tramreims.realtime.RealtimeFeedReader
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Extrait des données officielles du 30 décembre 2026, avec les passages attendus calculés par un
 * programme indépendant de l'application (voir `donnees_reelles/LISEZMOI.md`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class RealDataTest {
    private val folder = File("src/test/resources/donnees_reelles")
    private val timetable = GtfsTimetableReader.read(File(folder, "gtfs.zip"))
    private val feed = RealtimeFeedReader.read(File(folder, "flux.pb").readBytes())
    private val lines = File(folder, "attendu.tsv").readLines()
    private val now = Instant.ofEpochSecond(lines.first().substringAfterLast(' ').toLong())

    private class Expected(val station: String, val time: Long, val trip: String, val scheduled: Long, val status: PassageStatus)

    private val expected = lines.drop(1).map { line ->
        val (station, time, trip, scheduled, status) = line.split('\t')
        Expected(station, time.toLong(), trip, scheduled.toLong(), PassageStatus.valueOf(status))
    }

    @Test
    fun `les passages sont ceux d'un calcul indépendant`() {
        val folder = File.createTempFile("grille", "").apply { delete(); mkdirs() }
        val reloaded = try {
            TimetableStore(folder).run { save(timetable); load()!! }
        } finally {
            folder.deleteRecursively()
        }
        for (grid in listOf(timetable, reloaded)) {
            val builder = DepartureBoardBuilder(grid)
            for ((station, passages) in expected.groupBy { it.station }) {
                val board = builder.build(grid.station(station)!!, now, feed)
                assertEquals(
                    passages.map { listOf(it.time, it.trip, it.scheduled, it.status).toString() }.sorted(),
                    board.directions.flatMap { it.passages }
                        .map { listOf(it.expected.epochSecond, it.tripId, it.scheduled?.epochSecond, it.status).toString() }
                        .sorted(),
                )
            }
        }
    }

    @Test
    fun `l'extrait couvre les particularités du flux réel`() {
        fun count(condition: (Expected) -> Boolean) = expected.count(condition)
        assertTrue("mesures", count { it.status == PassageStatus.REALTIME } > 30)
        assertTrue("arrêts omis, à l'heure décalée", count { it.status == PassageStatus.SCHEDULED && it.time != it.scheduled } > 10)
        assertTrue("simples horaires", count { it.time == it.scheduled } > 100)
        // Géruzez : arrêt jamais décrit par le flux, sans doute à cause d'une déviation.
        assertTrue(expected.filter { it.station == "103175" }.none { it.status == PassageStatus.REALTIME })
    }

    @Test
    fun `les noms et les couleurs officiels sont lisibles`() {
        val danton = timetable.station("208401")!!
        assertEquals("Danton-Rauseo", danton.name)
        assertEquals(setOf("Neufchâtel", "Hôpital Debré", "Gare Champagne TGV"), danton.directions.map { it.destination }.toSet())
        val tgv = timetable.station("151784")!!
        assertEquals("Gare de Champagne-Ardenne TGV", tgv.name)
        assertEquals(listOf("TRAM Neufchâtel", "21 C.C. Cormontreuil"), tgv.directions.map { "${it.line.name} ${it.destination}" })
        assertEquals(listOf(Mode.TRAM, Mode.BUS), tgv.directions.map { it.line.mode })
        assertEquals(listOf(0xFFE0001B.toInt(), 0xFFEA5168.toInt()), tgv.directions.map { it.line.color })
    }
}
