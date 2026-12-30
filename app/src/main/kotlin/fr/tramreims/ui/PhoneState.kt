package fr.tramreims.ui

import fr.tramreims.engine.GeoPoint

/** Ce que l'application affiche en plus des horaires. */
data class PhoneState(
    val access: Access = Access(),
    /** Suivi en direct activé. */
    val live: Boolean = false,
    /** Faux si le widget est déjà posé, ou si l'invitation à l'ajouter a été refusée. */
    val suggestWidget: Boolean = false,
    val around: Around = Around.Unknown,
)

/** Recherche des arrêts alentour. La position ne quitte pas la mémoire de l'application. */
sealed interface Around {
    data object Unknown : Around
    data object Searching : Around
    data object NotFound : Around
    data class Found(val position: GeoPoint) : Around
}
