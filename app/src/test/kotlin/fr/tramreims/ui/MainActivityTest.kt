package fr.tramreims.ui

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.UiModeManager
import android.content.res.Configuration
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.NewTramApp
import fr.tramreims.TestTramApp
import fr.tramreims.live.LiveService
import fr.tramreims.model.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
@Config(application = TestTramApp::class, qualifiers = "fr-w448dp-h2400dp-xhdpi")
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<TestTramApp>()

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and !isSelectable())
    private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable()).performClick()
    private fun waitForRealtime() =
        compose.waitUntilExactlyOneExists(hasText("Temps réel", substring = true), TIMEOUT)

    @Test
    fun `à l'ouverture, télécharge puis affiche les prochains passages de tous les favoris`() {
        waitForRealtime()
        compose.onNode(hasText("Neufchâtel") and hasText("retard de 1 min", substring = true)).assertExists()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.others.size == 1 }
    }

    @Test
    @Config(application = NewTramApp::class)
    fun `première ouverture - trouver un arrêt, l'ajouter, voir ses passages`() {
        compose.onNodeWithText("Le prochain tram ou bus, d'un coup d'œil").assertExists()
        assertNull(app.settings.displayed)
        button("Rechercher un arrêt").performClick()
        compose.waitUntilExactlyOneExists(hasText("Hôpital Debré"), TIMEOUT)
        compose.onNode(hasSetTextAction()).performTextInput("danton")
        button("Danton-Rauseo").performClick()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.boardOf("208401") != null }
        compose.onNodeWithContentDescription("Favori").performClick()
        compose.waitUntil(TIMEOUT) { app.settings.favorites.size == 1 }

        tab("Passages")
        waitForRealtime()
        compose.onNode(hasText("Neufchâtel") and hasText("retard de 1 min", substring = true)).assertExists()
    }

    @Test
    fun `changer de thème ne remet pas de voile sous les boutons d'Android`() {
        val window = compose.activity.window
        assertFalse(window.isNavigationBarContrastEnforced)
        for (night in listOf(Configuration.UI_MODE_NIGHT_YES, Configuration.UI_MODE_NIGHT_NO)) {
            val change = Configuration(compose.activity.resources.configuration).apply { uiMode = night }
            compose.runOnUiThread {
                compose.activity.onConfigurationChanged(change)
                window.decorView.dispatchConfigurationChanged(change)
            }
            assertFalse(window.isNavigationBarContrastEnforced)
        }
    }

    @Test
    fun `épingler un favori l'affiche et le retient`() {
        waitForRealtime()
        button("Choix automatique").performClick()
        compose.onNode(hasText("Gare Champagne TGV") and hasAnyAncestor(isPopup())).performClick()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.favorite?.name == "Gare Champagne TGV" }
        assertEquals("Gare Champagne TGV", app.settings.displayed?.name)
        assertFalse(app.settings.automatic)
        compose.onNodeWithText("Arrêt épinglé").assertExists()
    }

    @Test
    fun `ajouter un arrêt trouvé par son nom, sans rien recompiler`() {
        waitForRealtime()
        tab("Arrêts")
        compose.onNode(hasSetTextAction()).performTextInput("hop")
        compose.onNodeWithContentDescription("Favori").performClick()
        compose.waitUntil(TIMEOUT) { app.settings.favorites.size == 3 }
        button("Hôpital Debré").performClick()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.boardOf(app.settings.favorites.last().stationId) != null }
        assertEquals(
            setOf("Neufchâtel", "Gare Champagne TGV"),
            app.repository.state.value.boardOf(app.settings.favorites.last().stationId)!!
                .directions.map { it.direction.destination }.toSet(),
        )
    }

    @Test
    fun `chercher autour de soi demande d'abord l'autorisation`() {
        waitForRealtime()
        tab("Arrêts")
        button("Arrêts autour de moi").performClick()
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).lastRequestedPermission
        assertTrue(ACCESS_COARSE_LOCATION in asked.requestedPermissions)
    }

    @Test
    fun `position introuvable - le dit et permet de réessayer`() {
        shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)
        compose.activityRule.scenario.recreate()
        waitForRealtime()
        tab("Arrêts")
        button("Arrêts autour de moi").performClick()
        compose.waitUntilExactlyOneExists(hasText("Toucher pour", substring = true), TIMEOUT)
    }

    @Test
    fun `le thème choisi est confié à Android, qui le retient`() {
        tab("Réglages")
        compose.onNode(hasText("Sombre") and isToggleable()).performClick()
        compose.waitUntil(TIMEOUT) { app.settings.display.theme == Theme.DARK }
        assertEquals(
            UiModeManager.MODE_NIGHT_YES,
            shadowOf(app.getSystemService(UiModeManager::class.java)).applicationNightMode,
        )
    }

    @Test
    fun `l'invitation à poser le widget ne revient pas après un refus`() {
        waitForRealtime()
        button("Plus tard").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(app.settings.widgetDeclined)
        compose.activityRule.scenario.recreate()
        waitForRealtime()
        compose.onNodeWithText("Ajouter le widget").assertDoesNotExist()
    }

    @Test
    fun `activer puis couper le suivi en direct`() {
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS)
        tab("Réglages")
        val switch = compose.onNode(hasText("Suivi en direct") and isToggleable())
        switch.performClick()
        compose.waitForIdle()
        assertTrue(app.settings.live)
        assertEquals(LiveService::class.java.name, shadowOf(app).nextStartedService.component!!.className)

        switch.performClick()
        compose.waitForIdle()
        assertFalse(app.settings.live)
        assertEquals(LiveService::class.java.name, shadowOf(app).nextStoppedService.component!!.className)
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
