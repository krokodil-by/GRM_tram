package fr.tramreims.refresh

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import fr.tramreims.TramApp
import fr.tramreims.live.LiveService
import fr.tramreims.tramApp
import fr.tramreims.widget.TramWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tient le widget à jour sans service permanent.
 *
 * L'alarme utilisée ne réveille jamais le téléphone. Écran éteint, elle attend ; Android la remet
 * dès que l'écran s'allume, puis environ chaque minute tant qu'il le reste. Le système garde le
 * dernier mot sur le moment exact, notamment en veille prolongée : pour un suivi plus soutenu,
 * l'utilisateur peut activer le suivi en direct ([LiveService]).
 */
class WidgetAlarm : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) = run(this, context)

    companion object {
        private const val MINUTE_MILLIS = 60_000L

        /**
         * L'alarme vise l'instant qui précède le changement de minute : elle est ainsi remise en
         * même temps que l'horloge du système, sans réveil supplémentaire.
         */
        private const val LEAD_MILLIS = 500L
        private const val MIN_DELAY_MILLIS = 5_000L
        private const val BROADCAST_LIMIT_MILLIS = 8_000L

        /** Le temps qu'un déverrouillage par empreinte ou par visage aboutisse. */
        private const val UNLOCK_DELAY_MILLIS = 1_500L

        /** Actualise le widget pendant que [receiver] traite une diffusion du système. */
        fun run(receiver: BroadcastReceiver, context: Context) {
            val app = context.tramApp
            if (!TramWidget.isInstalled(app)) return
            // Programmée en premier : la chaîne continue même si l'actualisation échoue.
            schedule(app)
            val pending = receiver.goAsync()
            val work = app.scope.launch { update(app) }
            app.scope.launch {
                // Android sanctionne une diffusion traitée trop longtemps. Un premier chargement
                // plus lent se termine donc en dehors, tant que le système laisse l'application active.
                withTimeoutOrNull(BROADCAST_LIMIT_MILLIS) { work.join() }
                pending.finish()
            }
        }

        fun cancel(context: Context) =
            context.getSystemService(AlarmManager::class.java).cancel(operation(context))

        private suspend fun update(app: TramApp) {
            // Sans réseau d'abord. Écran éteint, on s'en tient là : les minutes ont laissé place aux
            // heures de passage. Le suivi en direct, lui, s'occupe déjà du reste.
            app.repository.render()
            if (!app.isScreenOn || LiveService.isTracking) return
            // Un écran allumé juste pour déverrouiller le téléphone ne coûte rien sur le forfait.
            if (app.isMetered) delay(UNLOCK_DELAY_MILLIS)
            if (app.isScreenOn && TramWidget.mayBeVisible(app)) {
                app.repository.refresh(app.realtimeMaxAge(live = false))
            }
        }

        private fun schedule(context: Context) {
            var delay = MINUTE_MILLIS - System.currentTimeMillis() % MINUTE_MILLIS - LEAD_MILLIS
            if (delay < MIN_DELAY_MILLIS) delay += MINUTE_MILLIS
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + delay,
                operation(context),
            )
        }

        private fun operation(context: Context) = PendingIntent.getBroadcast(
            context, 0, Intent(context, WidgetAlarm::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
