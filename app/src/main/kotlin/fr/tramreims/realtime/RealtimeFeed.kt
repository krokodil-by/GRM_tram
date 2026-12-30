package fr.tramreims.realtime

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Contenu du flux GTFS-Realtime, pour toutes les lignes du réseau. */
class RealtimeFeed(
    /** Date de production du flux, indiquée par l'exploitant. */
    val timestamp: Instant,
    val trips: List<TripUpdate>,
) {
    /**
     * Au-delà de ce délai, les heures du flux ne sont plus présentées comme du temps réel :
     * l'affichage revient à la grille théorique.
     *
     * L'exploitant publie en général toutes les 75 secondes, mais laisse parfois passer quatre
     * minutes ; une limite plus basse ferait disparaître le temps réel sans raison.
     */
    fun isFresh(now: Instant): Boolean = Duration.between(timestamp, now) <= MAX_AGE

    /** Une suppression annoncée reste prise en compte plus longtemps qu'une simple estimation. */
    fun cancellationsApply(now: Instant): Boolean = Duration.between(timestamp, now) <= CANCELLATION_MAX_AGE

    companion object {
        val MAX_AGE: Duration = Duration.ofMinutes(5)
        val CANCELLATION_MAX_AGE: Duration = Duration.ofHours(1)
    }
}

class TripUpdate(
    val tripId: String,
    val routeId: String,
    /** Journée d'exploitation de la course, si le flux la précise. */
    val startDate: LocalDate?,
    val relationship: TripRelationship,
    /** Mises à jour par arrêt, dans l'ordre de desserte. */
    val stopTimes: List<StopTimeUpdate>,
    /** Retard global de la course en secondes, si le flux le précise. */
    val delaySeconds: Int?,
)

enum class TripRelationship {
    /** Course de la grille théorique, à l'heure ou non. */
    SCHEDULED,

    /** Course sans équivalent dans la grille théorique. */
    ADDED,

    /** Course supprimée. */
    CANCELLED,
}

class StopTimeUpdate(
    val sequence: Int?,
    val stopId: String,
    val arrival: StopTimeEvent?,
    val departure: StopTimeEvent?,
    val relationship: StopRelationship,
) {
    /** Heure utile au voyageur : le départ, ou l'arrivée quand le départ n'est pas fourni. */
    val event: StopTimeEvent? get() = departure ?: arrival
}

enum class StopRelationship { SCHEDULED, SKIPPED, NO_DATA }

/** Prévision absolue ([time]) ou relative à la grille théorique ([delaySeconds]). */
class StopTimeEvent(val time: Instant?, val delaySeconds: Int?) {
    /**
     * Heure prévue pour un passage théorique à [scheduled], ou null si ce n'est pas une mesure :
     * l'exploitant recopie la grille, sans écart, pour les véhicules qu'il ne suit pas.
     */
    fun forecast(scheduled: Instant): Instant? =
        if (delaySeconds == null) {
            time?.takeIf { it != scheduled }
        } else {
            time ?: scheduled.plusSeconds(delaySeconds.toLong())
        }
}
