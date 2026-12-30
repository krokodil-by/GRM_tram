package fr.tramreims.model

/**
 * Arrêts suivis par l'application.
 *
 * [quayIds] contient les identifiants GTFS des quais de tram. S'ils disparaissent d'une future
 * version des données, le lecteur GTFS retrouve les quais à partir des coordonnées.
 */
enum class TramStop(
    val displayName: String,
    val shortName: String,
    val latitude: Double,
    val longitude: Double,
    val quayIds: Set<String>,
) {
    DANTON_RAUSEO(
        displayName = "Danton-Rauseo",
        shortName = "Danton",
        latitude = 49.2709263,
        longitude = 4.0214951,
        quayIds = setOf("286", "287"),
    ),
    GARE_CHAMPAGNE_TGV(
        displayName = "Gare Champagne TGV",
        shortName = "Gare TGV",
        latitude = 49.2163152,
        longitude = 3.9963321,
        quayIds = setOf("776"),
    ),
}
