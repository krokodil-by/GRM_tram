package fr.tramreims.ui

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager

/** Autorisations accordées par l'utilisateur. Toutes sont facultatives. */
data class Access(
    val location: Boolean = false,
    val preciseLocation: Boolean = false,
    val backgroundLocation: Boolean = false,
    /** Localisation activée dans les réglages du téléphone. */
    val locationEnabled: Boolean = true,
    val notifications: Boolean = false,
) {
    companion object {
        fun read(context: Context): Access {
            fun granted(permission: String) =
                context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            return Access(
                location = granted(ACCESS_COARSE_LOCATION),
                preciseLocation = granted(ACCESS_FINE_LOCATION),
                backgroundLocation = granted(ACCESS_BACKGROUND_LOCATION),
                locationEnabled = context.getSystemService(LocationManager::class.java).isLocationEnabled,
                notifications = granted(POST_NOTIFICATIONS),
            )
        }
    }
}
