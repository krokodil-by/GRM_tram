package fr.tramreims.realtime

import com.google.transit.realtime.GtfsRealtime
import com.google.transit.realtime.GtfsRealtime.TripDescriptor.ScheduleRelationship
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate as OfficialStopTimeUpdate
import fr.tramreims.FakeFeed
import fr.tramreims.TUESDAY
import fr.tramreims.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RealtimeFeedReaderTest {
    private val now = at(TUESDAY, "10:00:00")

    @Test
    fun `lit tous les champs utiles`() {
        val feed = FakeFeed.feed(
            now,
            FakeFeed.trip(
                "T1",
                FakeFeed.stop(sequence = 2, stopId = "287", arrival = now.plusSeconds(60), departure = now.plusSeconds(90)),
                FakeFeed.stop(sequence = 3, stopId = "300", delay = -45),
                FakeFeed.stop(sequence = 4, stopId = "776", relationship = OfficialStopTimeUpdate.ScheduleRelationship.SKIPPED),
                delay = -30,
            ),
        )
        assertEquals(now, feed.timestamp)
        val trip = feed.trips.single()
        assertEquals("T1", trip.tripId)
        assertEquals("TRAM", trip.routeId)
        assertEquals(TUESDAY, trip.startDate)
        assertEquals(-30, trip.delaySeconds)
        val (first, second, third) = trip.stopTimes
        assertEquals(2, first.sequence)
        assertEquals("287", first.stopId)
        assertEquals(now.plusSeconds(90), first.event?.time)
        assertEquals(now.plusSeconds(60), first.arrival?.time)
        assertEquals(-45, second.event?.delaySeconds)
        assertNull(second.event?.time)
        assertEquals(StopRelationship.SKIPPED, third.relationship)
    }

    @Test
    fun `reconnaît les courses ajoutées et supprimées`() {
        val feed = FakeFeed.feed(
            now,
            FakeFeed.trip("A", relationship = ScheduleRelationship.ADDED),
            FakeFeed.trip("B", relationship = ScheduleRelationship.CANCELED),
            FakeFeed.trip("C", relationship = ScheduleRelationship.DELETED),
            FakeFeed.trip("D"),
        )
        assertEquals(
            listOf(TripRelationship.ADDED, TripRelationship.CANCELLED, TripRelationship.CANCELLED, TripRelationship.SCHEDULED),
            feed.trips.map { it.relationship },
        )
    }

    @Test
    fun `écarte les courses non retenues et ignore les autres types d'entités`() {
        val message = GtfsRealtime.FeedMessage.parseFrom(FakeFeed.bytes(now, FakeFeed.trip("T1"), FakeFeed.trip("BUS"))).toBuilder()
            .addEntity(
                GtfsRealtime.FeedEntity.newBuilder().setId("v").setVehicle(
                    GtfsRealtime.VehiclePosition.newBuilder().setPosition(
                        GtfsRealtime.Position.newBuilder().setLatitude(49.2f).setLongitude(4.0f).setOdometer(12.5),
                    ),
                ),
            )
            .addEntity(GtfsRealtime.FeedEntity.newBuilder().setId("x").setIsDeleted(true).setTripUpdate(FakeFeed.trip("T1")))
            .build()
        val feed = RealtimeFeedReader { trip, _ -> trip == "T1" }.read(message.toByteArray())
        assertEquals(listOf("T1"), feed.trips.map { it.tripId })
    }

    @Test
    fun `la version enregistrée est réduite au tram et relisible`() {
        val bus = Array(50) { index -> FakeFeed.trip("BUS$index", FakeFeed.stop(sequence = 1, departure = now)) }
        val bytes = FakeFeed.bytes(now, FakeFeed.trip("T1", FakeFeed.stop(sequence = 2, departure = now)), *bus)
        val reader = RealtimeFeedReader { trip, _ -> trip == "T1" }
        val compact = reader.read(bytes).compact
        assertTrue(compact.size < bytes.size / 10)

        val reread = reader.read(compact)
        assertEquals(now, reread.timestamp)
        assertEquals(now, reread.trips.single().stopTimes.single().event?.time)
        assertEquals(1, GtfsRealtime.FeedMessage.parseFrom(compact).entityCount)
    }

    @Test
    fun `rejette un flux tronqué, vide ou qui n'est pas du protobuf`() {
        val bytes = FakeFeed.bytes(now, FakeFeed.trip("T1", FakeFeed.stop(sequence = 2, departure = now)))
        val reader = RealtimeFeedReader { _, _ -> true }
        assertThrows(MalformedFeedException::class.java) { reader.read(bytes.copyOf(bytes.size - 3)) }
        assertThrows(MalformedFeedException::class.java) { reader.read(ByteArray(0)) }
        assertThrows(MalformedFeedException::class.java) { reader.read("<html>Erreur 502</html>".toByteArray()) }
    }

    @Test
    fun `un flux ancien n'est plus du temps réel`() {
        val feed = FakeFeed.feed(now)
        assertTrue(feed.isFresh(now.plusSeconds(170)))
        assertEquals(false, feed.isFresh(now.plusSeconds(200)))
        assertTrue(feed.cancellationsApply(now.plusSeconds(1800)))
    }
}
