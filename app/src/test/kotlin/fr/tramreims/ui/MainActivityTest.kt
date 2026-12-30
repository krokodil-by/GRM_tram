package fr.tramreims.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.UiModeManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.TestTramApp
import fr.tramreims.live.LiveService
import fr.tramreims.model.Theme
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
@Config(application = TestTramApp::class, qualifiers = "fr-w448dp-h2400dp-xhdpi")
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<TestTramApp>()

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun waitForRealtime() =
        compose.waitUntilExactlyOneExists(hasText("Temps réel", substring = true), TIMEOUT)

    @Test
    fun `à l'ouverture, télécharge puis affiche les prochains passages`() {
        waitForRealtime()
        compose.onNodeWithText("Neufchâtel").assertExists()
        compose.onNodeWithText("retard de 1 min").assertExists()
    }

    @Test
    fun `choisir un favori l'affiche et le retient`() {
        waitForRealtime()
        compose.onNode(hasText("Gare Champagne TGV") and isSelectable()).performClick()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.favorite?.name == "Gare Champagne TGV" }
        assertEquals("Gare Champagne TGV", app.settings.displayed?.name)
        assertFalse(app.settings.automatic)
    }

    @Test
    fun `ajouter un arrêt trouvé par son nom, sans rien recompiler`() {
        waitForRealtime()
        button("Ajouter un arrêt").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("hop")
        button("Hôpital Debré").performClick()
        button("Ajouter aux favoris").performClick()
        compose.waitUntil(TIMEOUT) { app.settings.favorites.size == 3 }

        compose.onNode(hasText("Hôpital Debré") and isSelectable()).performClick()
        compose.waitUntil(TIMEOUT) { app.repository.state.value.favorite?.name == "Hôpital Debré" }
        assertEquals(
            setOf("Neufchâtel", "Gare Champagne TGV"),
            app.repository.state.value.board!!.directions.map { it.direction.destination }.toSet(),
        )
    }

    @Test
    fun `le thème choisi est confié à Android, qui le retient`() {
        compose.onNodeWithContentDescription("Réglages").performClick()
        compose.onNode(hasText("Sombre") and isSelectable()).performClick()
        compose.waitUntil(TIMEOUT) { app.settings.display.theme == Theme.DARK }
        assertEquals(
            UiModeManager.MODE_NIGHT_YES,
            shadowOf(app.getSystemService(UiModeManager::class.java)).applicationNightMode,
        )
    }

    @Test
    fun `activer puis couper le suivi en direct`() {
        shadowOf(app).grantPermissions(POST_NOTIFICATIONS)
        compose.onNodeWithContentDescription("Réglages").performClick()
        val switch = compose.onNode(hasText("Activer le suivi") and isToggleable())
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
