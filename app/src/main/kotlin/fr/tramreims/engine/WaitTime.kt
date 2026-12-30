package fr.tramreims.engine

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Attente prête à afficher : « 4 » + « min », ou une heure (« 05:12 ») sans unité. */
data class WaitTime(val value: String, val unit: String?) {
    override fun toString(): String = if (unit == null) value else "$value $unit"

    companion object {
        private val clock = DateTimeFormatter.ofPattern("HH:mm")
        private val COUNTDOWN_LIMIT: Duration = Duration.ofHours(1)

        /**
         * Minutes entières restantes, arrondies par défaut : mieux vaut annoncer « 3 min » pour
         * 3 min 50 s que laisser croire à une minute de plus. Au-delà d'une heure, l'heure de
         * passage est plus parlante.
         */
        fun until(expected: Instant, now: Instant, zone: ZoneId): WaitTime {
            val remaining = Duration.between(now, expected)
            return when {
                remaining >= COUNTDOWN_LIMIT -> atClock(expected, zone)
                remaining < Duration.ofMinutes(1) -> WaitTime("<1", "min")
                else -> WaitTime(remaining.toMinutes().toString(), "min")
            }
        }

        /** Heure de passage : elle reste juste même si l'affichage n'est plus mis à jour. */
        fun atClock(expected: Instant, zone: ZoneId): WaitTime = WaitTime(clockTime(expected, zone), null)

        fun clockTime(instant: Instant, zone: ZoneId): String = clock.format(instant.atZone(zone))
    }
}
