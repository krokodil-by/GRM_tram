package fr.tramreims.gtfs

import fr.tramreims.FakeGtfs
import fr.tramreims.FakeGtfs.DANTON
import fr.tramreims.FakeGtfs.GARE_TGV
import fr.tramreims.TUESDAY
import fr.tramreims.model.Mode
import fr.tramreims.model.Timetable
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GtfsTimetableReaderTest {
    private fun Timetable.callsAt(station: String) = callsAt(station(station)!!)

    @Test
    fun `lit toutes les lignes, avec leur mode, leur nom et leur couleur`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.south("T1", "10:00"), FakeGtfs.bus("B1", "10:00"))
        assertEquals(listOf("B1", "T1"), timetable.trips.map { it.id })
        val tram = timetable.line("TRAM")!!
        assertEquals(Mode.TRAM, tram.mode)
        assertEquals("TRAM", tram.name)
        assertEquals(0xFFE0001B.toInt(), tram.color)
        assertEquals(0xFFFFFFFF.toInt(), tram.textColor)
        val bus = timetable.line("U21")!!
        assertEquals(Mode.BUS, bus.mode)
        assertEquals("21", bus.name)
    }

    @Test
    fun `regroupe les quais par arrêt et compte leurs départs`() {
        val timetable = FakeGtfs.timetable(
            FakeGtfs.south("S1", "10:00"),
            FakeGtfs.north("N1", "10:00"),
            FakeGtfs.north("N2", "10:20"),
            FakeGtfs.bus("B1", "10:00"),
        )
        val danton = timetable.station(DANTON)!!
        assertEquals("Danton-Rauseo", danton.name)
        assertEquals(setOf("286", "287"), danton.quayIds.toSet())
        assertEquals(danton, timetable.stationOfQuay("287"))
        assertEquals(listOf("Neufchâtel", "Gare Champagne TGV"), danton.directions.map { it.destination })
        assertEquals(
            listOf("N1 287 3 37200", "N2 287 3 38400", "S1 286 2 36600"),
            timetable.callsAt(DANTON).map { "${it.trip.id} ${it.quayId} ${it.sequence} ${it.departureSeconds}" }.sorted(),
        )
        // Tram puis bus à la gare ; l'arrivée du tram S1 n'y est pas un départ.
        assertEquals(listOf("TRAM", "21"), timetable.station(GARE_TGV)!!.lines.map { it.name })
        assertEquals(listOf("B1", "N1", "N2"), timetable.callsAt(GARE_TGV).map { it.trip.id }.sorted())
    }

    @Test
    fun `un quai sans regroupement forme un arrêt à lui seul`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.Trip("B1", "DEPOT", "10:00", listOf("900", "776"), route = "U2"))
        val station = timetable.station("900")!!
        assertEquals("C.C. Cormontreuil, Nord", station.name)
        assertEquals(listOf("900"), station.quayIds)
        assertEquals(1, timetable.callsAt(station).size)
    }

    @Test
    fun `les arrêts sont triés par nom, ceux que rien ne dessert sont absents`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.south("S1", "10:00"))
        assertEquals(listOf("Danton-Rauseo", "Hôpital Debré", "Neufchâtel"), timetable.stations.map { it.name })
        assertNull(timetable.station(GARE_TGV))
    }

    @Test
    fun `reconnaît les courses connues`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.south("S2", "10:00"), FakeGtfs.south("S1", "11:00"), FakeGtfs.bus("B1", "10:00"))
        assertTrue(listOf("B1", "S1", "S2").all(timetable::hasTrip))
        assertFalse(timetable.hasTrip("S3"))
    }

    @Test
    fun `lit les heures après minuit`() {
        assertEquals(25 * 3600 + 4 * 60, GtfsTimetableReader.parseTime("25:04:00"))
        assertEquals(5 * 3600, GtfsTimetableReader.parseTime(" 5:00:00"))
        assertEquals(-1, GtfsTimetableReader.parseTime(""))
    }

    @Test
    fun `applique le calendrier et ses exceptions`() {
        val timetable = FakeGtfs.timetable(
            FakeGtfs.south("SEMAINE", "10:00"),
            FakeGtfs.south("DIMANCHE", "10:00", service = "SUNDAY"),
        )
        fun runs(trip: String, date: LocalDate) =
            timetable.services[timetable.trips.single { it.id == trip }.service].runsOn(date)

        assertTrue(runs("SEMAINE", TUESDAY))
        assertFalse(runs("DIMANCHE", TUESDAY))
        // Jeudi 14 janvier : remplacé par un service de dimanche dans calendar_dates.txt.
        val exception = LocalDate.of(2027, 1, 14)
        assertFalse(runs("SEMAINE", exception))
        assertTrue(runs("DIMANCHE", exception))
        assertFalse(runs("SEMAINE", LocalDate.of(2027, 4, 1)))
        assertEquals(LocalDate.of(2027, 3, 31), timetable.lastDay)
    }

    @Test
    fun `la destination vient du dernier arrêt si la girouette est vide`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.north("T1", "10:00", headsign = ""))
        assertEquals("Neufchâtel", timetable.trips.single().direction.destination)
    }

    @Test
    fun `refuse une archive sans aucun départ`() {
        val archive = FakeGtfs.archive()
        assertThrows(GtfsFormatException::class.java) { GtfsTimetableReader.read(archive) }
        archive.delete()
    }

    @Test
    fun `lit les guillemets, les virgules et les fins de ligne Windows`() {
        val csv = CsvReader("\uFEFFa,b,c\r\n\"x, y\",\"dit \"\"oui\"\"\",\r\n\r\n1,2,3".byteInputStream())
        assertTrue(csv.next())
        assertEquals(listOf("x, y", "dit \"oui\"", ""), listOf(csv[0], csv[1], csv[2]))
        assertTrue(csv.next())
        assertEquals("3", csv[csv.column("c")])
        assertFalse(csv.next())
        assertEquals("", csv[csv.column("absente")])
    }
}
