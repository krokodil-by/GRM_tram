package fr.tramreims.data

import android.app.Application
import fr.tramreims.FakeGtfs
import fr.tramreims.TUESDAY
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

    @Test
    fun `restitue la grille à l'identique`() {
        val saved = FakeGtfs.timetable(
            FakeGtfs.north("N1", "14:16"),
            FakeGtfs.south("S1", "25:10"),
            FakeGtfs.debre("D1", "08:00"),
            FakeGtfs.south("S2", "09:00", service = "SUNDAY"),
        )
        TimetableStore(directory).save(saved)
        val loaded = TimetableStore(directory).load()!!

        assertEquals(saved.zone, loaded.zone)
        assertEquals(saved.routeIds, loaded.routeIds)
        assertEquals(saved.quays, loaded.quays)
        assertEquals(saved.stationNames, loaded.stationNames)
        assertEquals(saved.services.map { it.toEpochDays().toList() }, loaded.services.map { it.toEpochDays().toList() })
        fun describe(timetable: fr.tramreims.model.Timetable) = timetable.trips.map { trip ->
            listOf(trip.tripId, trip.service, trip.destination) +
                trip.calls.flatMap { listOf(it.stop, it.quayId, it.sequence, it.departureSeconds) }
        }
        assertEquals(describe(saved), describe(loaded))
        assertEquals(saved.covers(TUESDAY), loaded.covers(TUESDAY))
    }

    @Test
    fun `ignore un fichier absent, tronqué ou d'un ancien format`() {
        val store = TimetableStore(directory)
        assertNull(store.load())

        store.save(FakeGtfs.timetable(FakeGtfs.north("N1", "14:16")))
        val file = File(directory, "timetable.bin")
        val bytes = file.readBytes()
        file.writeBytes(bytes.copyOf(bytes.size / 2))
        assertNull(store.load())

        file.writeBytes(byteArrayOf(0, 0, 0, 99) + bytes.drop(4))
        assertNull(store.load())
    }
}
