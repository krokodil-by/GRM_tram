package fr.tramreims.refresh

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import fr.tramreims.live.LiveService
import fr.tramreims.tramApp

/** Relance le suivi en direct après un redémarrage ou une mise à jour, s'il était activé. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val expected = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!expected || !context.tramApp.settings.live) return
        try {
            LiveService.start(context)
        } catch (e: IllegalStateException) {
            // Téléphone très lent à démarrer : Android n'autorise plus la relance. L'ouverture de l'application s'en charge.
            Log.w("TramReims", "Suivi en direct non relancé : ${e.message}")
        }
    }
}
