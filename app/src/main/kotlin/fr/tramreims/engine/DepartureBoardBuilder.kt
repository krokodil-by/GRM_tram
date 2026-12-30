package fr.tramreims.engine

import fr.tramreims.gtfs.Destinations
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.DestinationPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableCall
import fr.tramreims.model.TimetableTrip
import fr.tramreims.model.TramStop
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
class DepartureBoardBuilder(private val timetable: Timetable) {

    fun build(stop: TramStop, now: Instant, feed: RealtimeFeed?): DepartureBoard {
        val live = feed?.takeIf { it.isFresh(now) }
        val updates = feed?.takeIf { it.cancellationsApply(now) }
            ?.trips.orEmpty()
            .filter { live != null || it.relationship == TripRelationship.CANCELLED }

        val matched = HashSet<TripUpdate>()
        val updatesByTrip = updates.groupBy { it.tripId }
        val passages = ArrayList<Passage>()

        val today = now.atZone(timetable.zone).toLocalDate()
        // La veille couvre les courses d'après minuit, le lendemain les premiers trams du matin.
        for (date in listOf(today.minusDays(1), today, today.plusDays(1))) {
            val dayStart = timetable.serviceDayStart(date)
            for (trip in timetable.trips) {
                if (!timetable.services[trip.service].runsOn(date)) continue
                for (call in trip.calls) {
                    if (call.stop != stop) continue
                    val scheduled = dayStart.plusSeconds(call.departureSeconds.toLong())
                    if (scheduled < now - LOOK_BEHIND || scheduled > now + LOOK_AHEAD) continue
                    val update = updatesByTrip[trip.tripId]?.firstOrNull { it.concerns(date, scheduled, feed) }
                    if (update != null) matched += update
                    merge(trip, call, scheduled, update)?.let { passages += it }
                }
            }
        }

        if (live != null) {
            for (update in live.trips) {
                if (update.relationship == TripRelationship.ADDED && update !in matched) {
                    addedPassage(stop, update)?.let { passages += it }
                }
            }
        }

        return DepartureBoard(
            stop = stop,
            computedAt = now,
            destinations = group(passages.filter { it.isUpcoming(now) }),
            realtimeAvailable = live != null,
        )
    }

    private fun merge(trip: TimetableTrip, call: TimetableCall, scheduled: Instant, update: TripUpdate?): Passage? {
        val theoretical = Passage(
            tripId = trip.tripId,
            destination = trip.destination,
            scheduled = scheduled,
            expected = scheduled,
            status = PassageStatus.SCHEDULED,
        )
        if (update == null) return theoretical
        if (update.relationship == TripRelationship.CANCELLED) {
            return theoretical.copy(status = PassageStatus.CANCELLED)
        }
        return when (val forecast = forecast(call, scheduled, update)) {
            Forecast.Unknown -> theoretical
            Forecast.Skipped -> theoretical.copy(status = PassageStatus.CANCELLED)
            Forecast.AlreadyPassed -> null
            is Forecast.At -> theoretical.copy(expected = forecast.time, status = PassageStatus.REALTIME)
        }
    }

    private sealed interface Forecast {
        data object Unknown : Forecast
        data object Skipped : Forecast
        data object AlreadyPassed : Forecast
        data class At(val time: Instant) : Forecast
    }

