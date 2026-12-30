package fr.tramreims.engine

import fr.tramreims.PARIS
import fr.tramreims.TUESDAY
import fr.tramreims.at
import org.junit.Assert.assertEquals
import org.junit.Test

class WaitTimeTest {
    private val now = at(TUESDAY, "10:00:00")

    private fun wait(seconds: Long) = WaitTime.until(now.plusSeconds(seconds), now, PARIS).toString()

    @Test
    fun `arrondit les minutes par défaut`() {
        assertEquals("3 min", wait(3 * 60 + 50))
        assertEquals("3 min", wait(3 * 60))
        assertEquals("2 min", wait(3 * 60 - 1))
    }

    @Test
    fun `annonce moins d'une minute à l'approche`() {
        assertEquals("<1 min", wait(59))
        assertEquals("<1 min", wait(-10))
    }

    @Test
    fun `affiche l'heure au-delà d'une heure d'attente`() {
        assertEquals("59 min", wait(3_599))
        assertEquals("11:00", wait(3_600))
        assertEquals("05:12", WaitTime.until(at(TUESDAY.plusDays(1), "05:12:00"), now, PARIS).toString())
    }
}
