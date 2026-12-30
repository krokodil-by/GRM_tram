package fr.tramreims.engine

import com.google.transit.realtime.GtfsRealtime.TripDescriptor.ScheduleRelationship
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate.ScheduleRelationship.NO_DATA
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate.ScheduleRelationship.SKIPPED
import fr.tramreims.FakeFeed.feed
import fr.tramreims.FakeFeed.stop
import fr.tramreims.FakeFeed.trip
import fr.tramreims.FakeGtfs.debre
import fr.tramreims.FakeGtfs.north
import fr.tramreims.FakeGtfs.south
import fr.tramreims.FakeGtfs.timetable
import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.Timetable
import fr.tramreims.model.TramStop.DANTON_RAUSEO
import fr.tramreims.model.TramStop.GARE_CHAMPAGNE_TGV
import fr.tramreims.realtime.RealtimeFeed
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les courses fictives vers le sud passent à Danton-Rauseo dix minutes après leur départ. */
class DepartureBoardBuilderTest {
    private val now = at(TUESDAY, "10:00:00")

    private fun Timetable.board(at: Instant = now, feed: RealtimeFeed? = null): DepartureBoard =
        DepartureBoardBuilder(this).build(DANTON_RAUSEO, at, feed)

    private fun DepartureBoard.passages(destination: String) =
        destinations.single { it.destination == destination }.passages

    @Test
    fun `sans temps réel, tout est annoncé comme théorique`() {
        val board = timetable(south("T1", "10:00"), south("T2", "10:12"), north("T3", "09:50")).board()

        assertFalse(board.realtimeAvailable)
        assertEquals(listOf(at(TUESDAY, "10:10:00"), at(TUESDAY, "10:22:00")), board.passages("Gare Champagne TGV").map { it.expected })
        assertEquals(listOf(at(TUESDAY, "10:10:00")), board.passages("Neufchâtel").map { it.expected })
        assertTrue(board.destinations.flatMap { it.passages }.all { it.status == PassageStatus.SCHEDULED })
    }

