package fr.tramreims

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.os.bundleOf
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.live.LiveService
import fr.tramreims.model.PassageStatus
import fr.tramreims.refresh.BootReceiver
import fr.tramreims.refresh.WidgetAlarm
import fr.tramreims.widget.TramWidget
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Alarme du widget, suivi en direct et redémarrage du téléphone, avec l'application réelle. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestTramApp::class, qualifiers = "fr")
class BackgroundTest {
    private val app = ApplicationProvider.getApplicationContext<TestTramApp>()
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val widgets = AppWidgetManager.getInstance(app)
    private val provider = ComponentName(app, TramWidget::class.java)
    private val board get() = app.repository.state.value.board

    @Before
    fun prepare() {
        shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)
        screen(on = true)
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
    }

    private fun screen(on: Boolean) = shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(on)

    /** Emplacement du widget, tel que l'annonce l'application qui l'héberge. */
    private fun placeWidget(category: Int) = widgets.updateAppWidgetOptions(
        WIDGET_ID, bundleOf(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY to category),
    )

    private fun unlock() = shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)

    private fun installWidget() {
        shadowOf(widgets).addInstalledProvider(AppWidgetProviderInfo().also { it.provider = provider })
        shadowOf(widgets).setAllowedToBindAppWidgets(true)
        assertTrue(widgets.bindAppWidgetIdIfAllowed(WIDGET_ID, provider))
        assertTrue(TramWidget.isInstalled(app))
    }

    private fun send(intent: Intent) {
        app.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (!condition()) {
            assertTrue("Toujours en attente : $what", System.nanoTime() < limit)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    @Test
    fun `l'ajout du widget charge les horaires et programme la minute suivante`() {
        installWidget()
        send(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(WIDGET_ID)))
        waitFor("horaires") { board?.realtimeAvailable == true && !app.repository.state.value.refreshing }

        val alarm = alarms.peekNextScheduledAlarm()!!
        assertEquals("ne réveille jamais le téléphone", AlarmManager.ELAPSED_REALTIME, alarm.getType())
        val delay = alarm.triggerAtMs - SystemClock.elapsedRealtime()
        assertTrue("dans $delay ms", delay in 1..65_000)
    }

    @Test
    fun `écran éteint, l'alarme n'utilise pas le réseau`() {
        installWidget()
        app.source.online = true
        screen(on = false)
        send(Intent(app, WidgetAlarm::class.java))
        waitFor("fin de l'affichage") { app.repository.state.value.issue != null }
        assertEquals(0, app.source.realtimeRequests)
        assertNotNull("la chaîne continue", alarms.peekNextScheduledAlarm())
    }

    @Test
    fun `téléphone déverrouillé, un widget d'écran de verrouillage n'utilise pas le réseau`() {
        installWidget()
        placeWidget(AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD)
        unlock()
        assertFalse(TramWidget.mayBeVisible(app))
        send(Intent(app, WidgetAlarm::class.java))
        waitFor("fin de l'affichage") { app.repository.state.value.issue != null }
        assertEquals(0, app.source.realtimeRequests)
        assertNotNull("la chaîne continue", alarms.peekNextScheduledAlarm())
    }

    @Test
    fun `téléphone déverrouillé, un widget d'écran d'accueil reste à jour`() {
        installWidget()
        placeWidget(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        unlock()
        send(Intent(app, WidgetAlarm::class.java))
        waitFor("temps réel") { board?.realtimeAvailable == true }
        assertEquals(1, app.source.realtimeRequests)
    }

    @Test
    fun `sans widget, rien n'est programmé`() {
        send(Intent(app, WidgetAlarm::class.java))
        assertNull(alarms.peekNextScheduledAlarm())
        assertEquals(0, app.source.realtimeRequests)
    }

    @Test
    fun `retirer le dernier widget arrête les actualisations`() {
        installWidget()
        send(Intent(app, WidgetAlarm::class.java))
        assertNotNull(alarms.peekNextScheduledAlarm())
        send(Intent(AppWidgetManager.ACTION_APPWIDGET_DISABLED).setComponent(provider))
        assertNull(alarms.peekNextScheduledAlarm())
    }

    @Test
    fun `le bouton du widget actualise une fois puis s'arrête`() {
        val service = service(LiveService.refreshIntent(app))
        val shadow = shadowOf(service.get())
        assertNotNull("premier plan obligatoire", shadow.lastForegroundNotification)
        waitFor("arrêt du service") { shadow.isStoppedBySelf }
        assertEquals(1, app.source.realtimeRequests)
        assertEquals(PassageStatus.REALTIME, board!!.nextPassage!!.status)
        assertFalse(LiveService.isTracking)
        service.destroy()
    }

    @Test
    fun `le suivi en direct reste actif et affiche les passages`() {
        app.settings.live = true
        val service = service(Intent(app, LiveService::class.java))
        val shadow = shadowOf(service.get())
        assertEquals(
            "position accessible : le service la déclare",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            service.get().foregroundServiceType,
        )
        waitFor("notification complète") {
            val shown = shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).allNotifications.singleOrNull()
            shown?.extras?.getString(Notification.EXTRA_TEMPLATE) == Notification.MetricStyle::class.java.name
        }
        assertFalse(shadow.isStoppedBySelf)
        assertTrue(LiveService.isTracking)

        service.withIntent(LiveService.stopIntent(app)).startCommand(0, 2)
        assertTrue(shadow.isStoppedBySelf)
        assertFalse("ne redémarrera pas", app.settings.live)
        service.destroy()
        assertFalse(LiveService.isTracking)
    }

    @Test
    fun `sans autorisation de position, le suivi fonctionne avec le dernier arrêt`() {
        shadowOf(app).denyPermissions(ACCESS_COARSE_LOCATION)
        app.settings.live = true
        val service = service(Intent(app, LiveService::class.java))
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, service.get().foregroundServiceType)
        service.destroy()
    }

    @Test
    fun `au redémarrage, ne relance que ce que l'utilisateur a activé`() {
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(shadowOf(app).nextStartedService)

        app.settings.live = true
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(LiveService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }

    @Test
    fun `un refus d'Android de lancer le suivi ne fait pas planter l'application`() {
        app.settings.live = true
        val refusing = object : ContextWrapper(app) {
            override fun startForegroundService(service: Intent?): ComponentName = throw IllegalStateException("refus")
        }
        LiveService.start(refusing)
        BootReceiver().onReceive(refusing, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTrue("le réglage est conservé", app.settings.live)
    }

    private fun service(intent: Intent): ServiceController<LiveService> =
        Robolectric.buildService(LiveService::class.java, intent).create().startCommand(0, 1)

    private companion object {
        const val WIDGET_ID = 7
    }
}
