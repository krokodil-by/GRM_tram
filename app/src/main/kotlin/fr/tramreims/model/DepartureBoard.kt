package fr.tramreims.model

import java.time.Instant

/** Origine de l'heure affichée. Les deux premières ne doivent jamais être confondues à l'écran. */
enum class PassageStatus {
    /** Heure mesurée, annoncée pour cet arrêt par un flux temps réel encore frais. */
    REALTIME,

    /**
     * Heure que le temps réel ne confirme pas à cet arrêt : celle de la grille, décalée si la course
     * est déjà signalée en retard ou en avance.
     */
    SCHEDULED,

    /** Course ou passage annoncé comme supprimé. */
    CANCELLED,
}

data class Passage(
    val tripId: String,
    val direction: Direction,
    /** Heure de la grille théorique, absente pour une course ajoutée en temps réel. */
    val scheduled: Instant?,
    /** Meilleure heure connue ; [status] dit d'où elle vient. */
    val expected: Instant,
    val status: PassageStatus,
) {
    /**
     * Retard en minutes entières (négatif en cas d'avance), pour le temps réel uniquement.
     *
     * La grille officielle ignore les secondes : un tram prévu à 12:17:41 y figure à 12:17. L'écart
     * est donc compté de minute à minute, comme les heures affichées, sans quoi un tram parfaitement
     * à l'heure serait annoncé en retard.
     */
    val delayMinutes: Int
        get() = if (status == PassageStatus.REALTIME && scheduled != null) {
            Math.floorDiv(expected.epochSecond - scheduled.epochSecond, 60L).toInt()
        } else {
            0
        }
}

/** Passages d'une ligne vers une destination, du plus proche au plus lointain. */
data class DirectionPassages(
    val direction: Direction,
    val passages: List<Passage>,
) {
    /** Passages réellement attendus : c'est ce que montrent le widget et la notification. */
    val upcoming: List<Passage> get() = passages.filter { it.status != PassageStatus.CANCELLED }
}

/** Prochains passages d'un favori, calculés à un instant donné. */
data class DepartureBoard(
    val computedAt: Instant,
    /** Dans un ordre fixe : une destination ne change pas de place à chaque passage. */
    val directions: List<DirectionPassages>,
    /** Vrai si le flux temps réel est disponible et frais au moment du calcul. */
    val realtimeAvailable: Boolean,
    /** Vrai si l'utilisateur a écarté certaines directions de l'arrêt. */
    val restricted: Boolean = false,
) {
    val nextPassage: Passage?
        get() = directions.mapNotNull { it.upcoming.firstOrNull() }.minByOrNull { it.expected }
}
