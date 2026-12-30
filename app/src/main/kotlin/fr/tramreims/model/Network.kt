package fr.tramreims.model

enum class Mode { TRAM, BUS }

/** Ligne du réseau, telle que décrite par les données officielles. */
data class Line(
    val id: String,
    /** Numéro ou nom affiché sur les véhicules : « TRAM », « U5 », « 20 ». */
    val name: String,
    val mode: Mode,
    /** Couleur officielle. */
    val color: Int,
    /** Couleur du texte posé sur [color], toujours lisible. */
    val textColor: Int,
) {
    companion object {
        /** Tram d'abord, puis ordre naturel des noms : U2 avant U20. */
        val DISPLAY_ORDER: Comparator<Line> = compareBy(
            { it.mode },
            { line -> line.name.takeWhile { !it.isDigit() } },
            { line -> line.name.filter { it.isDigit() }.toIntOrNull() ?: 0 },
            { it.name },
        )
    }
}

/** Une ligne vers une destination : l'unité que l'on affiche, et que l'on choisit pour un favori. */
data class Direction(val line: Line, val destination: String)

/** Arrêt au sens du voyageur : tous les quais regroupés sous un même nom. */
class Station(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val quayIds: List<String>,
    /** Départs possibles, dans l'ordre d'affichage. */
    val directions: List<Direction>,
) {
    val lines: List<Line> get() = directions.map { it.line }.distinct()
}
