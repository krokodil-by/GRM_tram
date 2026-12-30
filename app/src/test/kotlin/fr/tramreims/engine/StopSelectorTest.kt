package fr.tramreims.engine

import fr.tramreims.location.distanceMeters
import fr.tramreims.model.TramStop
import fr.tramreims.model.TramStop.DANTON_RAUSEO
import fr.tramreims.model.TramStop.GARE_CHAMPAGNE_TGV
import org.junit.Assert.assertEquals
import org.junit.Test

class StopSelectorTest {

    /** Point situé à une fraction du trajet de Danton-Rauseo (0) vers la gare TGV (1). */
    private fun along(fraction: Double) = GeoPoint(
        DANTON_RAUSEO.latitude + (GARE_CHAMPAGNE_TGV.latitude - DANTON_RAUSEO.latitude) * fraction,
        DANTON_RAUSEO.longitude + (GARE_CHAMPAGNE_TGV.longitude - DANTON_RAUSEO.longitude) * fraction,
    )

    @Test
    fun `les deux arrêts sont distants d'un peu plus de six kilomètres`() {
        val distance = distanceMeters(
            DANTON_RAUSEO.latitude, DANTON_RAUSEO.longitude,
            GARE_CHAMPAGNE_TGV.latitude, GARE_CHAMPAGNE_TGV.longitude,
        )
        assertEquals(6_340.0, distance, 60.0)
    }

    @Test
    fun `choisit l'arrêt le plus proche au premier lancement`() {
        assertEquals(DANTON_RAUSEO, StopSelector.select(null, along(0.1)))
        assertEquals(GARE_CHAMPAGNE_TGV, StopSelector.select(null, along(0.9)))
    }

    @Test
    fun `bascule d'un arrêt à l'autre au cours du trajet, une seule fois`() {
        val route = (0..100).map { along(it / 100.0) }
        for (path in listOf(route, route.reversed())) {
            var current: TramStop? = null
            val sequence = path.map { position -> StopSelector.select(current, position).also { current = it } }
            assertEquals(2, sequence.zipWithNext().count { (a, b) -> a != b } + 1)
        }
    }

    @Test
    fun `conserve l'arrêt courant autour du point milieu`() {
        for (fraction in listOf(0.45, 0.5, 0.55)) {
            assertEquals(DANTON_RAUSEO, StopSelector.select(DANTON_RAUSEO, along(fraction)))
            assertEquals(GARE_CHAMPAGNE_TGV, StopSelector.select(GARE_CHAMPAGNE_TGV, along(fraction)))
        }
    }

    @Test
    fun `une localisation approximative suffit une fois arrivé`() {
        // La position approximative d'Android peut s'écarter d'environ deux kilomètres.
        val error = 2_000.0 / 111_195.0
        for (stop in TramStop.entries) {
            val other = TramStop.entries.single { it != stop }
            for (angle in 0 until 360 step 15) {
                val radians = Math.toRadians(angle.toDouble())
                val position = GeoPoint(
                    stop.latitude + error * Math.cos(radians),
                    stop.longitude + error * Math.sin(radians) / Math.cos(Math.toRadians(stop.latitude)),
                )
                assertEquals(stop, StopSelector.select(other, position))
            }
        }
    }
}
