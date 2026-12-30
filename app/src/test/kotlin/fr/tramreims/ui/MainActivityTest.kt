package fr.tramreims.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.TestTramApp
import fr.tramreims.live.LiveService
import fr.tramreims.model.TramStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Parcours complet : l'application réelle est ouverte et alimentée par des données simulées. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestTramApp::class, qualifiers = "fr-w448dp-h2000dp-xhdpi")
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<TestTramApp>()

    @Test
    fun `à l'ouverture, télécharge puis affiche les prochains trams`() {
        compose.waitUntilExactlyOneExists(hasText("Temps réel", substring = true), TIMEOUT)
        compose.onNodeWithText("Danton-Rauseo").assertExists()
        compose.onNodeWithText("Neufchâtel").assertExists()
        compose.onNodeWithText("Gare Champagne TGV").assertExists()
        compose.onNodeWithText("retard de 1 min").assertExists()
    }

    @Test
    fun `choisir un arrêt l'affiche et le retient`() {
        compose.waitUntilExactlyOneExists(hasText("Temps réel", substring = true), TIMEOUT)
        compose.onNodeWithText("Gare TGV").performClick()
        compose.waitUntilExactlyOneExists(hasText("Gare Champagne TGV"), TIMEOUT)
        assertEquals(TramStop.GARE_CHAMPAGNE_TGV, app.settings.stop)
        assertFalse(app.settings.automatic)
    }

    @Test
    fun `activer puis couper le suivi en direct`() {
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS)
        compose.onNode(isToggleable()).performClick()
        compose.waitForIdle()
        assertTrue(app.settings.live)
        assertEquals(LiveService::class.java.name, shadowOf(app).nextStartedService.component!!.className)

        compose.onNode(isToggleable()).performClick()
        compose.waitForIdle()
        assertFalse(app.settings.live)
        assertEquals(LiveService::class.java.name, shadowOf(app).nextStoppedService.component!!.className)
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
