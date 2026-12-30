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

    /** Affiche ou masque une ligne entière de [station]. */
    fun withLine(station: Station, line: Line, shown: Boolean): Favorite {
        val all = station.lines.map { it.id }.toSet()
        val chosen = (lineIds ?: all).let { if (shown) it + line.id else it - line.id }
        val changed = copy(lineIds = chosen.takeUnless { it.containsAll(all) })
        val directions = station.directions.filter { it.line == line }
        // Une ligne dont toutes les destinations étaient masquées réapparaît en entier.
        return if (!shown || directions.any(changed::shows)) {
            changed
        } else {
            changed.copy(hidden = hidden.filterTo(HashSet()) { it.lineId != line.id })
        }
    }

    /** Affiche ou masque une destination. */
    fun withDirection(direction: Direction, shown: Boolean): Favorite {
        val destination = HiddenDestination(direction.line.id, direction.destination)
        return copy(hidden = if (shown) hidden - destination else hidden + destination)
    }

    companion object {
        fun of(station: Station) = Favorite(station.id, station.name, station.latitude, station.longitude)

        /** Favoris de départ. Ils se modifient et se suppriment comme les autres. */
        val DEFAULTS = listOf(
            Favorite(
                stationId = "208401",
                stationName = "Danton-Rauseo",
                latitude = 49.2709263,
                longitude = 4.0214951,
                lineIds = setOf("TRAM"),
            ),
            Favorite(
                stationId = "151784",
                stationName = "Gare de Champagne-Ardenne TGV",
                latitude = 49.2163152,
                longitude = 3.9963321,
                customName = "Gare Champagne TGV",
                lineIds = setOf("TRAM"),
            ),
        )
    }
}

data class HiddenDestination(val lineId: String, val destination: String) : Serializable
