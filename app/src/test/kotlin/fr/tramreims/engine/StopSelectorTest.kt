package fr.tramreims.engine

import fr.tramreims.Samples
import fr.tramreims.location.distanceMeters
import fr.tramreims.model.Favorite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopSelectorTest {
    private val danton = Samples.dantonFavorite
    private val gare = Samples.gareFavorite
    private val favorites = Samples.favorites

    private fun stop(name: String, latitude: Double, longitude: Double) = Favorite(name, name, latitude, longitude)

    /** Point situé à une fraction du trajet entre deux arrêts. */
    private fun between(from: Favorite, to: Favorite, fraction: Double, accuracy: Double = 0.0) = GeoPoint(
        from.latitude + (to.latitude - from.latitude) * fraction,
        from.longitude + (to.longitude - from.longitude) * fraction,
        accuracy,
    )

    /** Point à [meters] d'un arrêt, dans la direction donnée en degrés. */
    private fun around(stop: Favorite, meters: Double, angle: Int, accuracy: Double = 0.0): GeoPoint {
        val degrees = meters / 111_195.0
        val radians = Math.toRadians(angle.toDouble())
        return GeoPoint(
            stop.latitude + degrees * Math.cos(radians),
            stop.longitude + degrees * Math.sin(radians) / Math.cos(Math.toRadians(stop.latitude)),
            accuracy,
        )
    }

    /** Favori affiché à chaque étape d'un déplacement. */
    private fun follow(start: Favorite?, favorites: List<Favorite>, path: List<GeoPoint>): List<Favorite?> {
        var current = start
        return path.map { position -> StopSelector.select(current, favorites, position).also { current = it } }
    }

    private fun changes(sequence: List<Favorite?>) = sequence.zipWithNext().count { (a, b) -> a != b }

    @Test
    fun `les deux favoris de départ sont distants d'un peu plus de six kilomètres`() {
        assertEquals(6_340.0, distanceMeters(danton.latitude, danton.longitude, gare.latitude, gare.longitude), 60.0)
    }

    @Test
    fun `choisit l'arrêt le plus proche au premier lancement, sans favori rien`() {
        assertEquals(danton, StopSelector.select(null, favorites, between(danton, gare, 0.1)))
        assertEquals(gare, StopSelector.select(null, favorites, between(danton, gare, 0.9)))
        assertNull(StopSelector.select(null, emptyList(), between(danton, gare, 0.5)))
    }

    @Test
    fun `bascule d'un arrêt à l'autre au cours du trajet, une seule fois`() {
        val route = (0..100).map { between(danton, gare, it / 100.0) }
        assertEquals(1, changes(follow(null, favorites, route)))
        assertEquals(1, changes(follow(null, favorites, route.reversed())))
    }

    @Test
    fun `conserve l'arrêt courant autour du point milieu`() {
        for (fraction in listOf(0.45, 0.5, 0.55)) {
            assertEquals(danton, StopSelector.select(danton, favorites, between(danton, gare, fraction)))
            assertEquals(gare, StopSelector.select(gare, favorites, between(danton, gare, fraction)))
        }
    }

    @Test
    fun `une localisation approximative suffit une fois arrivé`() {
        // La position approximative d'Android peut s'écarter d'environ deux kilomètres.
        for ((stop, other) in listOf(danton to gare, gare to danton)) {
            for (angle in 0 until 360 step 15) {
                assertEquals(stop, StopSelector.select(other, favorites, around(stop, 2_000.0, angle, accuracy = 2_000.0)))
            }
        }
    }

    @Test
    fun `dix favoris le long d'une ligne sont suivis dans l'ordre, sans aller-retour`() {
        val stops = (0 until 10).map { stop("Arrêt $it", 49.2200 + it * 0.0045, 4.0200) }
        // Un relevé tous les 25 mètres, avec 60 mètres d'erreur d'un côté puis de l'autre.
        val path = (0..180).map { step ->
            val latitude = stops.first().latitude + (stops.last().latitude - stops.first().latitude) * step / 180
            around(stop("ici", latitude, 4.0200), 60.0, if (step % 2 == 0) 0 else 180, accuracy = 60.0)
        }
        val sequence = follow(null, stops, path)
        assertEquals(stops, sequence.distinct())
        assertEquals(stops.size - 1, changes(sequence))
    }

    @Test
    fun `une position trop vague ne départage pas deux arrêts voisins`() {
        val near = stop("Voisin", danton.latitude + 0.0030, danton.longitude)
        val stops = listOf(danton, near)
        assertEquals("précise", near, StopSelector.select(danton, stops, around(near, 5.0, 0, accuracy = 20.0)))
        assertEquals("vague", danton, StopSelector.select(danton, stops, around(near, 5.0, 0, accuracy = 1_500.0)))
        assertTrue(StopSelector.needsPrecision(stops))
        assertFalse(StopSelector.needsPrecision(favorites))
    }

    @Test
    fun `un favori supprimé cède la place au plus proche`() {
        assertEquals(gare, StopSelector.select(null, listOf(gare), between(danton, gare, 0.0)))
    }
}
