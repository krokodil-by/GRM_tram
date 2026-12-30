package fr.tramreims.data

import android.app.Application
import fr.tramreims.FakeGtfs
import fr.tramreims.TUESDAY
import fr.tramreims.model.Timetable
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TimetableStoreTest {
    private val directory: File = Files.createTempDirectory("horaires").toFile()

    private fun describe(timetable: Timetable) = timetable.stations.map { station ->
        listOf(station.id, station.name, station.latitude, station.longitude, station.quayIds, station.directions) +
            timetable.callsAt(station).map { listOf(it.trip.id, it.trip.service, it.trip.direction, it.quayId, it.sequence, it.departureSeconds) }
    }

    @Test
    fun `restitue la grille à l'identique`() {
        val saved = FakeGtfs.timetable(
            FakeGtfs.north("N1", "14:16"),
            FakeGtfs.south("S1", "25:10"),
            FakeGtfs.debre("D1", "08:00"),
            FakeGtfs.south("S2", "09:00", service = "SUNDAY"),
            FakeGtfs.bus("B1", "09:00"),
        )
        TimetableStore(directory).save(saved)
        val loaded = TimetableStore(directory).load()!!

        assertEquals(saved.zone, loaded.zone)
        assertEquals(saved.lines, loaded.lines)
        assertEquals(saved.directions, loaded.directions)
        assertEquals(describe(saved), describe(loaded))
        assertEquals(saved.services.map { it.toEpochDays().toList() }, loaded.services.map { it.toEpochDays().toList() })
        assertEquals(saved.covers(TUESDAY), loaded.covers(TUESDAY))
    }

    @Test
    fun `une grille relue peut être enregistrée à nouveau`() {
        val store = TimetableStore(directory)
        store.save(FakeGtfs.timetable(FakeGtfs.north("N1", "14:16"), FakeGtfs.bus("B1", "09:00")))
        val first = store.load()!!
        store.save(first)
        assertEquals(describe(first), describe(store.load()!!))
    }

    @Test
    fun `ignore un fichier absent, tronqué ou d'un ancien format`() {
        val store = TimetableStore(directory)
        assertNull(store.load())

        store.save(FakeGtfs.timetable(FakeGtfs.north("N1", "14:16")))
        val file = File(directory, "timetable.bin")
        val bytes = file.readBytes()
        for (size in listOf(bytes.size - 1, bytes.size - 12, bytes.size / 2, 6, 0)) {
            file.delete()
            file.writeBytes(bytes.copyOf(size))
            assertNull("$size octets", store.load())
        }
        file.delete()
        file.writeBytes(byteArrayOf(0, 0, 0, 99) + bytes.drop(4))
        assertNull(store.load())
    }
}
