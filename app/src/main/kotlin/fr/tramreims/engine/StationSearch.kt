package fr.tramreims.engine

import fr.tramreims.gtfs.Names
import fr.tramreims.location.distanceMeters
import fr.tramreims.model.Favorite
import fr.tramreims.model.Station

/** Arrêt et sa distance à vol d'oiseau, si elle est connue. */
data class NearbyStation(val station: Station, val meters: Double?)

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

    /** Les [count] arrêts les plus proches, tant qu'ils restent à portée. */
    fun nearest(stations: List<Station>, position: GeoPoint, count: Int = 6): List<NearbyStation> = stations
        .map { it to distanceMeters(position.latitude, position.longitude, it.latitude, it.longitude) }
        .filter { (_, meters) -> meters <= REACH_METERS }
        .sortedBy { (_, meters) -> meters }
        .take(count)
        .map { (station, meters) -> NearbyStation(station, meters) }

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

    /** Au-delà, le voyageur n'est pas sur le territoire desservi. */
    private const val REACH_METERS = 10_000.0
}
