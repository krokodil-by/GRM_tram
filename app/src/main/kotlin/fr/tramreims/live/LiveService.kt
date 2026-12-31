package fr.tramreims.live

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import fr.tramreims.tramApp
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Suivi en direct (facultatif) et actualisation ponctuelle demandée depuis le widget.
 *
 * Une application de widget n'est pas prévenue de l'allumage de l'écran et perd l'accès au réseau
 * et à la position quand le téléphone est en veille prolongée. Un service de premier plan lève ces
 * limites, au prix d'une notification permanente : il n'est donc actif en continu que si
 * l'utilisateur l'a demandé. Écran éteint, il ne fait rien.
 */
class LiveService : Service() {
    private val app by lazy { tramApp }
    private val scope = MainScope()
    private val notification by lazy { LiveNotification(this) }

    private var manualRefresh: Job? = null
    private var tracking: Job? = null
    private var updates: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = followScreen()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.settings.live = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_REFRESH && manualRefresh?.isActive != true) {
            manualRefresh = scope.launch { refresh() }.also { job ->
                job.invokeOnCompletion { stopIfIdle() }
            }
        }
        if (app.settings.live) startTracking()
        stopIfIdle()
        return if (app.settings.live) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        if (tracking != null) unregisterReceiver(screenReceiver)
        isTracking = false
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Renvoie faux si Android refuse le premier plan. Le widget reste alors tenu à jour par
     * l'alarme ordinaire, jusqu'à la prochaine action de l'utilisateur.
     */
    private fun enterForeground(): Boolean {
        val content = notification.build(currentContent())
        val followsPosition = app.settings.automatic && app.location.isPermitted
        return try {
            try {
                val type = if (followsPosition) SPECIAL_USE or LOCATION else SPECIAL_USE
                ServiceCompat.startForeground(this, LiveNotification.ID, content, type)
            } catch (_: SecurityException) {
                // Après un redémarrage, la position est réservée aux applications autorisées en
                // permanence ; le suivi continue avec le dernier arrêt connu.
                ServiceCompat.startForeground(this, LiveNotification.ID, content, SPECIAL_USE)
            }
            true
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Suivi en direct refusé par le système : ${e.message}")
            false
        }
    }

    private fun startTracking() {
        if (tracking != null) return
        isTracking = true
        val events = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, events, ContextCompat.RECEIVER_NOT_EXPORTED)
        tracking = scope.launch {
            app.repository.state.collect { notification.show(currentContent()) }
        }
        followScreen()
    }

    /** Actualise tant que l'écran est allumé ; écran éteint, un dernier affichage puis plus rien. */
    private fun followScreen() {
        updates?.cancel()
        updates = scope.launch {
            withContext(Dispatchers.Default) { app.repository.render() }
            notification.show(currentContent())
            while (app.isScreenOn) {
                val maxAge = app.realtimeMaxAge(live = true)
                refresh(maxAge)
                delay(app.repository.timeToNextUpdate(maxAge).toMillis())
            }
        }
    }

    private suspend fun refresh(maxAge: Duration = Duration.ZERO) =
        withContext(Dispatchers.Default) { app.repository.refresh(maxAge) }

    private fun currentContent() = LiveNotification.Content.of(
        context = this,
        state = app.repository.state.value,
        now = Instant.now(),
        screenOn = app.isScreenOn,
        locked = app.isLocked,
    )

    private fun stopIfIdle() {
        if (!app.settings.live && manualRefresh?.isActive != true) stopSelf()
    }

    @SuppressLint("InlinedApi") // ServiceCompat écarte les types que le téléphone ne connaît pas.
    companion object {
        private const val TAG = "TramReims"
        private const val ACTION_REFRESH = "fr.tramreims.ACTUALISER"
        private const val ACTION_STOP = "fr.tramreims.ARRETER"
        private const val SPECIAL_USE = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        private const val LOCATION = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION

        /** Vrai tant que le service entretient lui-même le widget et la notification. */
        @Volatile
        var isTracking = false
            private set

        /**
         * Android refuse le lancement quand l'application n'est plus au premier plan : écran verrouillé
         * pendant l'ouverture, téléphone lent à démarrer. La prochaine ouverture relancera le suivi.
         */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, LiveService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Suivi en direct non lancé : ${e.message}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveService::class.java))
        }

        fun refreshIntent(context: Context): Intent =
            Intent(context, LiveService::class.java).setAction(ACTION_REFRESH)

        fun stopIntent(context: Context): Intent =
            Intent(context, LiveService::class.java).setAction(ACTION_STOP)
    }
}
