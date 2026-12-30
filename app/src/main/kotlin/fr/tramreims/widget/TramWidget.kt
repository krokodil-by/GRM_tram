package fr.tramreims.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
import android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import fr.tramreims.data.TramState
import fr.tramreims.live.LiveService
import fr.tramreims.refresh.TimetableJob
import fr.tramreims.refresh.WidgetAlarm
import fr.tramreims.tramApp
import fr.tramreims.ui.MainActivity
import java.time.Instant

/** Widget des prochains trams, pour l'écran d'accueil comme pour l'écran de verrouillage. */
class TramWidget : AppWidgetProvider() {

    /** Appelé par Android à l'ajout du widget, au démarrage du téléphone et après une mise à jour. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        TimetableJob.schedule(context)
        WidgetAlarm.run(this, context)
    }

    override fun onDisabled(context: Context) = WidgetAlarm.cancel(context)

    companion object {
        fun isInstalled(context: Context): Boolean =
            AppWidgetManager.getInstance(context).getAppWidgetIds(provider(context)).isNotEmpty()

        fun draw(context: Context, state: TramState) {
            if (!isInstalled(context)) return
            val views = renderer(context).render(state, Instant.now(), countdown = context.tramApp.isScreenOn)
            AppWidgetManager.getInstance(context).updateAppWidget(provider(context), views)
        }

        /** Propose au lanceur d'ajouter le widget. Renvoie faux s'il ne prend pas en charge ce geste. */
        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(provider(context), null, null)
        }

        /**
         * Montre de vrais horaires dans les sélecteurs de widgets du lanceur et de l'écran de
         * verrouillage. Android limite ces publications : une seule suffit.
         */
        fun publishPreview(context: Context, state: TramState) {
            if (state.board?.destinations.isNullOrEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            if (manager.getWidgetPreview(provider(context), null, WIDGET_CATEGORY_KEYGUARD) != null) return
            manager.setWidgetPreview(
                provider(context),
                WIDGET_CATEGORY_HOME_SCREEN or WIDGET_CATEGORY_KEYGUARD,
                renderer(context).render(state, Instant.now(), countdown = true),
            )
        }

        private fun provider(context: Context) = ComponentName(context, TramWidget::class.java)

        private fun renderer(context: Context) = WidgetRenderer(
            context = context,
            onOpen = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            ),
            // Un service de premier plan ponctuel : c'est le seul moyen d'accéder au réseau et à la
            // position quand le téléphone est verrouillé et en veille prolongée.
            onRefresh = PendingIntent.getForegroundService(
                context, 0, LiveService.refreshIntent(context), PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    }
}
