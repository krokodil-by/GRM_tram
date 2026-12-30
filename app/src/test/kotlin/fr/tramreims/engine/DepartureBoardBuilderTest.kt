package fr.tramreims.engine

import com.google.transit.realtime.GtfsRealtime.TripDescriptor.ScheduleRelationship
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate.ScheduleRelationship.NO_DATA
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate.ScheduleRelationship.SKIPPED
import fr.tramreims.FakeFeed.feed
import fr.tramreims.FakeFeed.stop
import fr.tramreims.FakeFeed.trip
import fr.tramreims.FakeGtfs
import fr.tramreims.FakeGtfs.DANTON
import fr.tramreims.FakeGtfs.GARE_TGV
import fr.tramreims.FakeGtfs.bus
import fr.tramreims.FakeGtfs.debre
import fr.tramreims.FakeGtfs.north
import fr.tramreims.FakeGtfs.south
import fr.tramreims.FakeGtfs.timetable
import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.Timetable
import fr.tramreims.realtime.RealtimeFeed
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les courses fictives vers le sud passent à Danton-Rauseo dix minutes après leur départ. */
class DepartureBoardBuilderTest {
    private val now = at(TUESDAY, "10:00:00")

    private fun Timetable.board(
        at: Instant = now,
        feed: RealtimeFeed? = null,
        stop: String = DANTON,
        shows: (Direction) -> Boolean = { true },
    ): DepartureBoard = DepartureBoardBuilder(this).build(station(stop)!!, at, feed, shows)

    private fun DepartureBoard.passages(destination: String) =
        directions.single { it.direction.destination == destination }.passages

    private fun DepartureBoard.names() = directions.map { "${it.direction.line.name} ${it.direction.destination}" }

    @Test
    fun `sans temps réel, tout est annoncé comme théorique`() {
        val board = timetable(south("T1", "10:00"), south("T2", "10:12"), north("T3", "09:50")).board()

        assertFalse(board.realtimeAvailable)
        assertEquals(listOf(at(TUESDAY, "10:10:00"), at(TUESDAY, "10:22:00")), board.passages("Gare Champagne TGV").map { it.expected })
        assertEquals(listOf(at(TUESDAY, "10:10:00")), board.passages("Neufchâtel").map { it.expected })
        assertTrue(board.directions.flatMap { it.passages }.all { it.status == PassageStatus.SCHEDULED })
    }

