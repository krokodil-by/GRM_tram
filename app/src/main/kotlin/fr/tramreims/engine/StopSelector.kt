package fr.tramreims.engine

import fr.tramreims.location.distanceMeters
import fr.tramreims.model.Favorite

/** Position traitée uniquement sur le téléphone. */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    /** Marge d'erreur annoncée par le téléphone, en mètres. */
    val accuracy: Double = 0.0,
)

/**
 * Choisit le favori le plus proche, avec hystérésis.
 *
 * On ne quitte le favori courant que si un autre est nettement plus proche : ni l'imprécision de la
 * localisation, ni un trajet à mi-chemin ne provoquent d'aller-retour. La marge s'adapte à l'écart
 * entre les deux arrêts, de sorte que la règle vaut pour des favoris distants de dix kilomètres
 * comme pour des arrêts voisins.
 */
object StopSelector {
    /** Avantage exigé pour changer d'arrêt, en mètres et en part de la distance entre les deux arrêts. */
    private const val MAX_HYSTERESIS_METERS = 1_000.0
    private const val HYSTERESIS_SHARE = 0.4

    fun select(current: Favorite?, favorites: List<Favorite>, position: GeoPoint): Favorite? {
        val nearest = favorites.minByOrNull { it.distanceTo(position) } ?: return null
        if (current == null || nearest.stationId == current.stationId) return nearest
        val gap = distanceMeters(current.latitude, current.longitude, nearest.latitude, nearest.longitude)
        // Une position plus vague que l'écart entre les deux arrêts ne permet pas de les départager.
        if (position.accuracy >= gap) return current
        val advantage = current.distanceTo(position) - nearest.distanceTo(position)
        return if (advantage >= minOf(MAX_HYSTERESIS_METERS, gap * HYSTERESIS_SHARE)) nearest else current
    }

    /** Vrai si deux favoris sont trop proches pour qu'une position approximative les distingue. */
    fun needsPrecision(favorites: List<Favorite>): Boolean = favorites.indices.any { i ->
        (i + 1 until favorites.size).any { j ->
            val (a, b) = favorites[i] to favorites[j]
            distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude) < APPROXIMATE_METERS
        }
    }

    /** Ordre de grandeur d'une position approximative d'Android en ville. */
    private const val APPROXIMATE_METERS = 3_000.0

    private fun Favorite.distanceTo(position: GeoPoint): Double =
        distanceMeters(latitude, longitude, position.latitude, position.longitude)
}
