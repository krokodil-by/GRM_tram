package fr.tramreims.gtfs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineColorsTest {
    private val white = LineColors.parse("FFFFFF")!!
    private val black = LineColors.parse("000000")!!

    @Test
    fun `lit les couleurs officielles`() {
        assertEquals(0xFFE0001B.toInt(), LineColors.parse("E0001B"))
        assertNull(LineColors.parse(""))
        assertNull(LineColors.parse("rouge!"))
    }

    @Test
    fun `garde la couleur de texte officielle si elle se lit`() {
        assertEquals(white, LineColors.readable(white, LineColors.parse("E0001B")!!))
        assertEquals(black, LineColors.readable(black, LineColors.parse("FFDD00")!!))
    }

    @Test
    fun `corrige un texte illisible, comme le blanc sur jaune de la ligne U2`() {
        assertEquals(black, LineColors.readable(white, LineColors.parse("FFED00")!!))
        assertEquals(white, LineColors.readable(null, LineColors.parse("004077")!!))
    }

    @Test
    fun `toutes les lignes du réseau ont un nom lisible`() {
        val official = "E0001B 004077 009FE3 FFDD00 009640 F39200 954B97 95C11F EA5297 E94F0E 009E45 312783 FFED00 " +
            "E5408F 80BC45 8F4895 F6A32C D3A763 AA5F33 948BC2 EA5168 F3966C 7CCCE3 F4ADCE F9EC92 575756 008000"
        for (hex in official.split(' ')) {
            val background = LineColors.parse(hex)!!
            val contrast = LineColors.contrast(LineColors.readable(white, background), background)
            assertTrue("$hex : $contrast", contrast >= 3.0)
        }
    }
}
