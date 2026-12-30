package fr.tramreims.engine

import fr.tramreims.PARIS
import fr.tramreims.Samples.busU5
import fr.tramreims.Samples.debre
import fr.tramreims.Samples.gareTgvDirection
import fr.tramreims.Samples.neufchatel
import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardSummaryTest {
    private val now = at(TUESDAY, "14:32:00")

    private fun passage(direction: Direction, time: Instant, status: PassageStatus = PassageStatus.REALTIME) =
        Passage("$direction $time", direction, time, time, status)

    private fun board(vararg passages: Passage) = DepartureBoard(
        computedAt = now,
        directions = passages.groupBy { it.direction }.map { (direction, list) -> DirectionPassages(direction, list) },
        realtimeAvailable = true,
    )

    private fun inMinutes(minutes: Long) = now + Duration.ofMinutes(minutes)

    @Test
    fun `retient les deux prochains passages, sans les supprimés`() {
        val board = board(
            passage(neufchatel, inMinutes(2), PassageStatus.CANCELLED),
            passage(neufchatel, inMinutes(9)),
            passage(neufchatel, inMinutes(17)),
            passage(neufchatel, inMinutes(25)),
        )
        val row = board.summary().single()
        assertEquals(inMinutes(9), row.first.expected)
        assertEquals(inMinutes(17), row.second?.expected)
        assertNull("deuxième passage désactivé", board.summary(second = false).single().second)
    }

    @Test
    fun `écarte une destination qui n'est pas desservie en ce moment`() {
        val rows = board(
            passage(neufchatel, inMinutes(4)),
            passage(debre, inMinutes(9 * 60)),
        ).summary()
        assertEquals(listOf(neufchatel), rows.map { it.direction })
    }

    @Test
    fun `la nuit, annonce les premiers départs du lendemain`() {
        val rows = board(
            passage(neufchatel, inMinutes(300)),
            passage(gareTgvDirection, inMinutes(340)),
        ).summary()
        assertEquals(2, rows.size)
    }

    @Test
    fun `faute de place, garde les départs les plus proches sans changer leur ordre`() {
        val bus = Direction(busU5, "Hôpital Robert Debré")
        val rows = board(
            passage(neufchatel, inMinutes(6)),
            passage(gareTgvDirection, inMinutes(20)),
            passage(bus, inMinutes(2)),
        ).summary()
        assertEquals(listOf(neufchatel, bus), rows.soonest(2).map { it.direction })
        assertEquals(listOf(bus), rows.soonest(1).map { it.direction })
        assertEquals(rows, rows.soonest(3))
    }

    @Test
    fun `aucun passage, aucune ligne`() {
        assertTrue(board().summary().isEmpty())
        assertNull(board().summary().nextChangeAfter(now))
    }

    @Test
    fun `l'affichage est recalculé exactement quand il change`() {
        // Le texte affiché reste identique jusqu'à l'instant annoncé, et change à cet instant.
        for (seconds in listOf(20L, 59L, 60L, 61L, 250L, 3_599L, 3_600L, 4_000L)) {
            val passage = passage(neufchatel, now.plusSeconds(seconds), PassageStatus.SCHEDULED)
            val change = listOf(SummaryRow(neufchatel, passage, null)).nextChangeAfter(now)!!
            val before = WaitTime.until(passage.expected, now, PARIS)
            assertEquals("$seconds s", before, WaitTime.until(passage.expected, change.minusMillis(1), PARIS))
            val gone = change > passage.expected
            assertTrue("$seconds s", gone || before != WaitTime.until(passage.expected, change, PARIS))
        }
    }
}
