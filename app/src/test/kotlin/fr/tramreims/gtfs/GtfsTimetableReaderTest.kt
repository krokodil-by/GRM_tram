package fr.tramreims.gtfs

import fr.tramreims.FakeGtfs
import fr.tramreims.TUESDAY
import fr.tramreims.model.TramStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GtfsTimetableReaderTest {

    @Test
    fun `ne garde que les courses de tram`() {
        val timetable = FakeGtfs.timetable(
            FakeGtfs.south("T1", "10:00"),
            FakeGtfs.Trip("BUS1", "QUELQUE PART", "10:00", listOf("286", "900"), route = "7"),
        )
        assertEquals(listOf("T1"), timetable.trips.map { it.tripId })
        assertEquals(setOf("TRAM"), timetable.routeIds)
    }

    @Test
    fun `l'arrivée au terminus n'est pas un départ`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.south("T1", "10:00"), FakeGtfs.north("T2", "10:00"))
        val gareCalls = timetable.trips.flatMap { trip -> trip.calls.map { trip to it } }
            .filter { it.second.stop == TramStop.GARE_CHAMPAGNE_TGV }
        assertEquals(listOf("T2"), gareCalls.map { it.first.tripId })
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
            timetable.services[timetable.trips.single { it.tripId == trip }.service].runsOn(date)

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
    fun `retrouve les quais par leur position si les identifiants changent`() {
        val renumbered = FakeGtfs.base.getValue("stops.txt").replace("\n286,", "\n5286,").replace("\n287,", "\n5287,")
        val timetable = FakeGtfs.timetable(
            FakeGtfs.Trip("T1", "GARE CHAMPAGNE TGV", "10:00", listOf("100", "5287", "300", "776")),
            overrides = mapOf("stops.txt" to renumbered),
        )
        assertEquals(setOf("5287"), timetable.quays[TramStop.DANTON_RAUSEO])
        assertEquals(TramStop.DANTON_RAUSEO, timetable.trips.single().calls.single().stop)
    }

    @Test
    fun `la destination vient du dernier arrêt si la girouette est vide`() {
        val timetable = FakeGtfs.timetable(FakeGtfs.north("T1", "10:00", headsign = ""))
        assertEquals("Neufchâtel", timetable.trips.single().destination)
    }

    @Test
    fun `refuse une archive sans tram`() {
        val archive = FakeGtfs.archive(overrides = mapOf("routes.txt" to "route_id,route_type\n7,3\n"))
        assertThrows(GtfsFormatException::class.java) { GtfsTimetableReader.read(archive) }
        archive.delete()
    }

    @Test
    fun `met en forme les destinations`() {
        assertEquals("Neufchâtel", Destinations.clean("NEUFCHATEL"))
        assertEquals("Hôpital Debré", Destinations.clean("Hopital Debré"))
        assertEquals("Léon Blum", Destinations.clean("LÉON-BLUM"))
        assertEquals("Place de la République", Destinations.clean("PLACE DE LA RÉPUBLIQUE"))
        assertEquals("Boulingrin", Destinations.clean("Boulingrin"))
        assertEquals("Gare TGV", Destinations.shorten("Gare Champagne TGV"))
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
