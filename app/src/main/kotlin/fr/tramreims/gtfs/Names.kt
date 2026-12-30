package fr.tramreims.gtfs

import java.text.Normalizer
import java.util.Locale

/**
 * Mise en forme des noms d'arrêts et de destinations.
 *
 * Les données officielles sont le plus souvent en capitales, sans accents et parfois abrégées. Les
 * règles portent sur les mots, jamais sur un arrêt particulier : un nom inconnu reste affiché tel
 * quel, simplement remis en casse normale.
 */
object Names {
    private val word = Regex("[\\p{L}\\p{N}]+")
    private val spaces = Regex("\\s+")
    private val accents = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    private val articles = setOf("AU", "AUX", "D", "DE", "DES", "DU", "EN", "ET", "L", "LA", "LE", "LES", "SUR")
    private val acronyms = setOf("CHU", "ESI", "INSPE", "IUT", "PTT", "SNCF", "TGV", "URCA", "ZA", "ZAC", "ZI")

    /** Mots dont les capitales officielles ont perdu les accents. */
    private val spelling = listOf(
        "Allégret", "André", "Bastié", "Bétheniville", "Bétheny", "Blériot", "Brière", "Cathédrale", "Chaîne",
        "Champéa", "Château", "Cimetière", "Cité", "Cités", "Clément", "Collège", "Comédie", "Comète", "Crayères", "Debré",
        "Dépôt", "Dostoïevski", "École", "Église", "Églantines", "Éluard", "Entrée", "Épernay", "Épinettes",
        "Époye", "Étape", "Étienne", "Faculté", "Fléchambault", "Forêt", "François", "Général", "Grémillon",
        "Hébert", "Hôpital", "Hôtel", "Léon", "Léonard", "Libération", "Liberté", "Lycée", "Macé", "Manège",
        "Maréchal", "Médiathèque", "Méliès", "Mendès", "Millésime", "Musée", "Néel", "Neufchâtel", "Opéra",
        "Péri", "Phéniciens", "Préfecture", "Raphaël", "Rémois", "Rémouleurs", "René", "République",
        "Résistance", "Sablières", "Sébastopol", "Théâtre", "Thérèse", "Timothée", "Université", "Vallée",
    ).associateBy(::normalize)

    /** Abréviations officielles rétablies en toutes lettres, et l'inverse quand la place manque. */
    private val expansions = mapOf("CHAMP." to "CHAMPAGNE")
    private val contractions = mapOf(
        "Champagne" to "Champ.", "Hôpital" to "Hôp.", "Saint" to "St", "Sainte" to "Ste",
    )

    fun tidy(raw: String): String {
        val official = raw.trim().replace(spaces, " ")
        // Un nom qui contient déjà des minuscules a été saisi avec soin.
        if (official.any { it.isLowerCase() }) return official
        val text = expansions.entries.fold(official) { name, (short, full) -> name.replace(short, full) }
        return word.replace(text) { match ->
            val capitals = match.value
            when {
                capitals in acronyms -> capitals
                isArticle(text, match.range) -> capitals.lowercase(Locale.FRENCH)
                else -> spelling[capitals] ?: capitalize(capitals)
            }
        }
    }

    /** Version abrégée, pour les emplacements étroits. */
    fun shorten(name: String): String = word.replace(name) { contractions[it.value] ?: it.value }

    /** Forme de comparaison : capitales, sans accents ni ponctuation. */
    fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(accents, "")
            .replace(separators, " ")
            .trim()
            .uppercase(Locale.ROOT)

    /** Un article en tête de nom garde sa majuscule (« La Couturelle »), une initiale aussi (« G. L. »). */
    private fun isArticle(text: String, range: IntRange): Boolean {
        val elided = text.getOrNull(range.last + 1).let { it == '\'' || it == '’' }
        return range.first > 0 && text.substring(range) in articles && (elided || range.first < range.last)
    }

    private fun capitalize(word: String): String =
        word.take(1) + word.drop(1).lowercase(Locale.FRENCH)
}
