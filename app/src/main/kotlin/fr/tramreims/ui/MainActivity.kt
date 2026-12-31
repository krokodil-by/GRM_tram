package fr.tramreims.ui

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS
import android.provider.Settings.ACTION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.tramreims.R
import fr.tramreims.live.LiveService
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.Theme
import fr.tramreims.refresh.TimetableJob
import fr.tramreims.tramApp
import fr.tramreims.widget.TramWidget
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Activité unique de l'application ; [MainScreen] enchaîne ses écrans. */
class MainActivity : ComponentActivity(), MainActions {
    private val app by lazy { tramApp }

    private var phone by mutableStateOf(PhoneState())

    /** Instant de la dernière demande d'autorisation, et vrai si elle vient de [lookAround]. */
    private var askedAt = 0L
    private var lookingAround = false

    private val permissionRequest = registerForActivityResult(RequestMultiplePermissions()) { results ->
        readPhone()
        val refused = results.isNotEmpty() && results.none { it.value }
        when {
            // Après un refus définitif, Android répond aussitôt, sans rien afficher : seuls les réglages restent.
            refused && SystemClock.elapsedRealtime() - askedAt < SILENT_REFUSAL.toMillis() -> openAppSettings()
            results.keys.any { it != POST_NOTIFICATIONS } -> {
                refresh()
                // Le service en cours ne profite de la nouvelle autorisation qu'une fois relancé.
                if (app.settings.live) LiveService.start(this)
                if (lookingAround && phone.access.location) lookAround()
            }
        }
        lookingAround = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawSystemBars()
        TimetableJob.schedule(this)
        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle()
            TramTheme { MainScreen(state, phone, actions = this) }
        }
        lifecycleScope.launch(Dispatchers.Default) {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Le tout premier téléchargement se termine même si l'application est quittée.
                app.scope.launch { app.repository.refresh(MAX_AGE) }.join()
                TramWidget.publishPreview(this@MainActivity, app.repository.state.value)
                while (true) {
                    delay(RENDER_PERIOD.toMillis())
                    app.repository.refresh(MAX_AGE)
                }
            }
        }
    }

    /** Le thème clair ou sombre change sans recréer l'activité : [TramTheme] peut ainsi passer de l'un à l'autre en douceur. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        window.setBackgroundDrawable(getColor(R.color.page).toDrawable())
    }

    /** Le bandeau des écrans est foncé dans les deux thèmes : l'heure et les symboles d'Android y sont clairs. */
    private fun drawSystemBars() {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        // La barre d'onglets se prolonge sous les boutons d'Android, sans le voile que le système y ajoute. À chaque
        // changement de thème, enableEdgeToEdge le remet depuis une vue de la fenêtre : celle-ci passe juste après.
        window.isNavigationBarContrastEnforced = false
        val unveil = object : View(this) {
            override fun onConfigurationChanged(newConfig: Configuration) {
                window.isNavigationBarContrastEnforced = false
            }
        }
        unveil.visibility = View.GONE
        (window.decorView as ViewGroup).addView(unveil)
    }

    override fun onStart() {
        super.onStart()
        app.repository.open = true
    }

    override fun onStop() {
        app.repository.open = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Les autorisations ont pu changer dans les réglages du téléphone, et le widget être posé ou retiré.
        readPhone()
        // Relance le suivi s'il a été interrompu, et lui rend l'accès à la position.
        if (phone.live) LiveService.start(this)
    }

    private fun readPhone() {
        phone = phone.copy(
            access = Access.read(this),
            live = app.settings.live,
            suggestWidget = !app.settings.widgetDeclined && !TramWidget.isInstalled(this),
        )
    }

    override fun refresh(): Job = app.scope.launch { app.repository.refresh() }

    override fun visit(stationId: String?) {
        app.repository.visited = stationId
        run { app.repository.render() }
    }

    override fun choose(favorite: Favorite?) = run { app.repository.choose(favorite) }

    override fun save(favorite: Favorite, index: Int?) = run { app.repository.save(favorite, index) }

    override fun delete(favorite: Favorite) = run { app.repository.delete(favorite) }

    override fun updateTimetable() = run { app.repository.updateTimetable() }

    override fun setDisplay(display: Display) {
        // Android retient ce choix et l'applique à toute l'application.
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (display.theme) {
                Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
                Theme.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
        run { app.repository.setDisplay(display) }
    }

    /** Un geste va à son terme même si l'écran est quitté aussitôt. Les gestes s'exécutent dans l'ordre. */
    private fun run(action: suspend CoroutineScope.() -> Unit) {
        app.scope.launch(GESTURES, block = action)
    }

    override fun setLive(enabled: Boolean) {
        app.settings.live = enabled
        phone = phone.copy(live = enabled)
        if (enabled) {
            if (!phone.access.notifications && NOTIFICATIONS_ON_REQUEST) allowNotifications()
            LiveService.start(this)
        } else {
            LiveService.stop(this)
        }
    }

    override fun addWidget(): Boolean = TramWidget.requestPin(this)

    override fun declineWidget() {
        app.settings.widgetDeclined = true
        phone = phone.copy(suggestWidget = false)
    }

    override fun lookAround() {
        if (!phone.access.location) {
            lookingAround = true
            return allowPreciseLocation()
        }
        phone = phone.copy(around = Around.Searching)
        lifecycleScope.launch {
            val position = app.location.read(nearby = true)
            phone = phone.copy(around = if (position != null) Around.Found(position) else Around.NotFound)
        }
    }

    override fun allowLocation() = request(ACCESS_COARSE_LOCATION)

    override fun allowPreciseLocation() = request(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)

    override fun allowBackgroundLocation() = request(ACCESS_BACKGROUND_LOCATION)

    override fun allowNotifications() = if (NOTIFICATIONS_ON_REQUEST) {
        request(POST_NOTIFICATIONS)
    } else {
        startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, packageName))
    }

    private fun request(vararg permissions: String) {
        askedAt = SystemClock.elapsedRealtime()
        permissionRequest.launch(arrayOf(*permissions))
    }

    override fun openLocationSettings() = startActivity(Intent(ACTION_LOCATION_SOURCE_SETTINGS))

    override fun openWeb(address: String) = try {
        startActivity(Intent(Intent.ACTION_VIEW, address.toUri()))
    } catch (_: ActivityNotFoundException) {
        // Aucun navigateur installé : rien à ouvrir.
    }

    override fun openLockScreenSettings() = try {
        startActivity(Intent(ACTION_LOCK_SCREEN_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(ACTION_SETTINGS))
    } catch (_: SecurityException) {
        startActivity(Intent(ACTION_SETTINGS))
    }

    private fun openAppSettings() =
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private companion object {
        val GESTURES = Dispatchers.Default.limitedParallelism(1)

        /** Page « Écran de verrouillage » des Paramètres. Android la propose sans la documenter. */
        const val ACTION_LOCK_SCREEN_SETTINGS = "android.settings.LOCK_SCREEN_SETTINGS"

        /** Avant Android 13, les notifications sont autorisées d'office et ne se demandent pas. */
        val NOTIFICATIONS_ON_REQUEST = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        /** Personne ne répond aussi vite à une question posée à l'écran. */
        val SILENT_REFUSAL: Duration = Duration.ofMillis(400)

        val MAX_AGE: Duration = Duration.ofSeconds(30)
        val RENDER_PERIOD: Duration = Duration.ofSeconds(5)
    }
}