    @Test
    fun `l'heure en temps réel remplace l'heure théorique`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "287", departure = at(TUESDAY, "10:13:30"))))
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV").single()

        assertEquals(PassageStatus.REALTIME, passage.status)
        assertEquals(at(TUESDAY, "10:13:30"), passage.expected)
        assertEquals(at(TUESDAY, "10:10:00"), passage.scheduled)
        assertEquals(4, passage.delayMinutes)
    }

    @Test
    fun `un retard peut inverser l'ordre des trams`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 900)))
        val board = timetable(south("T1", "10:00"), south("T2", "10:05")).board(feed = live)
        assertEquals(listOf("T2", "T1"), board.passages("Gare Champagne TGV").map { it.tripId })
    }

    @Test
    fun `un tram en retard reste affiché après son heure théorique`() {
        val late = at(TUESDAY, "10:20:00")
        val live = feed(late, trip("T1", stop(sequence = 2, delay = 900)))
        val passage = timetable(south("T1", "10:00")).board(at = late, feed = live).passages("Gare Champagne TGV").first()
        assertEquals(at(TUESDAY, "10:25:00"), passage.expected)
    }

    @Test
    fun `le retard se propage depuis un arrêt précédent`() {
        val live = feed(now, trip("T1", stop(sequence = 1, delay = 120)))
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV").single()
        assertEquals(PassageStatus.REALTIME, passage.status)
        assertEquals(at(TUESDAY, "10:12:00"), passage.expected)
    }

    @Test
    fun `un tram déjà passé d'après le flux disparaît`() {
        val live = feed(now, trip("T1", stop(sequence = 3, stopId = "300", delay = -700)))
        val board = timetable(south("T1", "10:00"), south("T2", "10:12")).board(feed = live)
        assertEquals("T2", board.nextPassage?.tripId)
    }

    @Test
    fun `une course supprimée est écartée des prochains passages mais reste consultable`() {
        val live = feed(now, trip("T1", relationship = ScheduleRelationship.CANCELED))
        val destination = timetable(south("T1", "10:00"), south("T2", "10:12")).board(feed = live).destinations.single()
        assertEquals(listOf("T2"), destination.upcoming.map { it.tripId }.take(1))
        assertEquals(PassageStatus.CANCELLED, destination.passages.first().status)
    }

    @Test
    fun `un arrêt non desservi est traité comme une suppression`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "287", relationship = SKIPPED)))
        val destination = timetable(south("T1", "10:00")).board(feed = live).destinations.single()
        assertEquals(PassageStatus.CANCELLED, destination.passages.first().status)
    }

    @Test
    fun `sans donnée pour l'arrêt, l'heure reste théorique`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "287", relationship = NO_DATA)))
        val board = timetable(south("T1", "10:00")).board(feed = live)
        assertTrue(board.realtimeAvailable)
        assertEquals(PassageStatus.SCHEDULED, board.passages("Gare Champagne TGV").first().status)
    }

    @Test
    fun `un flux interrompu n'est jamais présenté comme du temps réel`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 180)), trip("T2", relationship = ScheduleRelationship.CANCELED))
        val later = now.plusSeconds(5 * 60)
        val destination = timetable(south("T1", "10:00"), south("T2", "10:12")).board(at = later, feed = live).also {
            assertFalse(it.realtimeAvailable)
        }.destinations.single()

        val (first, second) = destination.passages
        assertEquals(PassageStatus.SCHEDULED, first.status)
        assertEquals(at(TUESDAY, "10:10:00"), first.expected)
        // La suppression annoncée peu avant l'interruption reste valable.
        assertEquals(PassageStatus.CANCELLED, second.status)
    }

    @Test
    fun `une course ajoutée apparaît avec sa destination`() {
        val live = feed(
            now,
            trip(
                "RENFORT",
                stop(sequence = 1, stopId = "287", departure = at(TUESDAY, "10:07:00")),
                stop(sequence = 2, stopId = "300", arrival = at(TUESDAY, "10:17:00")),
                relationship = ScheduleRelationship.ADDED,
            ),
        )
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Hôpital Debré").single()
        assertEquals(PassageStatus.REALTIME, passage.status)
        assertEquals(at(TUESDAY, "10:07:00"), passage.expected)
        assertEquals(null, passage.scheduled)
    }

    @Test
    fun `une course ajoutée dont l'identifiant existe déjà n'est pas comptée deux fois`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 60), relationship = ScheduleRelationship.ADDED))
        val board = timetable(south("T1", "10:00")).board(feed = live)
        assertEquals(1, board.passages("Gare Champagne TGV").count { it.expected < at(TUESDAY, "23:00:00") })
    }

    @Test
    fun `une mise à jour ne vise que sa journée d'exploitation`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 300), date = TUESDAY.plusDays(1)))
        val passages = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV")
        assertEquals(PassageStatus.SCHEDULED, passages.first().status)
    }

    @Test
    fun `une mise à jour sans date vise la course la plus proche`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 300), date = null))
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV").first()
        assertEquals(PassageStatus.REALTIME, passage.status)
        assertEquals(at(TUESDAY, "10:15:00"), passage.expected)
    }

    @Test
    fun `après minuit, la veille d'exploitation continue`() {
        val night = timetable(south("NUIT", "24:10"), south("MATIN", "05:00"))
        val board = night.board(at = at(TUESDAY.plusDays(1), "00:05:00"))
        assertEquals(
            listOf("NUIT" to at(TUESDAY.plusDays(1), "00:20:00"), "MATIN" to at(TUESDAY.plusDays(1), "05:10:00")),
            board.passages("Gare Champagne TGV").take(2).map { it.tripId to it.expected },
        )
    }

    @Test
    fun `en fin de service, les premiers trams du lendemain sont annoncés`() {
        val board = timetable(south("T1", "05:00")).board(at = at(TUESDAY, "23:50:00"))
        assertEquals(at(TUESDAY.plusDays(1), "05:10:00"), board.nextPassage?.expected)
    }

    @Test
    fun `le changement d'heure ne décale pas les horaires`() {
        // Nuit du samedi 27 au dimanche 28 mars 2027 : passage à l'heure d'été.
        val sunday = LocalDate.of(2027, 3, 28)
        val board = timetable(south("T1", "09:00", service = "SUNDAY")).board(at = at(sunday, "08:00:00"))
        assertEquals(at(sunday, "09:10:00"), board.nextPassage?.expected)
    }

    @Test
    fun `les destinations sont séparées et gardent un ordre stable`() {
        val grid = timetable(north("N1", "09:50"), north("N2", "10:00"), north("N3", "10:10"), south("S1", "10:05"), south("S2", "10:25"), debre("D1", "09:55"))
        val expected = listOf("Neufchâtel", "Gare Champagne TGV", "Hôpital Debré")
        assertEquals(expected, grid.board().destinations.map { it.destination })
        // D1 passe en premier, mais l'ordre d'affichage ne bouge pas.
        assertEquals("D1", grid.board().nextPassage?.tripId)
        assertEquals(expected, grid.board(at = now.plusSeconds(600)).destinations.map { it.destination })
    }

    @Test
    fun `à la gare TGV, seuls les départs sont affichés`() {
        val grid = timetable(south("ARRIVEE", "09:40"), north("DEPART", "10:06"))
        val board = DepartureBoardBuilder(grid).build(GARE_CHAMPAGNE_TGV, now, null)
        assertEquals(listOf("Neufchâtel"), board.destinations.map { it.destination })
        assertEquals("DEPART", board.nextPassage?.tripId)
    }
}
