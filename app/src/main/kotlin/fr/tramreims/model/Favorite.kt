package fr.tramreims.model

import java.io.Serializable

/** Arrêt enregistré par l'utilisateur, avec ce qu'il souhaite y voir. */
data class Favorite(
    /** Identifiant officiel de l'arrêt ; un arrêt ne figure qu'une fois dans les favoris. */
    val stationId: String,
    val stationName: String,
    val latitude: Double,
    val longitude: Double,
    /** Nom choisi par l'utilisateur, ou null pour garder le nom officiel. */
    val customName: String? = null,
    /** Lignes affichées, ou null pour toutes, y compris celles que le réseau ajoutera. */
    val lineIds: Set<String>? = null,
    /**
     * Destinations masquées. Retenir ce qui est masqué, et non ce qui est affiché, garantit qu'une
     * destination inhabituelle (service partiel, déviation) apparaît d'elle-même.
     */
    val hidden: Set<HiddenDestination> = emptySet(),
) : Serializable {
    val name: String get() = customName ?: stationName

    fun shows(direction: Direction): Boolean =
        (lineIds == null || direction.line.id in lineIds) &&
            HiddenDestination(direction.line.id, direction.destination) !in hidden

    /** Directions de [station] retenues par l'utilisateur ; aucune s'il les affiche toutes. */
    fun chosen(station: Station): Set<Direction> {
        val shown = station.directions.filter(::shows).toSet()
        // Si plus rien de ce qui était choisi ne dessert l'arrêt, le choix est vide : tout est affiché.
        return if (shown.size == station.directions.size) emptySet() else shown
    }

    /** N'affiche que [directions] ; si aucune n'est donnée, toutes, y compris les futures lignes. */
    fun choosing(station: Station, directions: Set<Direction>): Favorite {
        if (directions.isEmpty() || directions.containsAll(station.directions)) {
            return copy(lineIds = null, hidden = emptySet())
        }
        val lines = directions.map { it.line.id }.toSet()
        val others = station.directions.filter { it.line.id in lines && it !in directions }
        return copy(lineIds = lines, hidden = others.map { HiddenDestination(it.line.id, it.destination) }.toSet())
    }

    companion object {
        fun of(station: Station) = Favorite(station.id, station.name, station.latitude, station.longitude)
    }
}

data class HiddenDestination(val lineId: String, val destination: String) : Serializable
