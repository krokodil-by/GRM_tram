package fr.tramreims.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.CancellationSignal
import fr.tramreims.engine.GeoPoint
import java.time.Duration
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Position approximative du téléphone, au moindre coût.
 *
 * La dernière position connue du système est réutilisée tant qu'elle est récente : dans la plupart
 * des cas, aucune nouvelle mesure n'est déclenchée. Sinon, une mesure basse consommation (réseau
 * mobile et Wi-Fi, jamais le GPS) est demandée. La position n'est ni enregistrée ni transmise.
 */
class LocationReader(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    val isPermitted: Boolean
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    val isEnabled: Boolean get() = manager.isLocationEnabled

    /** Renvoie null si la localisation est refusée, désactivée ou introuvable. */
    @SuppressLint("MissingPermission")
    suspend fun read(): GeoPoint? {
        if (!isPermitted || !isEnabled) return null
        return try {
            val last = PROVIDERS.filter { manager.hasProvider(it) }
                .mapNotNull { manager.getLastKnownLocation(it) }
                .minByOrNull { it.elapsedRealtimeAgeMillis }
            val location = if (last != null && last.elapsedRealtimeAgeMillis <= MAX_AGE.toMillis()) last else measure()
            // Une position trop vague ne doit pas faire changer d'arrêt.
            location?.takeIf { it.accuracy <= MAX_ERROR_METERS }?.toPoint()
        } catch (_: SecurityException) {
            // Autorisation retirée entre-temps, ou lecture en arrière-plan non autorisée.
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun measure(): Location? {
        val provider = PROVIDERS.firstOrNull { manager.hasProvider(it) && manager.isProviderEnabled(it) } ?: return null
        val request = LocationRequest.Builder(0)
            .setQuality(LocationRequest.QUALITY_LOW_POWER)
            .setDurationMillis(MEASURE_TIMEOUT.toMillis())
            .build()
        return withTimeoutOrNull(MEASURE_TIMEOUT.toMillis()) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                manager.getCurrentLocation(provider, request, cancellation, context.mainExecutor) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            }
        }
    }

    private fun Location.toPoint() = GeoPoint(latitude, longitude)

    private companion object {
        val PROVIDERS = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val MAX_AGE: Duration = Duration.ofMinutes(5)
        val MEASURE_TIMEOUT: Duration = Duration.ofSeconds(8)
        const val MAX_ERROR_METERS = 5_000f
    }
}
