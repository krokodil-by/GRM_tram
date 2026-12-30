package fr.tramreims.engine

import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Line
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.Station
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableCall
import fr.tramreims.realtime.RealtimeFeed
import fr.tramreims.realtime.StopRelationship
import fr.tramreims.realtime.StopTimeUpdate
import fr.tramreims.realtime.TripRelationship
import fr.tramreims.realtime.TripUpdate
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Calcule les prochains passages en croisant la grille théorique et le flux temps réel.
 *
 * Fonction pure : aucun accès au réseau, au disque ni à l'horloge, ce qui la rend entièrement
 * testable.
 */
class DepartureBoardBuilder(val timetable: Timetable) {

    /** @param shows retient les directions à afficher. */
    fun build(
        station: Station,
        now: Instant,
        feed: RealtimeFeed?,
        shows: (Direction) -> Boolean = { true },
    ): DepartureBoard {
        val live = feed?.takeIf { it.isFresh(now) }
        val updates = feed?.takeIf { it.cancellationsApply(now) }
            ?.trips.orEmpty()
            .filter { live != null || it.relationship == TripRelationship.CANCELLED }

        val matched = HashSet<TripUpdate>()
        val updatesByTrip = updates.groupBy { it.tripId }
        val passages = ArrayList<Passage>()

        val today = now.atZone(timetable.zone).toLocalDate()
        // La veille couvre les courses d'après minuit, le lendemain les premiers départs du matin.
        for (date in listOf(today.minusDays(1), today, today.plusDays(1))) {
            val dayStart = timetable.serviceDayStart(date)
            for (call in timetable.callsAt(station)) {
                val scheduled = dayStart.plusSeconds(call.departureSeconds.toLong())
                if (scheduled < now - LOOK_BEHIND || scheduled > now + LOOK_AHEAD) continue
                if (!shows(call.trip.direction) || !timetable.services[call.trip.service].runsOn(date)) continue
                val update = updatesByTrip[call.trip.id]?.firstOrNull { it.concerns(date, scheduled, feed) }
                if (update != null) matched += update
                passages += merge(call, scheduled, update, now)
            }
        }

        if (live != null) {
            for (update in live.trips) {
                if (update.relationship == TripRelationship.ADDED && update !in matched) {
                    addedPassage(station, update)?.takeIf { shows(it.direction) }?.let { passages += it }
                }
            }
        }

        return DepartureBoard(
            computedAt = now,
            directions = group(station, passages.filter { it.isUpcoming(now) }),
            realtimeAvailable = live != null,
            restricted = !station.directions.all(shows),
        )
    }

    private fun merge(call: TimetableCall, scheduled: Instant, update: TripUpdate?, now: Instant): Passage {
        val theoretical = Passage(
            tripId = call.trip.id,
            direction = call.trip.direction,
            scheduled = scheduled,
            expected = scheduled,
            status = PassageStatus.SCHEDULED,
        )
        if (update == null) return theoretical
        val cancelled = theoretical.copy(status = PassageStatus.CANCELLED)
        if (update.relationship == TripRelationship.CANCELLED) return cancelled

        val here = update.stopTimes.firstOrNull { it.matches(call) }
        if (here != null) {
            return when (here.relationship) {
                StopRelationship.SKIPPED -> cancelled
                StopRelationship.NO_DATA -> theoretical
                StopRelationship.SCHEDULED -> {
                    val announced = here.event?.forecast(scheduled) ?: return theoretical
                    theoretical.copy(expected = announced, status = PassageStatus.REALTIME)
                }
            }
        }

        // Arrêt absent du flux : non desservi (déviation) ou simplement omis, rien ne permet de le savoir.
        // Son heure reste donc théorique, mais décalée du retard de la course, comme le prévoit la norme
        // GTFS-RT ; le véhicule est passé quand cette heure l'est.
        val delay = update.delayAround(call.sequence)
        // Trop loin dans le temps, un retard constaté ailleurs ne prédit plus rien.
        if (delay == null || scheduled > now + PROPAGATION_LIMIT) return theoretical
        return theoretical.copy(expected = scheduled.plusSeconds(delay.toLong()))
    }

    /** Retard au dernier arrêt décrit avant [sequence] ou, faute de mieux, au premier décrit après. */
    private fun TripUpdate.delayAround(sequence: Int): Int? {
        val described = stopTimes.filter { it.sequence != null && it.relationship != StopRelationship.SKIPPED }
        if (described.isEmpty()) return delaySeconds
        val (before, after) = described.partition { it.sequence!! < sequence }
        val nearest = before.maxByOrNull { it.sequence!! } ?: after.minBy { it.sequence!! }
        return nearest.event?.delaySeconds
    }

    private fun StopTimeUpdate.matches(call: TimetableCall): Boolean =
        if (sequence != null) sequence == call.sequence else stopId == call.quayId

    /** Course absente de la grille : la destination est celle du dernier arrêt annoncé. */
    private fun addedPassage(station: Station, update: TripUpdate): Passage? {
        val line = timetable.line(update.routeId) ?: return null
        val index = update.stopTimes.indexOfFirst { it.stopId in station.quayIds }
        if (index < 0 || index == update.stopTimes.lastIndex) return null
        val here = update.stopTimes[index]
        if (here.relationship != StopRelationship.SCHEDULED) return null
        val time = here.event?.time ?: return null
        val terminus = timetable.stationOfQuay(update.stopTimes.last().stopId) ?: return null
        return Passage(
            tripId = update.tripId,
            direction = Direction(line, terminus.name),
            scheduled = null,
            expected = time,
            status = PassageStatus.REALTIME,
        )
    }

    private fun TripUpdate.concerns(date: LocalDate, scheduled: Instant, feed: RealtimeFeed?): Boolean {
        if (startDate != null) return startDate == date
        // Sans date explicite, la mise à jour vise la course la plus proche de l'heure du flux.
        val timestamp = feed?.timestamp ?: return false
        return Duration.between(timestamp, scheduled).abs() <= UNDATED_WINDOW
    }

    private fun Passage.isUpcoming(now: Instant): Boolean =
        if (status == PassageStatus.REALTIME) expected >= now - DEPARTURE_GRACE else expected >= now

    /** Ordre fixe, propre à l'arrêt ; une destination exceptionnelle suit les autres de sa ligne. */
    private fun group(station: Station, passages: List<Passage>): List<DirectionPassages> {
        val ranks = station.directions.withIndex().associate { it.value to it.index }
        val order = compareBy<Direction, Line>(Line.DISPLAY_ORDER) { it.line }
            .thenBy { ranks[it] ?: Int.MAX_VALUE }
            .thenBy { it.destination }
        return passages.groupBy { it.direction }.toSortedMap(order)
            .map { (direction, list) -> DirectionPassages(direction, list.sortedBy { it.expected }) }
    }

    companion object {
        /**
         * Un véhicule suivi en temps réel reste affiché un court instant après l'heure prévue : un
         * tram sur dix passe avec plus d'une demi-minute de décalage.
         */
        val DEPARTURE_GRACE: Duration = Duration.ofSeconds(30)

        /** Retard maximal pris en compte pour une course dont l'heure théorique est dépassée. */
        private val LOOK_BEHIND: Duration = Duration.ofMinutes(90)
        private val LOOK_AHEAD: Duration = Duration.ofHours(24)
        private val UNDATED_WINDOW: Duration = Duration.ofHours(6)
        private val PROPAGATION_LIMIT: Duration = Duration.ofHours(1)
    }
}
