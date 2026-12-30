package fr.tramreims

import com.google.transit.realtime.GtfsRealtime
import com.google.transit.realtime.GtfsRealtime.TripDescriptor.ScheduleRelationship
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate
import fr.tramreims.gtfs.GtfsTimetableReader
import fr.tramreims.model.Timetable
import fr.tramreims.realtime.RealtimeFeed
import fr.tramreims.realtime.RealtimeFeedReader
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

val PARIS: ZoneId = ZoneId.of("Europe/Paris")

/** Mardi de service normal utilisé par la plupart des tests. */
val TUESDAY: LocalDate = LocalDate.of(2027, 1, 12)

fun at(date: LocalDate, time: String): Instant =
    LocalDateTime.parse("${date}T$time").atZone(PARIS).toInstant()

/** Petit réseau fictif reprenant la structure et les identifiants des données officielles. */
object FakeGtfs {
    /** Ordre de desserte vers le sud ; 286 et 287 encadrent Danton-Rauseo, 776 la gare TGV. */
    private val southbound = listOf("100", "287", "300", "776")
    private val northbound = listOf("776", "301", "286", "101")

    private val stops = """
        stop_id,stop_name,stop_lat,stop_lon
        100,NEUFCHATEL,49.2800000,4.0300000
        101,NEUFCHATEL,49.2800100,4.0300100
        286,DANTON-RAUSEO,49.2709263,4.0214951
        287,DANTON-RAUSEO,49.2709500,4.0215200
        300,HOPITAL DEBRE,49.2300000,4.0100000
        301,HOPITAL DEBRE,49.2300100,4.0100100
        776,GARE CHAMPAGNE TGV,49.2163152,3.9963321
        900,"Danton, arrêt de bus",49.2709300,4.0214900
    """.trimIndent()

    val base: Map<String, String> = mapOf(
        "agency.txt" to "agency_id,agency_name,agency_url,agency_timezone\n1,Test,https://example.org,Europe/Paris\n",
        "routes.txt" to "route_id,route_short_name,route_long_name,route_type\nTRAM,TRAM,Tramway,0\n7,7,\"Bus, ligne 7\",3\n",
        "stops.txt" to stops,
        "calendar.txt" to "service_id,monday,tuesday,wednesday,thursday,friday,saturday,sunday,start_date,end_date\n" +
            "WEEK,1,1,1,1,1,0,0,20270101,20270331\nSUNDAY,0,0,0,0,0,0,1,20270101,20270331\n",
        "calendar_dates.txt" to "service_id,date,exception_type\nWEEK,20270114,2\nSUNDAY,20270114,1\n",
    )

    class Trip(
        val id: String,
        val headsign: String,
        /** Heure au premier arrêt ; dix minutes séparent chaque arrêt du suivant. */
        val start: String,
        val stops: List<String>,
        val service: String = "WEEK",
        val route: String = "TRAM",
    )

    fun south(id: String, start: String, headsign: String = "GARE CHAMPAGNE TGV", service: String = "WEEK") =
        Trip(id, headsign, start, southbound, service)

    fun north(id: String, start: String, headsign: String = "NEUFCHATEL", service: String = "WEEK") =
        Trip(id, headsign, start, northbound, service)

    /** Service partiel limité à l'hôpital Debré. */
    fun debre(id: String, start: String) = Trip(id, "HOPITAL DEBRE", start, listOf("100", "287", "300"))

    fun timetable(vararg trips: Trip, overrides: Map<String, String> = emptyMap()): Timetable {
        val archive = archive(*trips, overrides = overrides)
        try {
            return GtfsTimetableReader.read(archive)
        } finally {
            archive.delete()
        }
    }

    fun archive(vararg trips: Trip, overrides: Map<String, String> = emptyMap()): File {
        val tripLines = trips.joinToString("") { "${it.route},${it.service},${it.id},${it.headsign},0\n" }
        val timeLines = trips.joinToString("") { trip ->
            val (hours, minutes) = trip.start.split(':').map { it.toInt() }
            trip.stops.withIndex().joinToString("") { (index, stop) ->
                val total = hours * 60 + minutes + index * 10
                val time = "%02d:%02d:00".format(total / 60, total % 60)
                "${trip.id},$time,$time,$stop,${index + 1},0\n"
            }
        }
        val files = base +
            ("trips.txt" to "route_id,service_id,trip_id,trip_headsign,direction_id\n$tripLines") +
            ("stop_times.txt" to "trip_id,arrival_time,departure_time,stop_id,stop_sequence,pickup_type\n$timeLines") +
            overrides
        val file = File.createTempFile("gtfs", ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }
}

/** Fabrique des flux GTFS-RT avec la bibliothèque officielle, puis les relit avec notre décodeur. */
object FakeFeed {
    fun bytes(timestamp: Instant, vararg updates: GtfsRealtime.TripUpdate): ByteArray =
        GtfsRealtime.FeedMessage.newBuilder()
            .setHeader(
                GtfsRealtime.FeedHeader.newBuilder()
                    .setGtfsRealtimeVersion("2.0")
                    .setTimestamp(timestamp.epochSecond),
            )
            .addAllEntity(
                updates.mapIndexed { index, update ->
                    GtfsRealtime.FeedEntity.newBuilder().setId("$index").setTripUpdate(update).build()
                },
            )
            .build()
            .toByteArray()

    fun feed(timestamp: Instant, vararg updates: GtfsRealtime.TripUpdate): RealtimeFeed =
        RealtimeFeedReader { _, _ -> true }.read(bytes(timestamp, *updates))

    fun trip(
        id: String,
        vararg stops: StopTimeUpdate,
        date: LocalDate? = TUESDAY,
        relationship: ScheduleRelationship = ScheduleRelationship.SCHEDULED,
        delay: Int? = null,
    ): GtfsRealtime.TripUpdate {
        val descriptor = GtfsRealtime.TripDescriptor.newBuilder()
            .setTripId(id).setRouteId("TRAM").setScheduleRelationship(relationship)
        if (date != null) descriptor.startDate = date.format(DateTimeFormatter.BASIC_ISO_DATE)
        val update = GtfsRealtime.TripUpdate.newBuilder().setTrip(descriptor).addAllStopTimeUpdate(stops.toList())
        if (delay != null) update.delay = delay
        return update.build()
    }

    fun stop(
        sequence: Int? = null,
        stopId: String? = null,
        departure: Instant? = null,
        arrival: Instant? = null,
        delay: Int? = null,
        relationship: StopTimeUpdate.ScheduleRelationship = StopTimeUpdate.ScheduleRelationship.SCHEDULED,
    ): StopTimeUpdate {
        val builder = StopTimeUpdate.newBuilder().setScheduleRelationship(relationship)
        if (sequence != null) builder.stopSequence = sequence
        if (stopId != null) builder.stopId = stopId
        if (arrival != null) builder.setArrival(GtfsRealtime.TripUpdate.StopTimeEvent.newBuilder().setTime(arrival.epochSecond))
        if (departure != null || delay != null) {
            val event = GtfsRealtime.TripUpdate.StopTimeEvent.newBuilder()
            if (departure != null) event.time = departure.epochSecond
            if (delay != null) event.delay = delay
            builder.setDeparture(event)
        }
        return builder.build()
    }
}
