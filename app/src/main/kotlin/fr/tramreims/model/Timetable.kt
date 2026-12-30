package fr.tramreims.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.BitSet

/**
 * Horaires théoriques du tram, réduits aux seuls arrêts suivis.
 *
 * L'archive GTFS complète (tout le réseau, bus compris) pèse plusieurs mégaoctets ; seule cette
 * version condensée est conservée sur le téléphone.
 */
class Timetable(
    val zone: ZoneId,
    val trips: List<TimetableTrip>,
    val services: List<ServiceDays>,
    /** Identifiants GTFS des lignes de tram, pour filtrer le flux temps réel. */
    val routeIds: Set<String>,
    /** Quais réellement retenus pour chaque arrêt suivi. */
    val quays: Map<TramStop, Set<String>>,
    /** Nom des stations de tram par quai, pour nommer la destination des courses ajoutées. */
    val stationNames: Map<String, String>,
) {
    val tripIds: Set<String> by lazy { trips.mapTo(HashSet(trips.size * 2)) { it.tripId } }

    val firstDay: LocalDate? by lazy { services.mapNotNull { it.firstDay }.minOrNull() }
    val lastDay: LocalDate? by lazy { services.mapNotNull { it.lastDay }.maxOrNull() }

    fun covers(date: LocalDate): Boolean {
        val first = firstDay ?: return false
        val last = lastDay ?: return false
        return date in first..last
    }

    /**
     * Instant de référence d'une journée d'exploitation : « midi moins douze heures » (norme GTFS),
     * ce qui reste juste les jours de changement d'heure.
     */
    fun serviceDayStart(date: LocalDate): Instant =
        date.atTime(LocalTime.NOON).atZone(zone).toInstant().minusSeconds(12 * 3600L)
}

/** Une course de tram et ses passages aux arrêts suivis. */
class TimetableTrip(
    val tripId: String,
    /** Position du calendrier de circulation dans [Timetable.services]. */
    val service: Int,
    val destination: String,
    val calls: List<TimetableCall>,
)

/** Passage théorique d'une course à un arrêt suivi. */
class TimetableCall(
    val stop: TramStop,
    val quayId: String,
    val sequence: Int,
    /** Secondes depuis le début de la journée d'exploitation ; dépasse 86 400 après minuit. */
    val departureSeconds: Int,
)

/** Jours de circulation d'un service GTFS. */
class ServiceDays(private val origin: LocalDate, private val days: BitSet) {
    val firstDay: LocalDate? get() = days.nextSetBit(0).takeIf { it >= 0 }?.let { origin.plusDays(it.toLong()) }
    val lastDay: LocalDate? get() = days.length().takeIf { it > 0 }?.let { origin.plusDays(it - 1L) }

    fun runsOn(date: LocalDate): Boolean {
        val index = date.toEpochDay() - origin.toEpochDay()
        return index in 0..MAX_DAYS && days.get(index.toInt())
    }

    /** Jours actifs, sous forme compacte pour l'enregistrement. */
    fun toEpochDays(): IntArray =
        days.stream().map { (origin.toEpochDay() + it).toInt() }.toArray()

    companion object {
        /** Garde-fou contre des dates aberrantes : dix ans. */
        const val MAX_DAYS = 3660L

        fun of(dates: Collection<LocalDate>): ServiceDays =
            ofEpochDays(dates.map { it.toEpochDay().toInt() }.toIntArray())

        fun ofEpochDays(epochDays: IntArray): ServiceDays {
            val origin = epochDays.minOrNull() ?: return ServiceDays(LocalDate.EPOCH, BitSet())
            val bits = BitSet()
            for (day in epochDays) if (day - origin <= MAX_DAYS) bits.set(day - origin)
            return ServiceDays(LocalDate.ofEpochDay(origin.toLong()), bits)
        }
    }
}
