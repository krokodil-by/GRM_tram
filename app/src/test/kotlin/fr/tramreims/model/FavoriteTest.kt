package fr.tramreims.model

import fr.tramreims.Samples.busC
import fr.tramreims.Samples.busU5
import fr.tramreims.Samples.debre
import fr.tramreims.Samples.gareTgvDirection
import fr.tramreims.Samples.neufchatel
import fr.tramreims.Samples.tram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteTest {
    private val saintRemi = Direction(busC, "Saint-Remi")
    private val station = Station(
        "1", "Opéra", 49.25, 4.03, listOf("11"), listOf(neufchatel, gareTgvDirection, debre, saintRemi),
    )
    private val favorite = Favorite.of(station)

    private fun shown(favorite: Favorite) = station.directions.filter(favorite::shows)

    @Test
    fun `un nouvel arrêt montre tout, y compris une ligne ajoutée plus tard`() {
        assertEquals(station.directions, shown(favorite))
        assertTrue(favorite.shows(Direction(busU5, "Hôpital Robert Debré")))
        assertEquals("Opéra", favorite.name)
        assertEquals("Travail", favorite.copy(customName = "Travail").name)
    }

    @Test
    fun `retirer une ligne puis la remettre`() {
        val tramOnly = favorite.withLine(station, busC, shown = false)
        assertEquals(setOf("TRAM"), tramOnly.lineIds)
        assertFalse(tramOnly.shows(saintRemi))
        assertFalse("une ligne future n'apparaît pas d'elle-même", tramOnly.shows(Direction(busU5, "Ailleurs")))

        val all = tramOnly.withLine(station, busC, shown = true)
        assertNull("à nouveau toutes les lignes, même futures", all.lineIds)
        assertEquals(favorite, all)
    }

    @Test
    fun `masquer une destination laisse apparaître les inhabituelles`() {
        val changed = favorite.withDirection(debre, shown = false)
        assertEquals(listOf(neufchatel, gareTgvDirection, saintRemi), shown(changed))
        assertTrue(changed.shows(Direction(tram, "Léon Blum")))
        assertEquals(favorite, changed.withDirection(debre, shown = true))
    }

    @Test
    fun `une ligne retrouve ses destinations quand elle est remise`() {
        val partial = favorite.withDirection(debre, shown = false)
            .withLine(station, tram, shown = false).withLine(station, tram, shown = true)
        assertEquals("le choix fait avant est gardé", listOf(neufchatel, gareTgvDirection, saintRemi), shown(partial))

        val hidden = listOf(neufchatel, gareTgvDirection, debre).fold(favorite) { it, direction -> it.withDirection(direction, false) }
        assertEquals(listOf(saintRemi), shown(hidden))
        assertEquals("tout était masqué : tout revient", station.directions, shown(hidden.withLine(station, tram, shown = true)))
    }

    @Test
    fun `les favoris de départ sont limités au tram`() {
        assertEquals(listOf("Danton-Rauseo", "Gare Champagne TGV"), Favorite.DEFAULTS.map { it.name })
        assertTrue(Favorite.DEFAULTS.all { it.shows(neufchatel) && !it.shows(saintRemi) })
    }
}
