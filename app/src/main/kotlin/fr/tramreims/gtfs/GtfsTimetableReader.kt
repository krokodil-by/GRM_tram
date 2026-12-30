package fr.tramreims.gtfs

import fr.tramreims.location.distanceMeters
import fr.tramreims.model.ServiceDays
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableCall
import fr.tramreims.model.TimetableTrip
import fr.tramreims.model.TramStop
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.zip.ZipFile

/** Extrait d'une archive GTFS les seuls horaires de tram aux arrêts suivis. */
object GtfsTimetableReader {
    private const val TRAM_ROUTE_ID = "TRAM"

    /** Rayon de recherche d'un quai lorsque son identifiant a changé. */
    private const val QUAY_SEARCH_RADIUS_METERS = 150.0

    private val basicDate = DateTimeFormatter.BASIC_ISO_DATE

    fun read(archive: File): Timetable = ZipFile(archive).use { read(it) }

    fun read(zip: ZipFile): Timetable {
        val zone = readZone(zip)
        val routes = readTramRoutes(zip)
        val trips = readTrips(zip, routes)
        val stops = readStops(zip)
        val visits = readVisits(zip, trips)
        val quays = resolveQuays(stops, visits.values)
        val stopByQuay = quays.flatMap { (stop, ids) -> ids.map { it to stop } }.toMap()

        val serviceIndexes = LinkedHashMap<String, Int>()
        val timetableTrips = ArrayList<TimetableTrip>()
        for ((tripId, tripVisits) in visits) {
            val trip = trips.getValue(tripId)
            val last = tripVisits.last()
            val calls = tripVisits.mapNotNull { visit ->
                val stop = stopByQuay[visit.stopId]
                // On ne monte pas dans un tram qui termine ici : son arrivée n'est pas un départ.
                if (stop == null || visit === last || !visit.boarding || visit.departure < 0) {
                    null
                } else {
                    TimetableCall(stop, visit.stopId, visit.sequence, visit.departure)
                }
            }
            if (calls.isEmpty()) continue
            val headsign = trip.headsign.ifBlank { stops[last.stopId]?.name.orEmpty() }
            timetableTrips += TimetableTrip(
                tripId = tripId,
                service = serviceIndexes.getOrPut(trip.serviceId) { serviceIndexes.size },
                destination = Destinations.clean(headsign),
                calls = calls,
            )
        }
        if (timetableTrips.isEmpty()) {
            throw GtfsFormatException("Aucune course de tram trouvée aux arrêts suivis")
        }

        val dates = readServiceDates(zip, serviceIndexes.keys)
        return Timetable(
            zone = zone,
            trips = timetableTrips,
            services = serviceIndexes.keys.map { ServiceDays.of(dates[it].orEmpty()) },
            routeIds = routes,
            quays = quays,
            stationNames = visits.values.asSequence().flatten().map { it.stopId }.distinct()
                .associateWith { Destinations.clean(stops[it]?.name.orEmpty()) },
        )
    }

    private class Trip(val serviceId: String, val headsign: String)

    private class StopInfo(val name: String, val latitude: Double, val longitude: Double)

    private class Visit(val stopId: String, val sequence: Int, val departure: Int, val boarding: Boolean)

    private fun readZone(zip: ZipFile): ZoneId =
        zip.csv("agency.txt") { csv ->
            val zone = csv.column("agency_timezone")
            if (csv.next()) runCatching { ZoneId.of(csv[zone]) }.getOrNull() else null
        } ?: ZoneId.of("Europe/Paris")

    /** Lignes de tram : `route_type` 0 (ou 900 à 906 en codification étendue), ou identifiant `TRAM`. */
    private fun readTramRoutes(zip: ZipFile): Set<String> {
        val routes = HashSet<String>()
        zip.requireCsv("routes.txt") { csv ->
            val id = csv.requireColumn("route_id")
            val type = csv.column("route_type")
            while (csv.next()) {
                val routeType = csv[type].toIntOrNull()
                if (csv[id] == TRAM_ROUTE_ID || routeType == 0 || routeType in 900..906) routes += csv[id]
            }
        }
        if (routes.isEmpty()) throw GtfsFormatException("Aucune ligne de tram dans les données")
        return routes
    }

    private fun readTrips(zip: ZipFile, routes: Set<String>): Map<String, Trip> {
        val trips = HashMap<String, Trip>()
        zip.requireCsv("trips.txt") { csv ->
            val route = csv.requireColumn("route_id")
            val service = csv.requireColumn("service_id")
            val id = csv.requireColumn("trip_id")
            val headsign = csv.column("trip_headsign")
            while (csv.next()) {
                if (csv[route] in routes) trips[csv[id]] = Trip(csv[service], csv[headsign])
            }
        }
        return trips
    }

