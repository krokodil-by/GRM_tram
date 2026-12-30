package fr.tramreims.engine

import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.DestinationPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.TramStop
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardSummaryTest {
    private val now = at(TUESDAY, "14:32:00")

    private fun passage(destination: String, time: Instant, status: PassageStatus = PassageStatus.REALTIME) =
        Passage("$destination $time", destination, time, time, status)

    private fun board(vararg passages: Passage) = DepartureBoard(
        stop = TramStop.DANTON_RAUSEO,
        computedAt = now,
        destinations = passages.groupBy { it.destination }.map { (name, list) -> DestinationPassages(name, list) },
        realtimeAvailable = true,
    )

    private fun inMinutes(minutes: Long) = now + Duration.ofMinutes(minutes)

    @Test
    fun `retient les deux prochains passages, sans les supprimés`() {
        val rows = board(
            passage("Neufchâtel", inMinutes(2), PassageStatus.CANCELLED),
            passage("Neufchâtel", inMinutes(9)),
            passage("Neufchâtel", inMinutes(17)),
            passage("Neufchâtel", inMinutes(25)),
        ).summary()
        assertEquals(1, rows.size)
        assertEquals(inMinutes(9), rows[0].first.expected)
        assertEquals(inMinutes(17), rows[0].second?.expected)
    }

    @Test
    fun `écarte une destination qui n'est pas desservie en ce moment`() {
        val rows = board(
            passage("Neufchâtel", inMinutes(4)),
            passage("Hôpital Debré", inMinutes(9 * 60)),
        ).summary()
        assertEquals(listOf("Neufchâtel"), rows.map { it.destination })
    }

    @Test
    fun `la nuit, annonce les premiers trams du lendemain`() {
        val rows = board(
            passage("Neufchâtel", inMinutes(300)),
            passage("Gare Champagne TGV", inMinutes(340)),
        ).summary()
        assertEquals(2, rows.size)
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
            val passage = passage("Neufchâtel", now.plusSeconds(seconds), PassageStatus.SCHEDULED)
            val change = listOf(SummaryRow("Neufchâtel", passage, null)).nextChangeAfter(now)!!
            val zone = fr.tramreims.PARIS
            val before = WaitTime.until(passage.expected, now, zone)
            assertEquals("$seconds s", before, WaitTime.until(passage.expected, change.minusMillis(1), zone))
            val gone = change > passage.expected
            assertTrue("$seconds s", gone || before != WaitTime.until(passage.expected, change, zone))
        }
    }
}
