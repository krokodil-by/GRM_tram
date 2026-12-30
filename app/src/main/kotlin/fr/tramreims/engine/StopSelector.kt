package fr.tramreims.engine

import fr.tramreims.location.distanceMeters
import fr.tramreims.model.TramStop

/** Position approximative, traitée uniquement sur le téléphone. */
data class GeoPoint(val latitude: Double, val longitude: Double)

/**
 * Choisit l'arrêt le plus proche, avec hystérésis.
 *
 * On ne quitte l'arrêt courant que si l'autre est nettement plus proche : ni l'imprécision de la
 * localisation, ni un trajet à mi-chemin des deux arrêts ne provoquent d'aller-retour.
 */
object StopSelector {
    /** Avantage minimal, en mètres, exigé pour changer d'arrêt. */
    const val HYSTERESIS_METERS = 1_000.0

    fun select(current: TramStop?, position: GeoPoint): TramStop {
        val nearest = TramStop.entries.minBy { it.distanceTo(position) }
        if (current == null || nearest == current) return nearest
        val advantage = current.distanceTo(position) - nearest.distanceTo(position)
        return if (advantage >= HYSTERESIS_METERS) nearest else current
    }

    fun TramStop.distanceTo(position: GeoPoint): Double =
        distanceMeters(latitude, longitude, position.latitude, position.longitude)
}
