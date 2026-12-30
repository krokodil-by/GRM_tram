package fr.tramreims.location

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.location.LocationManager.FUSED_PROVIDER
import android.location.LocationRequest
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper.idleMainLooper

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LocationReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = shadowOf(context.getSystemService(LocationManager::class.java))
    private val reader = LocationReader(context)
    private val requests get() = manager.getLocationRequests(FUSED_PROVIDER)

    @Before
    fun prepare() {
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        manager.setProviderEnabled(FUSED_PROVIDER, true)
    }

    private fun location(latitude: Double, age: Duration = Duration.ZERO) = Location(FUSED_PROVIDER).apply {
        this.latitude = latitude
        longitude = 4.03
        accuracy = 20f
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - age.toNanos()
    }

    private fun lastKnown(age: Duration) = manager.setLastKnownLocation(FUSED_PROVIDER, location(49.25, age))

    @Test
    fun `une position récente suffit au widget, sans nouvelle mesure`() = runTest {
        lastKnown(Duration.ofMinutes(4))
        assertEquals(49.25, reader.read()!!.latitude, 0.0)
        assertEquals("aucune attente", 0, currentTime)
    }

    @Test
    fun `le widget ne mesure qu'à basse consommation`() = runTest {
        lastKnown(Duration.ofMinutes(6))
        val position = async { reader.read() }
        runCurrent()
        assertEquals(LocationRequest.QUALITY_LOW_POWER, requests.single().quality)
        assertNull("une position ancienne n'est jamais réutilisée", position.await())
        assertTrue("la mesure est abandonnée", requests.isEmpty())
    }

    @Test
    fun `les arrêts alentour demandent une mesure précise`() = runTest {
        lastKnown(Duration.ofMinutes(4))
        val position = async { reader.read(nearby = true) }
        runCurrent()
        assertEquals(LocationRequest.QUALITY_HIGH_ACCURACY, requests.single().quality)
        manager.simulateLocation(FUSED_PROVIDER, location(49.21))
        idleMainLooper()
        assertEquals(49.21, position.await()!!.latitude, 0.0)
    }

    @Test
    fun `arrêts alentour sans nouvelle mesure - une position de quelques minutes, jamais plus ancienne`() = runTest {
        lastKnown(Duration.ofMinutes(4))
        assertEquals(49.25, reader.read(nearby = true)!!.latitude, 0.0)
        assertEquals("laisse au GPS le temps de démarrer", 20_000, currentTime)
        lastKnown(Duration.ofMinutes(6))
        assertNull(reader.read(nearby = true))
    }

    @Test
    fun `sans autorisation ou localisation désactivée, ne lit rien`() = runTest {
        lastKnown(Duration.ofMinutes(1))
        manager.setLocationEnabled(false)
        assertNull(reader.read())
        manager.setLocationEnabled(true)
        shadowOf(context).denyPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        assertNull(reader.read())
    }
}
