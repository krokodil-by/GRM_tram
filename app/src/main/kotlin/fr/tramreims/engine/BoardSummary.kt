package fr.tramreims.engine

import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.Passage
import java.time.Duration
import java.time.Instant

/** Une ligne du widget ou de la notification : une destination et ses deux prochains passages. */
data class SummaryRow(val direction: Direction, val first: Passage, val second: Passage?)

/**
 * Destinations réellement desservies en ce moment.
 *
 * Une destination dont le prochain départ n'a lieu que dans plusieurs heures (service partiel du
 * matin ou du soir) n'encombre pas l'affichage. En fin de service, les premiers départs du lendemain
 * sont annoncés.
 */
fun DepartureBoard.summary(second: Boolean = true): List<SummaryRow> {
    val rows = directions.mapNotNull { direction ->
        val upcoming = direction.upcoming
        upcoming.firstOrNull()?.let { SummaryRow(direction.direction, it, upcoming.getOrNull(1).takeIf { second }) }
    }
    val earliest = rows.minOfOrNull { it.first.expected } ?: return emptyList()
    val horizon = maxOf(computedAt, earliest) + SERVICE_WINDOW
    return rows.filter { it.first.expected <= horizon }
}

/** Les [count] destinations desservies le plus tôt, sans changer leur ordre d'affichage. */
fun List<SummaryRow>.soonest(count: Int): List<SummaryRow> {
    if (size <= count) return this
    val kept = sortedBy { it.first.expected }.take(count).toSet()
    return filter { it in kept }
}

/**
 * Prochain instant où l'une des attentes affichées change (« 4 min » → « 3 min »).
 *
 * Permet de ne redessiner le widget que lorsque c'est utile.
 */
fun List<SummaryRow>.nextChangeAfter(now: Instant): Instant? =
    flatMap { listOfNotNull(it.first, it.second) }.minOfOrNull { it.nextChangeAfter(now) }

private fun Passage.nextChangeAfter(now: Instant): Instant {
    val remaining = Duration.between(now, expected)
    val change = when {
        remaining > ONE_HOUR -> expected - ONE_HOUR
        remaining >= ONE_MINUTE -> expected - ONE_MINUTE.multipliedBy(remaining.toMinutes())
        !remaining.isNegative -> expected
        // Un véhicule suivi en temps réel reste affiché quelques secondes après son heure de départ.
        else -> expected + DepartureBoardBuilder.DEPARTURE_GRACE
    }
    // L'affichage change juste après l'instant charnière, jamais à l'instant même.
    return maxOf(change, now).plusMillis(1)
}

private val SERVICE_WINDOW: Duration = Duration.ofHours(2)
private val ONE_HOUR: Duration = Duration.ofHours(1)
private val ONE_MINUTE: Duration = Duration.ofMinutes(1)
