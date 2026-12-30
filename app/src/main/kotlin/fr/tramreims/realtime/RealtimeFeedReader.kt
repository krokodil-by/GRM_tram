package fr.tramreims.realtime

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Décode un flux GTFS-Realtime en ne gardant que les courses retenues par [keep].
 *
 * Numéros de champs : https://gtfs.org/documentation/realtime/proto/
 */
class RealtimeFeedReader(private val keep: (tripId: String, routeId: String) -> Boolean) {

    fun read(bytes: ByteArray): RealtimeFeed {
        var timestamp: Instant? = null
        val trips = ArrayList<TripUpdate>()
        val compact = ByteArrayOutputStream()
        val reader = ProtoReader(bytes)
        while (true) {
            val start = reader.position
            when (reader.nextField()) {
                0 -> break
                1 -> {
                    timestamp = readHeaderTimestamp(reader.readMessage())
                    compact.write(bytes, start, reader.position - start)
                }
                2 -> readEntity(reader.readMessage())?.let {
                    trips += it
                    compact.write(bytes, start, reader.position - start)
                }
                else -> reader.skip()
            }
        }
        return RealtimeFeed(
            timestamp = timestamp ?: throw MalformedFeedException("Flux temps réel sans horodatage"),
            trips = trips,
            compact = compact.toByteArray(),
        )
    }

    private fun readHeaderTimestamp(reader: ProtoReader): Instant? {
        var timestamp: Instant? = null
        while (true) {
            when (reader.nextField()) {
                0 -> return timestamp
                3 -> timestamp = Instant.ofEpochSecond(reader.readLong())
                else -> reader.skip()
            }
        }
    }

    private fun readEntity(reader: ProtoReader): TripUpdate? {
        var deleted = false
        var update: TripUpdate? = null
        while (true) {
            when (reader.nextField()) {
                0 -> return update.takeUnless { deleted }
                2 -> deleted = reader.readLong() != 0L
                3 -> update = readTripUpdate(reader.readMessage())
                else -> reader.skip()
            }
        }
    }

    private fun readTripUpdate(reader: ProtoReader): TripUpdate? {
        var descriptor: TripDescriptor? = null
        val stopTimes = ArrayList<StopTimeUpdate>()
        var delay: Int? = null
        while (true) {
            when (reader.nextField()) {
                0 -> break
                1 -> {
                    val trip = readTripDescriptor(reader.readMessage())
                    // Une course de bus est écartée dès son identification.
                    if (!keep(trip.tripId, trip.routeId)) return null
                    descriptor = trip
                }
                2 -> stopTimes += readStopTimeUpdate(reader.readMessage())
                5 -> delay = reader.readInt()
                else -> reader.skip()
            }
        }
        val trip = descriptor ?: return null
        return TripUpdate(trip.tripId, trip.routeId, trip.startDate, trip.relationship, stopTimes, delay)
    }

    private class TripDescriptor(
        val tripId: String,
        val routeId: String,
        val startDate: LocalDate?,
        val relationship: TripRelationship,
    )

    private fun readTripDescriptor(reader: ProtoReader): TripDescriptor {
        var tripId = ""
        var routeId = ""
        var startDate: LocalDate? = null
        var relationship = TripRelationship.SCHEDULED
        while (true) {
            when (reader.nextField()) {
                0 -> return TripDescriptor(tripId, routeId, startDate, relationship)
                1 -> tripId = reader.readString()
                3 -> startDate = parseDate(reader.readString())
                4 -> relationship = when (reader.readInt()) {
                    // ADDED, UNSCHEDULED, NEW : pas de grille théorique à laquelle se référer.
                    1, 2, 8 -> TripRelationship.ADDED
                    // CANCELED, DELETED
                    3, 7 -> TripRelationship.CANCELLED
                    // SCHEDULED, REPLACEMENT, DUPLICATED et valeurs futures
                    else -> TripRelationship.SCHEDULED
                }
                5 -> routeId = reader.readString()
                else -> reader.skip()
            }
        }
    }

    private fun readStopTimeUpdate(reader: ProtoReader): StopTimeUpdate {
        var sequence: Int? = null
        var stopId = ""
        var arrival: StopTimeEvent? = null
        var departure: StopTimeEvent? = null
        var relationship = StopRelationship.SCHEDULED
        while (true) {
            when (reader.nextField()) {
                0 -> return StopTimeUpdate(sequence, stopId, arrival, departure, relationship)
                1 -> sequence = reader.readInt()
                2 -> arrival = readStopTimeEvent(reader.readMessage())
                3 -> departure = readStopTimeEvent(reader.readMessage())
                4 -> stopId = reader.readString()
                5 -> relationship = when (reader.readInt()) {
                    1 -> StopRelationship.SKIPPED
                    2 -> StopRelationship.NO_DATA
                    else -> StopRelationship.SCHEDULED
                }
                else -> reader.skip()
            }
        }
    }

    private fun readStopTimeEvent(reader: ProtoReader): StopTimeEvent? {
        var time: Instant? = null
        var delay: Int? = null
        while (true) {
            when (reader.nextField()) {
                0 -> return if (time == null && delay == null) null else StopTimeEvent(time, delay)
                1 -> delay = reader.readInt()
                2 -> time = reader.readLong().takeIf { it > 0 }?.let(Instant::ofEpochSecond)
                else -> reader.skip()
            }
        }
    }

    private fun parseDate(text: String): LocalDate? =
        runCatching { LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
}
