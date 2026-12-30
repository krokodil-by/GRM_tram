package fr.tramreims

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import fr.tramreims.data.HttpClient
import fr.tramreims.data.OfficialTransitSource
import fr.tramreims.data.Settings
import fr.tramreims.data.TimetableStore
import fr.tramreims.data.TramRepository
import fr.tramreims.engine.RefreshPolicy
import fr.tramreims.location.LocationReader
import fr.tramreims.widget.TramWidget
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Assemble les composants de l'application, partagés par le widget, le service et l'écran principal. */
class TramApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { Settings(this) }
    val location by lazy { LocationReader(this) }
    val repository by lazy {
        TramRepository(
            settings = settings,
            store = TimetableStore(filesDir),
            source = OfficialTransitSource(HttpClient(userAgent = "TramReims (Android)")),
            locate = location::read,
            cacheDirectory = cacheDir,
            onState = { TramWidget.draw(this, it) },
        )
    }

    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    val isScreenOn: Boolean get() = power.isInteractive
    val isLocked: Boolean get() = keyguard.isKeyguardLocked

    fun realtimeMaxAge(live: Boolean): Duration = RefreshPolicy.maxAge(
        locked = isLocked,
        live = live,
        nextPassage = repository.state.value.board?.nextPassage?.expected,
        now = Instant.now(),
    )
}

val Context.tramApp: TramApp get() = applicationContext as TramApp