    @Test
    fun `l'heure en temps réel remplace l'heure théorique`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "286", departure = at(TUESDAY, "10:13:30"))))
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV").single()

        assertEquals(PassageStatus.REALTIME, passage.status)
        assertEquals(at(TUESDAY, "10:13:30"), passage.expected)
        assertEquals(at(TUESDAY, "10:10:00"), passage.scheduled)
        assertEquals("comme les heures affichées, 10:10 puis 10:13", 3, passage.delayMinutes)
    }

    @Test
    fun `un retard peut inverser l'ordre des passages`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 900)))
        val board = timetable(south("T1", "10:00"), south("T2", "10:05")).board(feed = live)
        assertEquals(listOf("T2", "T1"), board.passages("Gare Champagne TGV").map { it.tripId })
    }

    @Test
    fun `un véhicule en retard reste affiché après son heure théorique`() {
        val late = at(TUESDAY, "10:20:00")
        val live = feed(late, trip("T1", stop(sequence = 2, delay = 900)))
        val passage = timetable(south("T1", "10:00")).board(at = late, feed = live).passages("Gare Champagne TGV").first()
        assertEquals(at(TUESDAY, "10:25:00"), passage.expected)
    }

    @Test
    fun `une heure recopiée de la grille n'est pas présentée comme du temps réel`() {
        fun status(event: StopTimeUpdate) = timetable(south("T1", "10:00"))
            .board(feed = feed(now, trip("T1", event))).passages("Gare Champagne TGV").single().status

        // L'exploitant n'indique pas d'écart pour les véhicules qu'il ne suit pas.
        assertEquals(PassageStatus.SCHEDULED, status(stop(sequence = 2, departure = at(TUESDAY, "10:10:00"))))
        assertEquals(PassageStatus.REALTIME, status(stop(sequence = 2, departure = at(TUESDAY, "10:10:20"))))
        assertEquals(PassageStatus.REALTIME, status(stop(sequence = 2, delay = 0)))
    }

    @Test
    fun `un arrêt omis par le flux reste théorique, à l'heure décalée du retard de la course`() {
        val live = feed(now, trip("T1", stop(sequence = 1, delay = 120), stop(sequence = 3, delay = 300)))
        val passage = timetable(south("T1", "10:00")).board(feed = live).passages("Gare Champagne TGV").single()
        assertEquals(PassageStatus.SCHEDULED, passage.status)
        assertEquals("retard de l'arrêt précédent", at(TUESDAY, "10:12:00"), passage.expected)
    }

    @Test
    fun `un véhicule en retard ne disparaît pas quand le flux omet l'arrêt`() {
        val late = at(TUESDAY, "10:12:00")
        val live = feed(late, trip("T1", stop(sequence = 1, delay = 300)))
        val board = timetable(south("T1", "10:00"), south("T2", "10:12")).board(at = late, feed = live)
        assertEquals("T1", board.nextPassage?.tripId)
        assertEquals(at(TUESDAY, "10:15:00"), board.nextPassage?.expected)
    }

    @Test
    fun `quand le flux ne décrit que la suite du parcours, le véhicule est passé ou reste à venir`() {
        fun next(delay: Int) = timetable(south("T1", "10:00"), south("T2", "10:12"))
            .board(feed = feed(now, trip("T1", stop(sequence = 3, stopId = "409", delay = delay)))).nextPassage

        assertEquals("déjà passé", "T2", next(delay = -700)?.tripId)
        // Le flux omet souvent le départ du terminus, même longtemps à l'avance.
        assertEquals("T1" to PassageStatus.SCHEDULED, next(delay = 60)?.let { it.tripId to it.status })
        assertEquals(at(TUESDAY, "10:11:00"), next(delay = 60)?.expected)
    }

    @Test
    fun `une course supprimée est écartée des prochains passages mais reste consultable`() {
        val live = feed(now, trip("T1", relationship = ScheduleRelationship.CANCELED))
        val destination = timetable(south("T1", "10:00"), south("T2", "10:12")).board(feed = live).directions.single()
        assertEquals(listOf("T2"), destination.upcoming.map { it.tripId }.take(1))
        assertEquals(PassageStatus.CANCELLED, destination.passages.first().status)
    }

    @Test
    fun `un arrêt non desservi est traité comme une suppression`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "286", relationship = SKIPPED)))
        val destination = timetable(south("T1", "10:00")).board(feed = live).directions.single()
        assertEquals(PassageStatus.CANCELLED, destination.passages.first().status)
    }

    @Test
    fun `sans donnée pour l'arrêt, l'heure reste théorique`() {
        val live = feed(now, trip("T1", stop(sequence = 2, stopId = "286", relationship = NO_DATA)))
        val board = timetable(south("T1", "10:00")).board(feed = live)
        assertTrue(board.realtimeAvailable)
        assertEquals(PassageStatus.SCHEDULED, board.passages("Gare Champagne TGV").first().status)
    }

    @Test
    fun `un flux interrompu n'est jamais présenté comme du temps réel`() {
        val live = feed(now, trip("T1", stop(sequence = 2, delay = 180)), trip("T2", relationship = ScheduleRelationship.CANCELED))
        val later = now + RealtimeFeed.MAX_AGE + Duration.ofSeconds(1)
        val destination = timetable(south("T1", "10:00"), south("T2", "10:12")).board(at = later, feed = live).also {
            assertFalse(it.realtimeAvailable)
        }.directions.single()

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
                stop(sequence = 1, stopId = "286", departure = at(TUESDAY, "10:07:00")),
                stop(sequence = 2, stopId = "409", arrival = at(TUESDAY, "10:17:00")),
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
    fun `en fin de service, les premiers départs du lendemain sont annoncés`() {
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
    fun `le retard d'une course n'est pas prolongé au-delà d'une heure`() {
        // Dix minutes séparent chaque arrêt : le nôtre est à une heure dix du dernier décrit.
        val stops = List(7) { "409" } + "776" + "581"
        val far = FakeGtfs.Trip("LOIN", "NEUFCHATEL", "10:00", stops)
        val live = feed(now, trip("LOIN", stop(sequence = 1, delay = 240)))
        val passage = timetable(far).board(feed = live, stop = GARE_TGV).passages("Neufchâtel").first()
        assertEquals(PassageStatus.SCHEDULED, passage.status)
        assertEquals(passage.scheduled, passage.expected)
    }

    @Test
    fun `les destinations gardent un ordre stable, les plus fréquentes d'abord`() {
        val grid = timetable(north("N1", "09:50"), north("N2", "10:00"), north("N3", "10:10"), south("S1", "10:05"), south("S2", "10:25"), debre("D1", "09:55"))
        val expected = listOf("TRAM Neufchâtel", "TRAM Gare Champagne TGV", "TRAM Hôpital Debré")
        assertEquals(expected, grid.board().names())
        // D1 passe en premier, mais l'ordre d'affichage ne bouge pas.
        assertEquals("D1", grid.board().nextPassage?.tripId)
        assertEquals(expected, grid.board(at = now.plusSeconds(600)).names())
    }

    @Test
    fun `au terminus, seuls les départs sont affichés`() {
        val board = timetable(south("ARRIVEE", "09:40"), north("DEPART", "10:06")).board(stop = GARE_TGV)
        assertEquals(listOf("TRAM Neufchâtel"), board.names())
        assertEquals("DEPART", board.nextPassage?.tripId)
    }

    @Test
    fun `tram et bus d'un même arrêt, le tram d'abord`() {
        val live = feed(now, trip("B1", stop(sequence = 1, delay = 120), route = "U21"))
        val board = timetable(bus("B1", "10:02"), north("N1", "10:06")).board(feed = live, stop = GARE_TGV)
        assertEquals(listOf("TRAM Neufchâtel", "21 C.C. Cormontreuil"), board.names())
        assertEquals(at(TUESDAY, "10:04:00"), board.passages("C.C. Cormontreuil").first().expected)
        assertEquals(PassageStatus.REALTIME, board.passages("C.C. Cormontreuil").first().status)
    }

    @Test
    fun `ne montre que les lignes et les destinations choisies`() {
        val grid = timetable(bus("B1", "10:02"), north("N1", "10:06"), north("N2", "10:20", headsign = "HOPITAL DEBRE"))
        assertEquals(
            listOf("TRAM Neufchâtel"),
            grid.board(stop = GARE_TGV) { it.line.id == "TRAM" && it.destination != "Hôpital Debré" }.names(),
        )
    }

    @Test
    fun `une course ajoutée respecte aussi le choix des lignes`() {
        val added = trip(
            "RENFORT",
            stop(sequence = 1, stopId = "776", departure = at(TUESDAY, "10:07:00")),
            stop(sequence = 2, stopId = "410", arrival = at(TUESDAY, "10:17:00")),
            relationship = ScheduleRelationship.ADDED,
            route = "U21",
        )
        val grid = timetable(bus("B1", "11:02"), north("N1", "10:06"))
        assertEquals("RENFORT", grid.board(feed = feed(now, added), stop = GARE_TGV).passages("Hôpital Debré").single().tripId)
        assertEquals(
            listOf("TRAM Neufchâtel"),
            grid.board(feed = feed(now, added), stop = GARE_TGV) { it.line.id == "TRAM" }.names(),
        )
    }
}
