package fr.tramreims.gtfs

import fr.tramreims.model.DepartureTable
import fr.tramreims.model.Direction
import fr.tramreims.model.Line
import fr.tramreims.model.Mode
import fr.tramreims.model.ServiceDays
import fr.tramreims.model.Station
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableTrip
import java.io.File
import java.nio.ByteBuffer
import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.zip.ZipFile

/** Condense une archive GTFS : toutes les lignes, tous les arrêts, tous les départs. */
object GtfsTimetableReader {
    private val basicDate = DateTimeFormatter.BASIC_ISO_DATE

    fun read(archive: File): Timetable = ZipFile(archive).use { read(it) }

    fun read(zip: ZipFile): Timetable {
        val zone = readZone(zip)
        val stops = readStops(zip)
        val services = LinkedHashMap<String, Int>()
        val trips = readTrips(zip, readLines(zip), services)
        val visits = readVisits(zip, trips, stops)

        val directions = LinkedHashMap<Direction, Int>()
        for (trip in trips) {
            val headsign = trip.headsign.ifBlank { stops.places.getOrNull(trip.lastPlace)?.name.orEmpty() }
            trip.direction = directions.getOrPut(Direction(trip.line, Names.tidy(headsign))) { directions.size }
        }
        // On ne monte pas dans un véhicule qui termine ici : son arrivée n'est pas un départ.
        visits.discard { trips[visits.trip[it]].lastSequence == visits.sequence[it] }
        if (visits.size == 0) throw GtfsFormatException("Aucun départ dans les données")

        val allDirections = directions.keys.toList()
        val dates = readServiceDates(zip, services.keys)
        val layout = arrange(stops, trips, visits, allDirections)
        return Timetable(
            zone = zone,
            services = services.keys.map { ServiceDays.of(dates[it].orEmpty()) },
            directions = allDirections,
            stations = layout.stations,
            trips = trips.map { TimetableTrip(it.id, it.service, allDirections[it.direction]) },
            departures = buildDepartures(layout, visits),
        )
    }

    /** Quai ou regroupement de quais, dans l'ordre du fichier. */
    private class Place(val id: String, val name: String, val latitude: Double, val longitude: Double, val parent: String)

    private class Stops(val places: List<Place>) {
        val index = places.withIndex().associate { it.value.id to it.index }

        /** Regroupement auquel appartient chaque quai, à défaut le quai lui-même. */
        val station = IntArray(places.size) { index[places[it].parent] ?: it }
    }

    private class Trip(val id: String, val line: Line, val service: Int, val headsign: String) {
        var direction = -1
        var lastSequence = -1
        var lastPlace = -1
    }

    /** Passages de toutes les courses, en colonnes : il y en a plus de 500 000. */
    private class Visits {
        var size = 0
            private set
        var trip = IntArray(1 shl 16)
            private set
        var place = IntArray(1 shl 16)
            private set
        var sequence = IntArray(1 shl 16)
            private set
        var departure = IntArray(1 shl 16)
            private set

        fun add(trip: Int, place: Int, sequence: Int, departure: Int) {
            if (size == this.trip.size) {
                this.trip = this.trip.copyOf(size * 2)
                this.place = this.place.copyOf(size * 2)
                this.sequence = this.sequence.copyOf(size * 2)
                this.departure = this.departure.copyOf(size * 2)
            }
            set(size++, trip, place, sequence, departure)
        }

        inline fun discard(unwanted: (Int) -> Boolean) {
            var kept = 0
            for (i in 0 until size) if (!unwanted(i)) set(kept++, trip[i], place[i], sequence[i], departure[i])
            size = kept
        }

        fun set(index: Int, trip: Int, place: Int, sequence: Int, departure: Int) {
            this.trip[index] = trip
            this.place[index] = place
            this.sequence[index] = sequence
            this.departure[index] = departure
        }
    }

    /** Arrêts triés par nom. Pour chaque quai : numéro de son arrêt, et rang dans celui-ci. */
    private class Layout(val stations: List<Station>, val station: IntArray, val rank: IntArray)

    private fun readZone(zip: ZipFile): ZoneId =
        zip.csv("agency.txt") { csv ->
            val zone = csv.column("agency_timezone")
            if (csv.next()) runCatching { ZoneId.of(csv[zone]) }.getOrNull() else null
        } ?: ZoneId.of("Europe/Paris")

    private fun readLines(zip: ZipFile): Map<String, Line> {
        val lines = HashMap<String, Line>()
        zip.requireCsv("routes.txt") { csv ->
            val id = csv.requireColumn("route_id")
            val shortName = csv.column("route_short_name")
            val longName = csv.column("route_long_name")
            val type = csv.column("route_type")
            val color = csv.column("route_color")
            val textColor = csv.column("route_text_color")
            while (csv.next()) {
                val background = LineColors.parse(csv[color]) ?: LineColors.DEFAULT
                lines[csv[id]] = Line(
                    id = csv[id],
                    name = csv[shortName].ifEmpty { csv[longName].ifEmpty { csv[id] } },
                    // 0 et 900 à 906 (codification étendue) désignent le tramway.
                    mode = if (csv[type].toIntOrNull().let { it == 0 || it in 900..906 }) Mode.TRAM else Mode.BUS,
                    color = background,
                    textColor = LineColors.readable(LineColors.parse(csv[textColor]), background),
                )
            }
        }
        return lines
    }

