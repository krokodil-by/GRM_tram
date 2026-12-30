package fr.tramreims.model

import fr.tramreims.Samples.busC
import fr.tramreims.Samples.busU5
import fr.tramreims.Samples.debre
import fr.tramreims.Samples.gareTgvDirection
import fr.tramreims.Samples.neufchatel
import fr.tramreims.Samples.tram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteTest {
    private val saintRemi = Direction(busC, "Saint-Remi")
    private val station = station(neufchatel, gareTgvDirection, debre, saintRemi)
    private val favorite = Favorite.of(station)

    private fun station(vararg directions: Direction) =
        Station("1", "Opéra", 49.25, 4.03, listOf("11"), directions.toList())

    private fun shown(favorite: Favorite) = station.directions.filter(favorite::shows)

    @Test
    fun `un nouvel arrêt montre tout, y compris une ligne ajoutée plus tard`() {
        assertEquals(station.directions, shown(favorite))
        assertEquals(emptySet<Direction>(), favorite.chosen(station))
        assertTrue(favorite.shows(Direction(busU5, "Hôpital Robert Debré")))
        assertEquals("Opéra", favorite.name)
        assertEquals("Travail", favorite.copy(customName = "Travail").name)
    }

    @Test
    fun `n'afficher qu'une direction, puis en ajouter une autre`() {
        val one = favorite.copy(customName = "Travail").choosing(station, setOf(gareTgvDirection))
        assertEquals(listOf(gareTgvDirection), shown(one))
        assertEquals(setOf(gareTgvDirection), one.chosen(station))
        assertFalse("une autre ligne n'apparaît pas d'elle-même", one.shows(Direction(busU5, "Ailleurs")))
        assertEquals("Travail", one.name)

        val two = one.choosing(station, one.chosen(station) + saintRemi)
        assertEquals(listOf(gareTgvDirection, saintRemi), shown(two))
        assertEquals(one, two.choosing(station, two.chosen(station) - saintRemi))
    }

    @Test
    fun `tout choisir ou ne rien choisir revient à tout afficher`() {
        val one = favorite.choosing(station, setOf(gareTgvDirection))
        assertEquals(favorite, one.choosing(station, emptySet()))
        assertEquals(favorite, one.choosing(station, station.directions.toSet()))
    }

    @Test
    fun `une destination inhabituelle d'une ligne choisie apparaît d'elle-même`() {
        val one = favorite.choosing(station, setOf(gareTgvDirection))
        assertTrue(one.shows(Direction(tram, "Léon Blum")))
    }

    @Test
    fun `si plus rien de ce qui était choisi ne dessert l'arrêt, tout y est affiché`() {
        val one = favorite.choosing(station, setOf(saintRemi))
        assertEquals(emptySet<Direction>(), one.chosen(station(neufchatel, gareTgvDirection)))
    }

    @Test
    fun `les choix enregistrés par les versions précédentes gardent leur sens`() {
        val tramOnly = favorite.copy(lineIds = setOf("TRAM"))
        assertEquals(setOf(neufchatel, gareTgvDirection, debre), tramOnly.chosen(station))
        assertEquals("rien d'autre que le tram ici", emptySet<Direction>(), tramOnly.chosen(station(neufchatel, debre)))

        val withoutDebre = favorite.copy(hidden = setOf(HiddenDestination("TRAM", "Hôpital Debré")))
        assertEquals(setOf(neufchatel, gareTgvDirection, saintRemi), withoutDebre.chosen(station))
    }
}
