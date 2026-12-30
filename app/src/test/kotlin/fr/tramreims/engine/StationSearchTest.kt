package fr.tramreims.engine

import fr.tramreims.model.Favorite
import fr.tramreims.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationSearchTest {
    private fun station(name: String, id: String = name, latitude: Double = 49.25, longitude: Double = 4.03) =
        Station(id, name, latitude, longitude, listOf("$id-1"), emptyList())

    private val stations = listOf(
        "Aristide Briand", "Cathédrale", "Danton-Rauseo", "Gare Centre", "Gare de Champagne-Ardenne TGV",
        "Hôpital Debré", "Opéra-Cathédrale", "Parking Gare", "Saint-Nicaise",
    ).map { station(it) }

    private fun find(query: String) = StationSearch.find(stations, query).map { it.name }

    @Test
    fun `ignore les accents, les capitales et la ponctuation`() {
        assertEquals(listOf("Hôpital Debré"), find("hopital debre"))
        assertEquals(listOf("Danton-Rauseo"), find("DANTON RAU"))
        assertEquals(listOf("Saint-Nicaise"), find("saint nic"))
    }

    @Test
    fun `place d'abord les noms qui commencent par la saisie`() {
        assertEquals(listOf("Gare Centre", "Gare de Champagne-Ardenne TGV", "Parking Gare"), find("gare"))
        assertEquals(listOf("Cathédrale", "Opéra-Cathédrale"), find("cath"))
    }

    @Test
    fun `accepte des mots dans le désordre et des morceaux de mots`() {
        assertEquals(listOf("Gare de Champagne-Ardenne TGV"), find("tgv champ"))
        assertEquals(listOf("Danton-Rauseo"), find("auseo"))
    }

    @Test
    fun `une saisie vide montre tout, une saisie inconnue rien`() {
        assertEquals(stations.map { it.name }, find("  "))
        assertEquals(emptyList<String>(), find("montparnasse"))
    }

    @Test
    fun `retrouve l'arrêt d'un favori même renuméroté`() {
        val favorite = Favorite("208401", "Danton-Rauseo", 49.2709263, 4.0214951)
        val same = station("Nouveau nom", "208401", latitude = 49.3, longitude = 4.0215)
        val moved = station("Danton-Rauseo", "999", latitude = 49.2712, longitude = 4.0215)
        val neighbour = station("Autre arrêt", "998", latitude = 49.2710, longitude = 4.0215)
        val far = station("Danton-Rauseo", "997", latitude = 49.2760, longitude = 4.0215)
        assertEquals("identifiant conservé", same, StationSearch.match(listOf(moved, same), favorite))
        assertEquals("même nom, à deux pas", moved, StationSearch.match(listOf(neighbour, moved), favorite))
        assertEquals("renommé et renuméroté", neighbour, StationSearch.match(listOf(neighbour), favorite))
        assertNull("trop loin", StationSearch.match(listOf(far), favorite))
    }
}
