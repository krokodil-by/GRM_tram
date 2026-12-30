package fr.tramreims.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.CancellationSignal
import android.os.SystemClock
import fr.tramreims.engine.GeoPoint
import java.time.Duration
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Position du téléphone, au moindre coût.
 *
 * La dernière position connue du système est réutilisée tant qu'elle est récente : dans la plupart
 * des cas, aucune nouvelle mesure n'est déclenchée. Sinon, une mesure basse consommation (réseau
 * mobile et Wi-Fi) est demandée. Seule une recherche des arrêts alentour, lancée à la main, peut
 * allumer le GPS. La position n'est ni enregistrée ni transmise.
 */
class LocationReader(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    val isPermitted: Boolean
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    val isEnabled: Boolean get() = manager.isLocationEnabled

    /**
     * Renvoie null si la localisation est refusée, désactivée ou introuvable.
     *
     * @param nearby vrai pour chercher les arrêts alentour, à la demande de l'utilisateur : la mesure
     * doit alors être toute récente et précise, quitte à prendre plus de temps.
     */
    @SuppressLint("MissingPermission")
    suspend fun read(nearby: Boolean = false): GeoPoint? {
        if (!isPermitted || !isEnabled) return null
        return try {
            val last = PROVIDERS.filter { manager.hasProvider(it) }
                .mapNotNull { manager.getLastKnownLocation(it) }
                .maxByOrNull { it.elapsedRealtimeNanos }
            val limit = if (nearby) NEARBY_MAX_AGE else MAX_AGE
            // Sans nouvelle mesure, une position de quelques minutes vaut mieux que rien ; plus ancienne, elle tromperait.
            val location = last?.takeIf { it.age <= limit } ?: measure(nearby) ?: last?.takeIf { it.age <= MAX_AGE }
            location?.toPoint()
        } catch (_: SecurityException) {
            // Autorisation retirée entre-temps, ou lecture en arrière-plan non autorisée.
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun measure(nearby: Boolean): Location? {
        val provider = PROVIDERS.firstOrNull { manager.hasProvider(it) && manager.isProviderEnabled(it) } ?: return null
        val timeout = if (nearby) NEARBY_TIMEOUT else TIMEOUT
        val request = LocationRequest.Builder(0)
            .setQuality(if (nearby) LocationRequest.QUALITY_HIGH_ACCURACY else LocationRequest.QUALITY_LOW_POWER)
            .setDurationMillis(timeout.toMillis())
            .build()
        return withTimeoutOrNull(timeout.toMillis()) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                manager.getCurrentLocation(provider, request, cancellation, context.mainExecutor) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            }
        }
    }

    private val Location.age: Duration get() = Duration.ofNanos(SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos)

    private fun Location.toPoint() = GeoPoint(latitude, longitude, accuracy.toDouble())

    private companion object {
        val PROVIDERS = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val MAX_AGE: Duration = Duration.ofMinutes(5)
        val NEARBY_MAX_AGE: Duration = Duration.ofSeconds(30)
        val TIMEOUT: Duration = Duration.ofSeconds(8)

        /** Le GPS met souvent plus de dix secondes à donner une première position. */
        val NEARBY_TIMEOUT: Duration = Duration.ofSeconds(20)
    }
}
