package fr.tramreims.model

import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.BitSet

/**
 * Horaires théoriques de tout le réseau, condensés à partir de l'archive GTFS.
 *
 * Seuls les départs de l'arrêt affiché sont décodés : les quelque 500 000 autres restent sur le
 * stockage du téléphone, sans occuper de mémoire.
 */
class Timetable(
    val zone: ZoneId,
    val services: List<ServiceDays>,
    val directions: List<Direction>,
    /** Triés par nom. */
    val stations: List<Station>,
    /** Triées par identifiant. */
    val trips: List<TimetableTrip>,
    val departures: DepartureTable,
) {
    private val stationsById = stations.associateBy { it.id }
    private val stationsByQuay by lazy { stations.flatMap { station -> station.quayIds.map { it to station } }.toMap() }

    val lines: List<Line> = directions.map { it.line }.distinct()

    @Volatile private var lastCalls: Pair<Station, List<TimetableCall>>? = null

    val firstDay: LocalDate? = services.mapNotNull { it.firstDay }.minOrNull()
    val lastDay: LocalDate? = services.mapNotNull { it.lastDay }.maxOrNull()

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

    fun station(id: String): Station? = stationsById[id]

    fun stationOfQuay(quayId: String): Station? = stationsByQuay[quayId]

    fun line(id: String): Line? = lines.find { it.id == id }

    fun hasTrip(id: String): Boolean = trips.binarySearchBy(id) { it.id } >= 0

    /** Tous les départs théoriques d'un arrêt, quel que soit le jour. */
    fun callsAt(station: Station): List<TimetableCall> {
        lastCalls?.let { (known, calls) -> if (known === station) return calls }
        val calls = departures.read(stations.indexOf(station)) { trip, quay, sequence, seconds ->
            TimetableCall(trips[trip], station.quayIds[quay], sequence, seconds)
        }
        lastCalls = station to calls
        return calls
    }
}

class TimetableTrip(
    val id: String,
    /** Position du calendrier de circulation dans [Timetable.services]. */
    val service: Int,
    val direction: Direction,
)

/** Départ théorique d'une course à un quai. */
class TimetableCall(
    val trip: TimetableTrip,
    val quayId: String,
    val sequence: Int,
    /** Secondes depuis le début de la journée d'exploitation ; dépasse 86 400 après minuit. */
    val departureSeconds: Int,
)

/**
 * Départs rangés par arrêt, en enregistrements de taille fixe : ceux de l'arrêt numéro `n` occupent
 * les positions [offsets]`[n]` à [offsets]`[n + 1]`.
 */
class DepartureTable(val offsets: IntArray, val records: ByteBuffer) {
    init {
        require(records.capacity() == offsets.last() * RECORD_BYTES) { "Table des départs incomplète" }
    }

    fun <T> read(station: Int, build: (trip: Int, quay: Int, sequence: Int, seconds: Int) -> T): List<T> =
        List(offsets[station + 1] - offsets[station]) { index ->
            val at = (offsets[station] + index) * RECORD_BYTES
            build(
                records.getInt(at),
                records.getShort(at + 8).toInt(),
                records.getShort(at + 10).toInt(),
                records.getInt(at + 4),
            )
        }

    companion object {
        const val RECORD_BYTES = 12

        fun put(records: ByteBuffer, position: Int, trip: Int, quay: Int, sequence: Int, seconds: Int) {
            val at = position * RECORD_BYTES
            records.putInt(at, trip)
            records.putInt(at + 4, seconds)
            records.putShort(at + 8, quay.toShort())
            records.putShort(at + 10, sequence.toShort())
        }
    }
}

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
            val origin = epochDays.minOrNull() ?: return ServiceDays(LocalDate.ofEpochDay(0), BitSet())
            val bits = BitSet()
            for (day in epochDays) if (day - origin <= MAX_DAYS) bits.set(day - origin)
            return ServiceDays(LocalDate.ofEpochDay(origin.toLong()), bits)
        }
    }
}
