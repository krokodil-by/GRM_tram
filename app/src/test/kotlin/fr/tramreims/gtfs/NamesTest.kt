package fr.tramreims.gtfs

import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
    @Test
    fun `remet les capitales officielles en casse normale`() {
        for ((official, expected) in listOf(
            "NEUFCHATEL" to "Neufchâtel",
            "HOPITAL DEBRE" to "Hôpital Debré",
            "GARE CHAMP. TGV" to "Gare Champagne TGV",
            "LEON BLUM" to "Léon Blum",
            "DANTON-RAUSEO" to "Danton-Rauseo",
            "CHAINE D'OR" to "Chaîne d'Or",
            "PLACE DE LA REPUBLIQUE" to "Place de la République",
            "VAL-DE-VESLE" to "Val-de-Vesle",
            "LA COUTURELLE" to "La Couturelle",
            "C.C. CORMONTREUIL" to "C.C. Cormontreuil",
            "P+R THILLOIS" to "P+R Thillois",
            "ZI POMPELLE" to "ZI Pompelle",
            "ALEXANDRE 1ER" to "Alexandre 1er",
            "  GARE   CENTRE " to "Gare Centre",
        )) assertEquals(expected, Names.tidy(official))
    }

    @Test
    fun `respecte un nom déjà soigné et un nom inconnu`() {
        assertEquals("Franchet d'Espèrey", Names.tidy("Franchet d'Espèrey"))
        assertEquals("Gare de Champagne-Ardenne TGV", Names.tidy("Gare de Champagne-Ardenne TGV"))
        assertEquals("Zanzibar", Names.tidy("ZANZIBAR"))
        assertEquals("", Names.tidy(""))
    }

    @Test
    fun `abrège les mots longs`() {
        assertEquals("Gare Champ. TGV", Names.shorten("Gare Champagne TGV"))
        assertEquals("Hôp. Debré", Names.shorten("Hôpital Debré"))
        assertEquals("Neufchâtel", Names.shorten("Neufchâtel"))
    }

    @Test
    fun `forme de comparaison sans accents ni ponctuation`() {
        assertEquals("HOPITAL DEBRE", Names.normalize("Hôpital Debré"))
        assertEquals("FRANCHET D ESPEREY", Names.normalize("Franchet d’Espèrey"))
        assertEquals("P R THILLOIS", Names.normalize(" P+R  Thillois. "))
    }
}
