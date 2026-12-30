package fr.tramreims.engine

import fr.tramreims.TUESDAY
import fr.tramreims.at
import fr.tramreims.realtime.RealtimeFeed
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshPolicyTest {
    private val now = at(TUESDAY, "14:32:00")

    private fun maxAge(locked: Boolean, live: Boolean, metered: Boolean = true, minutes: Long? = 4) =
        RefreshPolicy.maxAge(locked, live, metered, minutes?.let { now + Duration.ofMinutes(it) }, now)

    @Test
    fun `suivi en direct sur l'écran de verrouillage - trente secondes`() {
        assertEquals(Duration.ofSeconds(30), maxAge(locked = true, live = true))
    }

    @Test
    fun `sans suivi en direct, l'alarme de chaque minute suffit à redemander le temps réel`() {
        assertTrue(maxAge(locked = true, live = false) < Duration.ofMinutes(1))
    }

    @Test
    fun `téléphone déverrouillé - ménage le forfait, pas le Wi-Fi`() {
        assertTrue(maxAge(locked = false, live = false, metered = true) >= Duration.ofMinutes(3))
        assertTrue(maxAge(locked = false, live = false, metered = false) < Duration.ofMinutes(1))
    }

    @Test
    fun `le temps réel est toujours redemandé avant de se périmer`() {
        for (locked in listOf(true, false)) for (live in listOf(true, false)) for (metered in listOf(true, false)) {
            assertTrue(maxAge(locked, live, metered) < RealtimeFeed.MAX_AGE)
        }
    }

    @Test
    fun `hors service, le réseau est presque laissé au repos`() {
        assertEquals(Duration.ofMinutes(10), maxAge(locked = true, live = true, minutes = 240))
    }

    @Test
    fun `sans horaires, continue d'essayer`() {
        assertEquals(Duration.ofSeconds(30), maxAge(locked = true, live = true, minutes = null))
    }
}