    /** Courses triées par identifiant ; [services] reçoit les calendriers utilisés, dans l'ordre. */
    private fun readTrips(zip: ZipFile, lines: Map<String, Line>, services: MutableMap<String, Int>): List<Trip> {
        val trips = ArrayList<Trip>()
        zip.requireCsv("trips.txt") { csv ->
            val route = csv.requireColumn("route_id")
            val service = csv.requireColumn("service_id")
            val id = csv.requireColumn("trip_id")
            val headsign = csv.column("trip_headsign")
            while (csv.next()) {
                val line = lines[csv[route]] ?: continue
                trips += Trip(csv[id], line, services.getOrPut(csv[service]) { services.size }, csv[headsign])
            }
        }
        trips.sortBy { it.id }
        return trips
    }

    private fun readStops(zip: ZipFile): Stops {
        val places = ArrayList<Place>()
        zip.requireCsv("stops.txt") { csv ->
            val id = csv.requireColumn("stop_id")
            val name = csv.column("stop_name")
            val latitude = csv.column("stop_lat")
            val longitude = csv.column("stop_lon")
            val parent = csv.column("parent_station")
            while (csv.next()) {
                places += Place(
                    id = csv[id],
                    name = csv[name],
                    latitude = csv[latitude].toDoubleOrNull() ?: Double.NaN,
                    longitude = csv[longitude].toDoubleOrNull() ?: Double.NaN,
                    parent = csv[parent],
                )
            }
        }
        return Stops(places)
    }

    private fun readVisits(zip: ZipFile, trips: List<Trip>, stops: Stops): Visits {
        val indexes = HashMap<String, Int>(trips.size * 2)
        trips.forEachIndexed { index, trip -> indexes[trip.id] = index }
        val visits = Visits()
        zip.requireCsv("stop_times.txt") { csv ->
            val tripId = csv.requireColumn("trip_id")
            val stopId = csv.requireColumn("stop_id")
            val sequence = csv.requireColumn("stop_sequence")
            val departure = csv.column("departure_time")
            val arrival = csv.column("arrival_time")
            val pickup = csv.column("pickup_type")
            while (csv.next()) {
                val index = indexes[csv[tripId]] ?: continue
                val place = stops.index[csv[stopId]] ?: continue
                val order = csv[sequence].toIntOrNull() ?: continue
                val trip = trips[index]
                if (order > trip.lastSequence) {
                    trip.lastSequence = order
                    trip.lastPlace = place
                }
                val time = parseTime(csv[departure].ifEmpty { csv[arrival] })
                if (time >= 0 && csv[pickup] != "1") visits.add(index, place, order, time)
            }
        }
        return visits
    }

    /** Regroupe les quais desservis par arrêt et classe les départs possibles de chacun. */
    private fun arrange(stops: Stops, trips: List<Trip>, visits: Visits, directions: List<Direction>): Layout {
        val quays = HashMap<Int, MutableSet<Int>>()
        val frequency = HashMap<Int, IntArray>()
        for (i in 0 until visits.size) {
            val station = stops.station[visits.place[i]]
            quays.getOrPut(station) { LinkedHashSet() } += visits.place[i]
            frequency.getOrPut(station) { IntArray(directions.size) }[trips[visits.trip[i]].direction]++
        }
        val names = quays.keys.associateWith { Names.tidy(stops.places[it].name) }
        val sorted = quays.keys.sortedWith(compareBy(Collator.getInstance(Locale.FRENCH)) { names.getValue(it) })

        val stationOfQuay = IntArray(stops.places.size)
        val rankInStation = IntArray(stops.places.size)
        val stations = sorted.mapIndexed { index, station ->
            val platforms = quays.getValue(station).toList()
            platforms.forEachIndexed { rank, quay ->
                stationOfQuay[quay] = index
                rankInStation[quay] = rank
            }
            val counts = frequency.getValue(station)
            // Pour chaque ligne, les destinations habituelles précèdent les services partiels.
            val order = compareBy<Int, Line>(Line.DISPLAY_ORDER) { directions[it].line }
                .thenByDescending { counts[it] }
                .thenBy { directions[it].destination }
            val place = stops.places[station]
            Station(
                id = place.id,
                name = names.getValue(station),
                latitude = place.latitude,
                longitude = place.longitude,
                quayIds = platforms.map { stops.places[it].id },
                directions = counts.indices.filter { counts[it] > 0 }.sortedWith(order).map { directions[it] },
            )
        }
        return Layout(stations, stationOfQuay, rankInStation)
    }

    /** Range les départs par arrêt. */
    private fun buildDepartures(layout: Layout, visits: Visits): DepartureTable {
        val offsets = IntArray(layout.stations.size + 1)
        for (i in 0 until visits.size) offsets[layout.station[visits.place[i]] + 1]++
        for (station in layout.stations.indices) offsets[station + 1] += offsets[station]

        val next = offsets.copyOf()
        val records = ByteBuffer.allocate(visits.size * DepartureTable.RECORD_BYTES)
        for (i in 0 until visits.size) {
            val quay = visits.place[i]
            DepartureTable.put(
                records = records,
                position = next[layout.station[quay]]++,
                trip = visits.trip[i],
                quay = layout.rank[quay],
                sequence = visits.sequence[i],
                seconds = visits.departure[i],
            )
        }
        return DepartureTable(offsets, records)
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