    private fun readStops(zip: ZipFile): Map<String, StopInfo> {
        val stops = HashMap<String, StopInfo>()
        zip.requireCsv("stops.txt") { csv ->
            val id = csv.requireColumn("stop_id")
            val name = csv.column("stop_name")
            val latitude = csv.column("stop_lat")
            val longitude = csv.column("stop_lon")
            while (csv.next()) {
                stops[csv[id]] = StopInfo(
                    name = csv[name],
                    latitude = csv[latitude].toDoubleOrNull() ?: Double.NaN,
                    longitude = csv[longitude].toDoubleOrNull() ?: Double.NaN,
                )
            }
        }
        return stops
    }

    /** Passages de chaque course de tram, triés par ordre de desserte. */
    private fun readVisits(zip: ZipFile, trips: Map<String, Trip>): Map<String, List<Visit>> {
        val visits = LinkedHashMap<String, MutableList<Visit>>()
        zip.requireCsv("stop_times.txt") { csv ->
            val trip = csv.requireColumn("trip_id")
            val stop = csv.requireColumn("stop_id")
            val sequence = csv.requireColumn("stop_sequence")
            val departure = csv.column("departure_time")
            val arrival = csv.column("arrival_time")
            val pickup = csv.column("pickup_type")
            while (csv.next()) {
                if (csv[trip] !in trips) continue
                val order = csv[sequence].toIntOrNull() ?: continue
                visits.getOrPut(csv[trip]) { ArrayList() } += Visit(
                    stopId = csv[stop],
                    sequence = order,
                    departure = parseTime(csv[departure].ifEmpty { csv[arrival] }),
                    boarding = csv[pickup] != "1",
                )
            }
        }
        visits.values.forEach { list -> list.sortBy { it.sequence } }
        return visits
    }

    /**
     * Quais de tram de chaque arrêt suivi : les identifiants connus s'ils sont desservis par le
     * tram, sinon les quais desservis à proximité immédiate des coordonnées de référence.
     */
    private fun resolveQuays(
        stops: Map<String, StopInfo>,
        visits: Collection<List<Visit>>,
    ): Map<TramStop, Set<String>> {
        val served = visits.asSequence().flatten().map { it.stopId }.toHashSet()
        return TramStop.entries.associateWith { stop ->
            stop.quayIds.filterTo(HashSet()) { it in served }.ifEmpty {
                served.filterTo(HashSet()) { id ->
                    val info = stops[id]
                    info != null && distanceMeters(
                        stop.latitude, stop.longitude, info.latitude, info.longitude,
                    ) <= QUAY_SEARCH_RADIUS_METERS
                }
            }
        }
    }

    private fun readServiceDates(zip: ZipFile, services: Set<String>): Map<String, Set<LocalDate>> {
        val dates = HashMap<String, MutableSet<LocalDate>>()
        zip.csv("calendar.txt") { csv ->
            val service = csv.requireColumn("service_id")
            val start = csv.requireColumn("start_date")
            val end = csv.requireColumn("end_date")
            val days = DayOfWeek.entries.associateWith { csv.column(it.name.lowercase()) }
            while (csv.next()) {
                if (csv[service] !in services) continue
                val first = parseDate(csv[start]) ?: continue
                val last = parseDate(csv[end]) ?: continue
                if (ChronoUnit.DAYS.between(first, last) !in 0..ServiceDays.MAX_DAYS) continue
                val active = dates.getOrPut(csv[service]) { HashSet() }
                var day = first
                while (day <= last) {
                    if (csv[days.getValue(day.dayOfWeek)] == "1") active += day
                    day = day.plusDays(1)
                }
            }
        }
        zip.csv("calendar_dates.txt") { csv ->
            val service = csv.requireColumn("service_id")
            val date = csv.requireColumn("date")
            val exception = csv.requireColumn("exception_type")
            while (csv.next()) {
                if (csv[service] !in services) continue
                val day = parseDate(csv[date]) ?: continue
                val active = dates.getOrPut(csv[service]) { HashSet() }
                when (csv[exception]) {
                    "1" -> active += day
                    "2" -> active -= day
                }
            }
        }
        return dates
    }

    /** « 25:04:00 » → secondes ; -1 si l'heure est absente ou illisible. */
    internal fun parseTime(text: String): Int {
        val parts = text.split(':')
        if (parts.size != 3) return -1
        val hours = parts[0].trim().toIntOrNull() ?: return -1
        val minutes = parts[1].toIntOrNull() ?: return -1
        val seconds = parts[2].toIntOrNull() ?: return -1
        return hours * 3600 + minutes * 60 + seconds
    }

    private fun parseDate(text: String): LocalDate? =
        runCatching { LocalDate.parse(text, basicDate) }.getOrNull()

    private inline fun <T> ZipFile.csv(name: String, block: (CsvReader) -> T): T? {
        // Certaines archives rangent leurs fichiers dans un sous-dossier.
        val entry = getEntry(name) ?: entries().asSequence().firstOrNull { it.name.endsWith("/$name") }
            ?: return null
        return CsvReader(getInputStream(entry)).use(block)
    }

    private inline fun <T> ZipFile.requireCsv(name: String, block: (CsvReader) -> T): T =
        csv(name, block) ?: throw GtfsFormatException("Fichier $name absent de l'archive")
}
