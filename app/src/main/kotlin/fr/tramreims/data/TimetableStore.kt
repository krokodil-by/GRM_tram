package fr.tramreims.data

import android.util.AtomicFile
import fr.tramreims.model.DepartureTable
import fr.tramreims.model.Direction
import fr.tramreims.model.Line
import fr.tramreims.model.Mode
import fr.tramreims.model.ServiceDays
import fr.tramreims.model.Station
import fr.tramreims.model.Timetable
import fr.tramreims.model.TimetableTrip
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.time.ZoneId

/**
 * Conserve la grille théorique sur le téléphone, pour fonctionner hors connexion.
 *
 * Le fichier commence par la description du réseau, lue en mémoire, et se termine par la table des
 * départs. Celle-ci pèse plusieurs mégaoctets : elle reste sur le stockage, où le système ne lit que
 * les pages consultées.
 */
class TimetableStore(directory: File) {
    private val file = AtomicFile(File(directory, "timetable.bin"))

    /** Dernière grille valide, ou null si elle est absente ou illisible. */
    fun load(): Timetable? = try {
        file.openRead().use(::read)
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    @Throws(IOException::class)
    fun save(timetable: Timetable) {
        val network = ByteArrayOutputStream().also { DataOutputStream(it).writeNetwork(timetable) }
        // Écriture atomique : une coupure en cours de route laisse l'ancienne version intacte.
        val output = file.startWrite()
        try {
            DataOutputStream(output).apply {
                writeInt(FORMAT)
                writeInt(network.size())
                network.writeTo(this)
            }
            val records = timetable.departures.records.duplicate().apply { clear() }
            while (records.hasRemaining()) output.channel.write(records)
            file.finishWrite(output)
        } catch (e: IOException) {
            file.failWrite(output)
            throw e
        }
    }

    private fun read(stream: FileInputStream): Timetable {
        val header = DataInputStream(stream)
        if (header.readInt() != FORMAT) throw IOException("Format de grille obsolète")
        val network = ByteArray(header.readInt())
        header.readFully(network)
        val start = stream.channel.position()
        val records = stream.channel.map(FileChannel.MapMode.READ_ONLY, start, stream.channel.size() - start)
        return DataInputStream(network.inputStream()).run {
            val zone = ZoneId.of(readUTF())
            val services = readList { ServiceDays.ofEpochDays(readInts()) }
            val lines = readList { Line(readUTF(), readUTF(), Mode.valueOf(readUTF()), readInt(), readInt()) }
            val directions = readList { Direction(lines[readInt()], readUTF()) }
            val stations = readList {
                Station(
                    id = readUTF(),
                    name = readUTF(),
                    latitude = readDouble(),
                    longitude = readDouble(),
                    quayIds = readList { readUTF() },
                    directions = readInts().map { directions[it] },
                )
            }
            val trips = readList { TimetableTrip(readUTF(), readInt(), directions[readInt()]) }
            Timetable(zone, services, directions, stations, trips, DepartureTable(readInts(), records))
        }
    }

    private fun DataOutputStream.writeNetwork(timetable: Timetable) {
        writeUTF(timetable.zone.id)
        writeList(timetable.services) { writeInts(it.toEpochDays()) }
        val lines = timetable.directions.map { it.line }.distinct()
        writeList(lines) {
            writeUTF(it.id)
            writeUTF(it.name)
            writeUTF(it.mode.name)
            writeInt(it.color)
            writeInt(it.textColor)
        }
        writeList(timetable.directions) {
            writeInt(lines.indexOf(it.line))
            writeUTF(it.destination)
        }
        val directionIndexes = timetable.directions.withIndex().associate { it.value to it.index }
        writeList(timetable.stations) { station ->
            writeUTF(station.id)
            writeUTF(station.name)
            writeDouble(station.latitude)
            writeDouble(station.longitude)
            writeList(station.quayIds) { writeUTF(it) }
            writeInts(IntArray(station.directions.size) { directionIndexes.getValue(station.directions[it]) })
        }
        writeList(timetable.trips) {
            writeUTF(it.id)
            writeInt(it.service)
            writeInt(directionIndexes.getValue(it.direction))
        }
        writeInts(timetable.departures.offsets)
    }

    private inline fun <T> DataOutputStream.writeList(values: List<T>, write: (T) -> Unit) {
        writeInt(values.size)
        values.forEach(write)
    }

    private inline fun <T> DataInputStream.readList(read: () -> T): List<T> = List(readInt()) { read() }

    private fun DataOutputStream.writeInts(values: IntArray) {
        writeInt(values.size)
        values.forEach(::writeInt)
    }

    private fun DataInputStream.readInts(): IntArray = IntArray(readInt()) { readInt() }

    private companion object {
        /** À incrémenter si le format change : l'ancienne grille est alors simplement retéléchargée. */
        const val FORMAT = 2
    }
}