    private fun forecast(call: TimetableCall, scheduled: Instant, update: TripUpdate): Forecast {
        val direct = update.stopTimes.firstOrNull { it.matches(call) }
        if (direct != null) {
            return when (direct.relationship) {
                StopRelationship.SKIPPED -> Forecast.Skipped
                StopRelationship.NO_DATA -> Forecast.Unknown
                StopRelationship.SCHEDULED -> direct.timeFor(scheduled)?.let { Forecast.At(it) } ?: Forecast.Unknown
            }
        }

        val sequenced = update.stopTimes.filter { it.sequence != null }.sortedBy { it.sequence }
        // Norme GTFS-RT : le retard constaté à un arrêt se propage aux arrêts suivants.
        val previous = sequenced.lastOrNull { it.sequence!! < call.sequence }
        if (previous != null) {
            val delay = previous.event?.delaySeconds
            return if (previous.relationship == StopRelationship.SCHEDULED && delay != null) {
                Forecast.At(scheduled.plusSeconds(delay.toLong()))
            } else {
                Forecast.Unknown
            }
        }
        // Le flux ne décrit plus que des arrêts situés après le nôtre : le tram est déjà passé.
        if (sequenced.isNotEmpty()) return Forecast.AlreadyPassed

        val delay = update.delaySeconds ?: return Forecast.Unknown
        return Forecast.At(scheduled.plusSeconds(delay.toLong()))
    }

    private fun StopTimeUpdate.matches(call: TimetableCall): Boolean =
        if (sequence != null) sequence == call.sequence else stopId == call.quayId

    private fun StopTimeUpdate.timeFor(scheduled: Instant): Instant? {
        val event = event ?: return null
        return event.time ?: event.delaySeconds?.let { scheduled.plusSeconds(it.toLong()) }
    }

    /** Course absente de la grille : la destination est celle du dernier arrêt annoncé. */
    private fun addedPassage(stop: TramStop, update: TripUpdate): Passage? {
        val quays = timetable.quays[stop].orEmpty()
        val index = update.stopTimes.indexOfFirst { it.stopId in quays }
        if (index < 0 || index == update.stopTimes.lastIndex) return null
        val here = update.stopTimes[index]
        if (here.relationship != StopRelationship.SCHEDULED) return null
        val time = here.event?.time ?: return null
        val destination = timetable.stationNames[update.stopTimes.last().stopId]
        if (destination.isNullOrBlank()) return null
        return Passage(update.tripId, destination, scheduled = null, expected = time, status = PassageStatus.REALTIME)
    }

    private fun TripUpdate.concerns(date: LocalDate, scheduled: Instant, feed: RealtimeFeed?): Boolean {
        if (startDate != null) return startDate == date
        // Sans date explicite, la mise à jour vise la course la plus proche de l'heure du flux.
        val timestamp = feed?.timestamp ?: return false
        return Duration.between(timestamp, scheduled).abs() <= UNDATED_WINDOW
    }

    private fun Passage.isUpcoming(now: Instant): Boolean =
        if (status == PassageStatus.REALTIME) expected >= now - DEPARTURE_GRACE else expected >= now

    /** Regroupe par destination, dans un ordre stable d'un rafraîchissement à l'autre. */
    private fun group(passages: List<Passage>): List<DestinationPassages> =
        passages.groupBy { Destinations.normalize(it.destination) }
            .map { (_, list) ->
                val sorted = list.sortedBy { it.expected }
                DestinationPassages(sorted.first().destination, sorted)
            }
            .sortedWith(compareBy({ rank(it.destination) }, { it.destination }))

    /** Les destinations les plus desservies d'abord : leur place ne change pas au fil des minutes. */
    private fun rank(destination: String): Int = -(tripCounts[Destinations.normalize(destination)] ?: 0)

    private val tripCounts: Map<String, Int> by lazy {
        timetable.trips.groupingBy { Destinations.normalize(it.destination) }.eachCount()
    }

    companion object {
        /** Un tram en temps réel reste affiché quelques secondes, le temps de quitter le quai. */
        val DEPARTURE_GRACE: Duration = Duration.ofSeconds(20)

        /** Retard maximal pris en compte pour un tram dont l'heure théorique est dépassée. */
        private val LOOK_BEHIND: Duration = Duration.ofMinutes(90)
        private val LOOK_AHEAD: Duration = Duration.ofHours(24)
        private val UNDATED_WINDOW: Duration = Duration.ofHours(6)
    }
}
