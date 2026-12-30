package fr.tramreims.gtfs

import kotlin.math.pow

/** Couleurs officielles des lignes (« E0001B »), en garantissant un texte lisible. */
object LineColors {
    /** Gris neutre, pour une ligne sans couleur officielle. */
    const val DEFAULT = 0xFF5F6368.toInt()

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val MIN_CONTRAST = 3.0

    fun parse(hex: String): Int? =
        hex.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or BLACK }

    /**
     * Couleur de texte officielle si elle ressort assez sur [background], sinon noir ou blanc : les
     * données prévoient par exemple du blanc sur jaune vif, illisible.
     */
    fun readable(official: Int?, background: Int): Int =
        official?.takeIf { contrast(it, background) >= MIN_CONTRAST }
            ?: listOf(WHITE, BLACK).maxBy { contrast(it, background) }

    /** Rapport de contraste de la norme WCAG : de 1 (identique) à 21 (noir sur blanc). */
    fun contrast(first: Int, second: Int): Double {
        val (dark, light) = listOf(luminance(first), luminance(second)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = (color shr shift and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
