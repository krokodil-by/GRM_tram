package fr.tramreims.ui

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import fr.tramreims.model.DestinationPassages
import fr.tramreims.model.PassageStatus.CANCELLED
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.TramStop
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w448dp-h2000dp-xhdpi", application = Application::class)
class MainScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = ArrayList<String>()
    private val actions = object : MainActions {
        override fun refresh() { calls += "actualiser" }
        override fun chooseStop(stop: TramStop?) { calls += "arrêt ${stop?.name ?: "auto"}" }
        override fun setLive(enabled: Boolean) { calls += "direct $enabled" }
        override fun addWidget(): Boolean { calls += "widget"; return false }
        override fun allowLocation() { calls += "position" }
        override fun allowPreciseLocation() { calls += "position exacte" }
        override fun allowBackgroundLocation() { calls += "position permanente" }
        override fun allowNotifications() { calls += "notifications" }
        override fun openLocationSettings() { calls += "réglages" }
    }

    private val granted = Access(location = true, notifications = true)

    private fun show(state: TramState, access: Access = granted, live: Boolean = false, night: Boolean = false) {
        compose.setContent {
            val context = LocalContext.current
            val configuration = Configuration(LocalConfiguration.current).apply {
                uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalContext provides context.createConfigurationContext(configuration),
            ) {
                TramTheme { MainScreen(state, access, live, actions) }
            }
        }
    }

    @Test
    fun `détaille les passages et distingue temps réel et théorique`() {
        show(Samples.danton)
        compose.onNodeWithText("Danton-Rauseo").assertExists()
        compose.onNodeWithText("Temps réel · 14:31").assertExists()
        compose.onNodeWithText("retard de 2 min", substring = true).assertExists()
        compose.onNodeWithText("théorique", substring = true).assertExists()
    }

    @Test
    fun `annonce que le temps réel est indisponible`() {
        show(Samples.theoretical)
        compose.onNodeWithText("Horaires théoriques · temps réel indisponible").assertExists()
        compose.onAllNodesWithText("à l'heure", substring = true).assertCountIsZero()
    }

    @Test
    fun `change d'arrêt et de mode`() {
        show(Samples.danton)
        compose.onNodeWithText("Auto").assertIsSelected()
        compose.onNodeWithText("Gare TGV").performClick()
        compose.onNodeWithText("Auto").performClick()
        compose.onNodeWithContentDescription("Actualiser").performClick()
        assertEquals(listOf("arrêt GARE_CHAMPAGNE_TGV", "arrêt auto", "actualiser"), calls)
    }

    @Test
    fun `sans position, explique et propose de l'autoriser`() {
        show(Samples.danton, access = Access())
        compose.onNodeWithText("Autoriser la position").performClick()
        assertEquals(listOf("position"), calls)
    }

    @Test
    fun `localisation du téléphone désactivée - ouvre les réglages`() {
        show(Samples.danton, access = granted.copy(locationEnabled = false))
        compose.onNodeWithText("Ouvrir les réglages").performClick()
        assertEquals(listOf("réglages"), calls)
    }

    @Test
    fun `le suivi en direct est facultatif et désactivé par défaut`() {
        show(Samples.danton)
        compose.onNode(isToggleable()).assertIsOff().performClick()
        assertEquals(listOf("direct true"), calls)
    }

    @Test
    fun `lanceur incompatible - indique l'ajout manuel du widget`() {
        show(Samples.danton)
        compose.onNodeWithText("Ajouter à l'écran d'accueil").performClick()
        compose.onNodeWithText("Ce lanceur ne permet pas l'ajout direct", substring = true).assertExists()
    }

    @Test
    fun `premier lancement hors connexion`() {
        show(Samples.noTimetable)
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "fr-w448dp-h1500dp-xhdpi")
    fun `aperçu clair`() = preview("clair", withIncident(), granted, night = false)

    @Test
    @Config(qualifiers = "fr-w448dp-h1500dp-xhdpi")
    fun `aperçu sombre`() = preview("sombre", Samples.gareTgv, Access(), night = true)

    /** Un retard, une suppression et un passage théorique. */
    private fun withIncident(): TramState {
        val board = Samples.danton.board!!
        val (north, south) = board.destinations
        val changed = DestinationPassages(
            north.destination,
            listOf(
                north.passages[0],
                Samples.passage(north.destination, 9, CANCELLED),
                Samples.passage(north.destination, 17, delay = -1),
                Samples.passage(north.destination, 25, SCHEDULED),
            ),
        )
        return Samples.danton.copy(board = board.copy(destinations = listOf(changed, south)))
    }

    private fun preview(name: String, state: TramState, access: Access, night: Boolean) {
        show(state, access, live = night, night = night)
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File("build/apercus/ecran_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountIsZero() =
        assertEquals(0, fetchSemanticsNodes().size)
}
