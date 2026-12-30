package fr.tramreims.model

/** Préférences d'affichage du widget. */
data class Display(
    /** Nombre maximal de lignes de passages, ou null pour en montrer autant que la place le permet. */
    val rows: Int? = null,
    /** Affiche aussi le passage suivant : « puis 11 min ». */
    val second: Boolean = true,
    val theme: Theme = Theme.SYSTEM,
) {
    companion object {
        const val MAX_ROWS = 5
    }
}

enum class Theme { SYSTEM, LIGHT, DARK }
