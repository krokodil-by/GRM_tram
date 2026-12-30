package fr.tramreims.realtime

import com.google.transit.realtime.GtfsRealtime
import com.google.transit.realtime.GtfsRealtime.TripDescriptor.ScheduleRelationship
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate as OfficialStopTimeUpdate
import fr.tramreims.FakeFeed
import fr.tramreims.TUESDAY
import fr.tramreims.at
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                FakeFeed.stop(sequence = 2, stopId = "286", arrival = now.plusSeconds(60), departure = now.plusSeconds(90)),
                FakeFeed.stop(sequence = 3, stopId = "409", delay = -45),
                FakeFeed.stop(sequence = 4, stopId = "775", relationship = OfficialStopTimeUpdate.ScheduleRelationship.SKIPPED),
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
        assertEquals("286", first.stopId)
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
    fun `garde toutes les lignes et ignore les autres types d'entités`() {
        val message = GtfsRealtime.FeedMessage.parseFrom(FakeFeed.bytes(now, FakeFeed.trip("T1"), FakeFeed.trip("B1", route = "U21"))).toBuilder()
            .addEntity(
                GtfsRealtime.FeedEntity.newBuilder().setId("v").setVehicle(
                    GtfsRealtime.VehiclePosition.newBuilder().setPosition(
                        GtfsRealtime.Position.newBuilder().setLatitude(49.2f).setLongitude(4.0f).setOdometer(12.5),
                    ),
                ),
            )
            .addEntity(GtfsRealtime.FeedEntity.newBuilder().setId("x").setIsDeleted(true).setTripUpdate(FakeFeed.trip("T2")))
            .build()
        val feed = RealtimeFeedReader.read(message.toByteArray())
        assertEquals(listOf("T1" to "TRAM", "B1" to "U21"), feed.trips.map { it.tripId to it.routeId })
    }

    @Test
    fun `rejette un flux tronqué, vide ou qui n'est pas du protobuf`() {
        val bytes = FakeFeed.bytes(now, FakeFeed.trip("T1", FakeFeed.stop(sequence = 2, departure = now)))
        for (invalid in listOf(bytes.copyOf(bytes.size - 3), ByteArray(0), "<html>Erreur 502</html>".toByteArray())) {
            assertThrows(MalformedFeedException::class.java) { RealtimeFeedReader.read(invalid) }
        }
    }

    @Test
    fun `un flux ancien n'est plus du temps réel`() {
        val feed = FakeFeed.feed(now)
        assertTrue(feed.isFresh(now + RealtimeFeed.MAX_AGE))
        assertFalse(feed.isFresh(now + RealtimeFeed.MAX_AGE + Duration.ofSeconds(1)))
        assertTrue(feed.cancellationsApply(now.plusSeconds(1800)))
    }
}
