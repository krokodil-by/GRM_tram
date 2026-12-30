package fr.tramreims.location

import kotlin.math.cos
import kotlin.math.sqrt

private const val METERS_PER_DEGREE = 111_195.0

/**
 * Distance en mètres entre deux points proches (approximation plane, erreur négligeable à
 * l'échelle d'une agglomération).
 */
fun distanceMeters(latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double): Double {
    val dy = (latitude2 - latitude1) * METERS_PER_DEGREE
    val dx = (longitude2 - longitude1) * METERS_PER_DEGREE *
        cos(Math.toRadians((latitude1 + latitude2) / 2))
    return sqrt(dx * dx + dy * dy)
}
