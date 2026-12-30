package fr.tramreims.model

import java.time.Instant

/** Origine de l'heure affichée. Les deux premières ne doivent jamais être confondues à l'écran. */
enum class PassageStatus {
    /** Heure issue du flux temps réel, encore fraîche. */
    REALTIME,

    /** Heure de la grille théorique. */
    SCHEDULED,

    /** Course ou passage annoncé comme supprimé. */
    CANCELLED,
}

data class Passage(
    val tripId: String,
    val destination: String,
    /** Heure de la grille théorique, absente pour une course ajoutée en temps réel. */
    val scheduled: Instant?,
    /** Meilleure heure connue : temps réel si disponible, théorique sinon. */
    val expected: Instant,
    val status: PassageStatus,
) {
    /** Retard en minutes entières (négatif en cas d'avance), pour le temps réel uniquement. */
    val delayMinutes: Int
        get() = if (status == PassageStatus.REALTIME && scheduled != null) {
            Math.round((expected.epochSecond - scheduled.epochSecond) / 60f)
        } else {
            0
        }
}

/** Passages d'une destination, du plus proche au plus lointain. */
data class DestinationPassages(
    val destination: String,
    val passages: List<Passage>,
) {
    /** Passages réellement attendus : c'est ce que montrent le widget et la notification. */
    val upcoming: List<Passage> get() = passages.filter { it.status != PassageStatus.CANCELLED }
}

/** Prochains passages à un arrêt, calculés à un instant donné. */
data class DepartureBoard(
    val stop: TramStop,
    val computedAt: Instant,
    val destinations: List<DestinationPassages>,
    /** Vrai si le flux temps réel est disponible et frais au moment du calcul. */
    val realtimeAvailable: Boolean,
) {
    val nextPassage: Passage?
        get() = destinations.mapNotNull { it.upcoming.firstOrNull() }.minByOrNull { it.expected }
}
