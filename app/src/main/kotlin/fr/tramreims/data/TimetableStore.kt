package fr.tramreims.data

import android.util.AtomicFile
import fr.tramreims.model.ServiceDays
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableCall
import fr.tramreims.model.TimetableTrip
import fr.tramreims.model.TramStop
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.time.ZoneId

/** Conserve la grille théorique condensée sur le téléphone, pour fonctionner hors connexion. */
class TimetableStore(directory: File) {
    private val file = AtomicFile(File(directory, "timetable.bin"))

    /** Dernière grille valide, ou null si elle est absente ou illisible. */
    fun load(): Timetable? = try {
        DataInputStream(ByteArrayInputStream(file.readFully())).use(::read)
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    @Throws(IOException::class)
    fun save(timetable: Timetable) {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { write(timetable, it) }
        // Écriture atomique : une coupure en cours de route laisse l'ancienne version intacte.
        val output = file.startWrite()
        try {
            output.write(bytes.toByteArray())
            file.finishWrite(output)
        } catch (e: IOException) {
            file.failWrite(output)
            throw e
        }
    }

    private fun write(timetable: Timetable, out: DataOutputStream) {
        out.writeInt(FORMAT)
        out.writeUTF(timetable.zone.id)
        out.writeStrings(timetable.routeIds)
        out.writeInt(timetable.quays.size)
        for ((stop, quays) in timetable.quays) {
            out.writeUTF(stop.name)
            out.writeStrings(quays)
        }
        out.writeInt(timetable.stationNames.size)
        for ((id, name) in timetable.stationNames) {
            out.writeUTF(id)
            out.writeUTF(name)
        }
        out.writeInt(timetable.services.size)
        for (service in timetable.services) {
            val days = service.toEpochDays()
            out.writeInt(days.size)
            days.forEach(out::writeInt)
        }
        val destinations = timetable.trips.map { it.destination }.distinct()
        out.writeStrings(destinations)
        out.writeInt(timetable.trips.size)
        for (trip in timetable.trips) {
            out.writeUTF(trip.tripId)
            out.writeInt(trip.service)
            out.writeInt(destinations.indexOf(trip.destination))
            out.writeInt(trip.calls.size)
            for (call in trip.calls) {
                out.writeUTF(call.stop.name)
                out.writeUTF(call.quayId)
                out.writeInt(call.sequence)
                out.writeInt(call.departureSeconds)
            }
        }
    }

    private fun read(input: DataInputStream): Timetable {
        if (input.readInt() != FORMAT) throw IOException("Format de grille obsolète")
        val zone = ZoneId.of(input.readUTF())
        val routeIds = input.readStrings().toSet()
        val quays = List(input.readInt()) { TramStop.valueOf(input.readUTF()) to input.readStrings().toSet() }.toMap()
        val stationNames = List(input.readInt()) { input.readUTF() to input.readUTF() }.toMap()
        val services = List(input.readInt()) {
            val days = IntArray(input.readInt())
            for (i in days.indices) days[i] = input.readInt()
            ServiceDays.ofEpochDays(days)
        }
        val destinations = input.readStrings()
        val trips = List(input.readInt()) {
            TimetableTrip(
                tripId = input.readUTF(),
                service = input.readInt(),
                destination = destinations[input.readInt()],
                calls = List(input.readInt()) {
                    TimetableCall(
                        stop = TramStop.valueOf(input.readUTF()),
                        quayId = input.readUTF(),
                        sequence = input.readInt(),
                        departureSeconds = input.readInt(),
                    )
                },
            )
        }
        return Timetable(zone, trips, services, routeIds, quays, stationNames)
    }

    private fun DataOutputStream.writeStrings(values: Collection<String>) {
        writeInt(values.size)
        values.forEach(::writeUTF)
    }

    private fun DataInputStream.readStrings(): List<String> = List(readInt()) { readUTF() }

    private companion object {
        /** À incrémenter si le format change : l'ancienne grille est alors simplement retéléchargée. */
        const val FORMAT = 1
    }
}
