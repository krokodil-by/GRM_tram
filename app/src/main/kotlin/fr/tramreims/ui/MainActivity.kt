package fr.tramreims.ui

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.tramreims.live.LiveService
import fr.tramreims.model.TramStop
import fr.tramreims.refresh.TimetableJob
import fr.tramreims.tramApp
import fr.tramreims.widget.TramWidget
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Écran unique de l'application : passages détaillés, choix de l'arrêt et réglages. */
class MainActivity : ComponentActivity(), MainActions {
    private val app by lazy { tramApp }

    private var access by mutableStateOf(Access())
    private var liveEnabled by mutableStateOf(false)

    private val permissionRequest = registerForActivityResult(RequestMultiplePermissions()) { results ->
        access = Access.read(this)
        when {
            // Refus définitif : Android n'affiche plus sa boîte de dialogue, seuls les réglages restent.
            results.isNotEmpty() && results.none { it.value } && results.none { shouldShowRequestPermissionRationale(it.key) } ->
                openAppSettings()
            results.keys.any { it != POST_NOTIFICATIONS } -> {
                refresh()
                // Le service en cours ne profite de la nouvelle autorisation qu'une fois relancé.
                if (app.settings.live) LiveService.start(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TimetableJob.schedule(this)
        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle()
            TramTheme { MainScreen(state, access, liveEnabled, actions = this) }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.repository.refresh(MAX_AGE)
                TramWidget.publishPreview(this@MainActivity, app.repository.state.value)
                while (true) {
                    delay(RENDER_PERIOD.toMillis())
                    app.repository.refresh(MAX_AGE)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Les autorisations ont pu changer dans les réglages du téléphone.
        access = Access.read(this)
        liveEnabled = app.settings.live
        // Relance le suivi s'il a été interrompu, et lui rend l'accès à la position.
        if (liveEnabled) LiveService.start(this)
    }

    override fun refresh() {
        lifecycleScope.launch { app.repository.refresh() }
    }

    override fun chooseStop(stop: TramStop?) {
        lifecycleScope.launch { app.repository.chooseStop(stop) }
    }

    override fun setLive(enabled: Boolean) {
        app.settings.live = enabled
        liveEnabled = enabled
        if (enabled) {
            if (!access.notifications) permissionRequest.launch(arrayOf(POST_NOTIFICATIONS))
            LiveService.start(this)
        } else {
            LiveService.stop(this)
        }
    }

    override fun addWidget(): Boolean = TramWidget.requestPin(this)

    override fun allowLocation() = permissionRequest.launch(arrayOf(ACCESS_COARSE_LOCATION))

    override fun allowPreciseLocation() =
        permissionRequest.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))

    override fun allowBackgroundLocation() = permissionRequest.launch(arrayOf(ACCESS_BACKGROUND_LOCATION))

    override fun allowNotifications() = permissionRequest.launch(arrayOf(POST_NOTIFICATIONS))

    override fun openLocationSettings() = startActivity(Intent(ACTION_LOCATION_SOURCE_SETTINGS))

    private fun openAppSettings() =
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private companion object {
        val MAX_AGE: Duration = Duration.ofSeconds(30)
        val RENDER_PERIOD: Duration = Duration.ofSeconds(5)
    }
}
