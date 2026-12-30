package fr.tramreims.ui

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager

/** Autorisations accordées par l'utilisateur. Toutes sont facultatives. */
data class Access(
    val location: Boolean = false,
    val preciseLocation: Boolean = false,
    val backgroundLocation: Boolean = false,
    /** Faux pour la version Google Play, qui ne demande jamais la position en permanence. */
    val backgroundLocationOffered: Boolean = true,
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
                backgroundLocationOffered = context.packageManager
                    .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                    .requestedPermissions.orEmpty().contains(ACCESS_BACKGROUND_LOCATION),
                locationEnabled = context.getSystemService(LocationManager::class.java).isLocationEnabled,
                notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
            )
        }
    }
}
