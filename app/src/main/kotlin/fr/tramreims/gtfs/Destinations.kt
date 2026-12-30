package fr.tramreims.gtfs

import java.text.Normalizer
import java.util.Locale

/**
 * Mise en forme des noms de destination.
 *
 * Les données officielles mélangent majuscules, abréviations et accents manquants. Les terminus
 * connus reçoivent une écriture soignée ; tout autre nom est conservé, simplement remis en casse
 * normale, afin que les services partiels ou les déviations restent affichés tels quels.
 */
object Destinations {
    private val known = mapOf(
        "NEUFCHATEL" to "Neufchâtel",
        "GARE CHAMPAGNE TGV" to "Gare Champagne TGV",
        "HOPITAL DEBRE" to "Hôpital Debré",
        "LEON BLUM" to "Léon Blum",
    )

    /** Libellés courts (une dizaine de caractères) exigés par le format de notification Android. */
    private val short = mapOf(
        "Gare Champagne TGV" to "Gare TGV",
        "Hôpital Debré" to "Hôp. Debré",
    )

    private val lowercaseWords = setOf("de", "du", "des", "la", "le", "les", "et", "en", "sur", "aux", "au")
    private val acronyms = setOf("TGV", "SNCF", "CHU", "URCA")

    fun clean(raw: String): String {
        val key = normalize(raw)
        known[key]?.let { return it }
        val text = raw.trim()
        if (text.any { it.isLowerCase() }) return text
        return text.lowercase(Locale.FRENCH).split(' ').filter { it.isNotEmpty() }.withIndex()
            .joinToString(" ") { (index, word) ->
                when {
                    word.uppercase(Locale.FRENCH) in acronyms -> word.uppercase(Locale.FRENCH)
                    index > 0 && word in lowercaseWords -> word
                    else -> capitalize(word)
                }
            }
    }

    fun shorten(destination: String): String = short[destination] ?: destination

    /** Forme de comparaison : majuscules, sans accents ni ponctuation. */
    fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^A-Za-z0-9]+"), " ")
            .trim()
            .uppercase(Locale.ROOT)

    private fun capitalize(word: String): String = buildString {
        var start = true
        for (c in word) {
            append(if (start) c.titlecase(Locale.FRENCH) else c)
            start = c == '-' || c == '\''
        }
    }
}
