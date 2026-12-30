package fr.tramreims.engine

import fr.tramreims.gtfs.Names
import fr.tramreims.location.distanceMeters
import fr.tramreims.model.Favorite
import fr.tramreims.model.Station

/** Recherche d'arrêts par nom, sans tenir compte des accents, des capitales ni de la ponctuation. */
object StationSearch {
    /** Arrêts dont le nom contient tous les mots saisis ; ceux qui commencent par la saisie viennent d'abord. */
    fun find(stations: List<Station>, query: String): List<Station> {
        val sought = Names.normalize(query)
        if (sought.isEmpty()) return stations
        val words = sought.split(' ')
        return stations.mapNotNull { station ->
            val name = " ${Names.normalize(station.name)}"
            when {
                words.any { it !in name } -> null
                name.startsWith(" $sought") -> 0 to station
                words.all { " $it" in name } -> 1 to station
                else -> 2 to station
            }
        }.sortedBy { it.first }.map { it.second }
    }

    /**
     * Retrouve l'arrêt d'un favori dans une nouvelle version des données : par son identifiant,
     * sinon par sa position si l'exploitant a renuméroté ses arrêts.
     */
    fun match(stations: List<Station>, favorite: Favorite): Station? {
        stations.find { it.id == favorite.stationId }?.let { return it }
        val name = Names.normalize(favorite.stationName)
        return stations
            .map { it to distanceMeters(favorite.latitude, favorite.longitude, it.latitude, it.longitude) }
            .filter { (_, distance) -> distance <= SAME_STOP_METERS }
            .minWithOrNull(compareBy({ (station, _) -> Names.normalize(station.name) != name }, { (_, distance) -> distance }))
            ?.first
    }

    private const val SAME_STOP_METERS = 250.0
}
