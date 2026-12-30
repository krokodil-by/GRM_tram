package fr.tramreims.ui

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import fr.tramreims.FakeGtfs
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.PassageStatus.CANCELLED
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.Theme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w448dp-h2400dp-xhdpi", application = Application::class)
class MainScreenTest {
    @get:Rule
    val compose = createComposeRule()

    /** État affiché ; les gestes le modifient comme le ferait l'application. */
    private var state by mutableStateOf(TramState())
    private var live by mutableStateOf(false)
    private val calls = ArrayList<String>()

    private val actions = object : MainActions {
        override fun refresh() { calls += "actualiser" }
        override fun choose(favorite: Favorite?) { calls += "arrêt ${favorite?.name ?: "auto"}" }
        override fun save(favorite: Favorite) {
            calls += "enregistrer ${favorite.name}"
            val others = state.favorites.filter { it.stationId != favorite.stationId }
            state = state.copy(favorites = others + favorite)
        }
        override fun delete(favorite: Favorite) {
            calls += "supprimer ${favorite.name}"
            state = state.copy(favorites = state.favorites.filter { it.stationId != favorite.stationId })
        }
        override fun setDisplay(display: Display) { state = state.copy(display = display) }
        override fun updateTimetable() { calls += "horaires" }
        override fun setLive(enabled: Boolean) { live = enabled }
        override fun addWidget(): Boolean { calls += "widget"; return false }
        override fun allowLocation() { calls += "position" }
        override fun allowPreciseLocation() { calls += "position exacte" }
        override fun allowBackgroundLocation() { calls += "position permanente" }
        override fun allowNotifications() { calls += "notifications" }
        override fun openLocationSettings() { calls += "réglages" }
        override fun openLockScreenSettings() { calls += "écran de verrouillage" }
    }

    private val granted = Access(location = true, preciseLocation = true, notifications = true)
    private val network = FakeGtfs.timetable(
        FakeGtfs.north("N1", "14:16"),
        FakeGtfs.south("S1", "14:29"),
        FakeGtfs.debre("D1", "14:29"),
        FakeGtfs.bus("B1", "14:40"),
    )

    private fun show(state: TramState, access: Access = granted, night: Boolean = false, fontScale: Float = 1f) {
        this.state = state
        compose.setContent {
            val context = LocalContext.current
            val configuration = Configuration(LocalConfiguration.current).apply {
                uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalConfiguration provides configuration,
                LocalContext provides context.createConfigurationContext(configuration),
            ) {
                TramTheme { MainScreen(this.state, access, live, actions) }
            }
        }
    }

    private fun chip(text: String) = compose.onNode(hasText(text) and isSelectable())
    private fun field() = compose.onNode(hasSetTextAction())
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun open(description: String) = compose.onNodeWithContentDescription(description).performClick()

    /** Case à cocher ou interrupteur portant ce texte. */
    private fun toggle(text: String) =
        compose.onNode(isToggleable() and (hasText(text) or hasAnyDescendant(hasText(text))))

    private fun line(spoken: String) = SemanticsMatcher("ligne $spoken") { node ->
        node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
            .orEmpty().contains(spoken)
    }

    // --- Accueil ---

    @Test
    fun `détaille les passages et distingue temps réel et théorique`() {
        show(Samples.danton)
        compose.onNode(hasText("Danton-Rauseo") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
        compose.onNodeWithText("Temps réel · 14:31").assertExists()
        compose.onNodeWithText("retard de 2 min", substring = true).assertExists()
        compose.onNodeWithText("théorique", substring = true).assertExists()
    }

    @Test
    fun `annonce que le temps réel est indisponible`() {
        show(Samples.theoretical)
        compose.onNodeWithText("Horaires théoriques · temps réel indisponible").assertExists()
        compose.onAllNodesWithText("à l'heure", substring = true).assertCountEquals(0)
    }

    @Test
    fun `change de favori et de mode`() {
        show(Samples.danton)
        chip("Auto").assertIsSelected().performClick()
        chip("Gare Champagne TGV").performClick()
        open("Actualiser")
        assertEquals(listOf("arrêt auto", "arrêt Gare Champagne TGV", "actualiser"), calls)
    }

    @Test
    fun `sans position, explique et propose de l'autoriser`() {
        show(Samples.danton, access = Access())
        button("Autoriser la position").performClick()
        assertEquals(listOf("position"), calls)
    }

    @Test
    fun `localisation du téléphone désactivée - ouvre les réglages`() {
        show(Samples.danton, access = granted.copy(locationEnabled = false))
        button("Ouvrir les réglages").performClick()
        assertEquals(listOf("réglages"), calls)
    }

    @Test
    fun `favoris voisins - propose la position exacte, jamais pour des favoris éloignés`() {
        val danton = Favorite.DEFAULTS[0]
        val neighbour = danton.copy(stationId = "2", stationName = "Voisin", latitude = danton.latitude + 0.004)
        show(Samples.danton, access = granted.copy(preciseLocation = false))
        compose.onAllNodesWithText("Utiliser la position exacte").assertCountEquals(0)

        state = Samples.danton.copy(favorites = listOf(danton, neighbour))
        button("Utiliser la position exacte").performClick()
        assertEquals(listOf("position exacte"), calls)
    }

    @Test
    fun `un seul favori ou un choix manuel ne demande aucune position`() {
        show(Samples.danton.copy(favorites = Favorite.DEFAULTS.take(1)), access = Access())
        compose.onAllNodesWithText("Autoriser la position").assertCountEquals(0)
        state = Samples.gareTgv
        compose.onAllNodesWithText("Autoriser la position").assertCountEquals(0)
    }

    @Test
    fun `premier lancement hors connexion, puis sans favori`() {
        show(Samples.noTimetable)
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertExists()
        state = Samples.noFavorite
        compose.onNodeWithText("Aucun arrêt favori", substring = true).assertExists()
        compose.onNodeWithText("Ajouter un arrêt").assertExists()
    }

    // --- Favoris ---

    @Test
    fun `chercher un arrêt, choisir ses lignes, le renommer et l'ajouter`() {
        show(Samples.danton.copy(timetable = network))
        button("Ajouter un arrêt").performClick()
        compose.onNodeWithText("Neufchâtel").assertExists()
        field().performTextInput("debre")
        compose.onAllNodesWithText("Neufchâtel").assertCountEquals(0)
        compose.onNode(line("Bus 21"), useUnmergedTree = true).assertExists()
        button("Hôpital Debré").performClick()

        // Le tram dessert deux destinations ici, le bus une seule : elle se choisit avec sa ligne.
        toggle("Gare Champagne TGV").assertIsOn().performClick()
        toggle("C.C. Cormontreuil").assertIsOn().performClick()
        field().performTextReplacement("Hôpital")
        assertEquals("rien n'est enregistré avant la validation", emptyList<String>(), calls)
        button("Ajouter aux favoris").performClick()

        val added = state.favorites.last()
        assertEquals("Hôpital", added.name)
        assertEquals(
            listOf("TRAM Neufchâtel"),
            network.station(added.stationId)!!.directions.filter(added::shows).map { "${it.line.name} ${it.destination}" },
        )
        compose.onNodeWithText("Temps réel · 14:31").assertExists()
    }

    @Test
    fun `modifier un favori s'applique aussitôt, sans jamais tout masquer`() {
        show(Samples.danton.copy(timetable = network))
        button("Modifier ce favori").performClick()
        toggle("Hôpital Debré").assertIsOn().performClick()
        toggle("Hôpital Debré").assertIsOff()
        toggle("Gare Champagne TGV").performClick()
        toggle("Neufchâtel").assertIsOn().assertIsNotEnabled()
        toggle("Hôpital Debré").assertIsEnabled()
        val favorite = state.favorites.single { it.stationId == FakeGtfs.DANTON }
        assertEquals(setOf("Hôpital Debré", "Gare Champagne TGV"), favorite.hidden.map { it.destination }.toSet())

        field().assertTextContains("Danton-Rauseo")
        field().performTextReplacement("Maison")
        assertEquals("enregistrer Maison", calls.last())
        field().performTextClearance()
        assertEquals("le nom officiel revient", "enregistrer Danton-Rauseo", calls.last())
    }

    @Test
    fun `supprimer un favori ramène à l'écran précédent`() {
        show(Samples.danton.copy(timetable = network))
        open("Réglages")
        button("Gare Champagne TGV").performClick()
        button("Supprimer ce favori").performClick()
        assertEquals(listOf("supprimer Gare Champagne TGV"), calls)
        compose.onNodeWithText("Arrêts favoris").assertExists()
        assertEquals(listOf("Danton-Rauseo"), state.favorites.map { it.name })
    }

    @Test
    fun `une recherche sans résultat le dit, et la flèche ramène à l'accueil`() {
        show(Samples.danton.copy(timetable = network))
        button("Ajouter un arrêt").performClick()
        field().performTextInput("montparnasse")
        compose.onNodeWithText("Aucun arrêt ne correspond.").assertExists()
        open("Effacer")
        compose.onNodeWithText("Hôpital Debré").assertExists()
        open("Retour")
        compose.onNodeWithText("Temps réel · 14:31").assertExists()
    }

    @Test
    fun `rechercher avant le premier téléchargement explique ce qui manque`() {
        show(Samples.noTimetable)
        button("Ajouter un arrêt").performClick()
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertExists()
    }

    // --- Réglages ---

    @Test
    fun `règle le nombre de passages, le passage suivant et le thème`() {
        show(Samples.danton)
        open("Réglages")
        chip("3").performClick()
        toggle("Passage suivant").assertIsOn().performClick()
        chip("Sombre").performClick()
        assertEquals(Display(rows = 3, second = false, theme = Theme.DARK), state.display)
        chip("3").assertIsSelected()
        chip("Sombre").assertIsSelected()
    }

    @Test
    fun `le suivi en direct est facultatif et désactivé par défaut`() {
        show(Samples.danton, access = granted.copy(notifications = false))
        open("Réglages")
        toggle("Activer le suivi").assertIsOff().performClick()
        toggle("Activer le suivi").assertIsOn()
        button("Autoriser les notifications").performScrollTo().performClick()
        assertEquals(listOf("notifications"), calls)
    }

    @Test
    fun `explique comment ajouter le widget, à l'accueil et à l'écran de verrouillage`() {
        show(Samples.danton)
        open("Réglages")
        button("Ajouter à l'écran d'accueil").performClick()
        compose.onNodeWithText("Ce lanceur ne permet pas l'ajout direct", substring = true).assertExists()
        compose.onNodeWithText("« Widgets sur l'écran de verrouillage »", substring = true).assertExists()
        button("Ouvrir ces réglages").performClick()
        assertEquals(listOf("widget", "écran de verrouillage"), calls)
    }

    @Test
    fun `décrit les données et permet de les vérifier`() {
        show(Samples.danton.copy(timetable = network, timetableCheckedAt = Samples.now, timetableFailed = true))
        open("Réglages")
        compose.onNodeWithText("2 lignes et 4 arrêts. Horaires valables jusqu'au 31 mars 2027.").assertExists()
        compose.onNodeWithText("Dernière vérification : 12 janvier à 14:32", substring = true).assertExists()
        compose.onNodeWithText("La dernière tentative a échoué", substring = true).assertExists()
        button("Vérifier maintenant").performClick()
        assertEquals(listOf("horaires"), calls)
    }

    // --- Lisibilité sur un petit écran ou avec de grands caractères ---

    @Test
    @Config(qualifiers = "fr-w320dp-h2400dp-xhdpi")
    fun `tout reste lisible sur un écran étroit`() = checkEveryScreen(fontScale = 1f)

    @Test
    @Config(qualifiers = "fr-w360dp-h2400dp-xhdpi")
    fun `tout reste lisible avec de grands caractères`() = checkEveryScreen(fontScale = 1.3f)

    @Test
    fun `tout reste lisible avec les plus grands caractères`() = checkEveryScreen(fontScale = 2f)

    private fun checkEveryScreen(fontScale: Float) {
        show(withIncident().copy(timetable = network, timetableCheckedAt = Samples.now), Access(), fontScale = fontScale)
        assertReadable("accueil")
        open("Réglages")
        assertReadable("réglages")
        button("Gare Champagne TGV").performClick()
        assertReadable("favori")
        open("Retour")
        button("Ajouter un arrêt").performScrollTo().performClick()
        assertReadable("recherche")
    }

    /** Aucun texte rogné, aucun mot coupé en deux. */
    private fun assertReadable(screen: String) {
        compose.waitForIdle()
        val layoutOf = SemanticsActions.GetTextLayoutResult
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(layoutOf), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(screen, nodes.isNotEmpty())
        nodes.forEach { node ->
            val layout = ArrayList<TextLayoutResult>().also { node.config[layoutOf].action!!(it) }.single()
            val text = layout.layoutInput.text.text
            assertFalse("$screen, texte rogné : $text", layout.multiParagraph.didExceedMaxLines || layout.didOverflowHeight)
            for (line in 0 until layout.lineCount - 1) {
                val last = text[layout.getLineEnd(line) - 1]
                assertTrue("$screen, mot coupé : $text", last.isWhitespace() || last in "-–—/.")
            }
        }
    }

    // --- Aperçus : build/apercus/ecran_*.png ---

    @Test
    @Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
    fun `aperçu de l'accueil`() = preview("accueil_clair", withIncident())

    @Test
    @Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
    fun `aperçu de l'accueil, sombre et sans position`() =
        preview("accueil_sombre", Samples.hub, Access(), night = true)

    @Test
    @Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
    fun `aperçu de la recherche`() = preview("recherche", Samples.danton.copy(timetable = network)) {
        button("Ajouter un arrêt").performClick()
    }

    @Test
    @Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
    fun `aperçu d'un favori`() = preview("favori", Samples.danton.copy(timetable = network), night = true) {
        button("Ajouter un arrêt").performClick()
        button("Hôpital Debré").performClick()
        toggle("Gare Champagne TGV").performClick()
    }

    @Test
    @Config(qualifiers = "fr-w448dp-h2200dp-xhdpi")
    fun `aperçu des réglages`() = preview(
        "reglages",
        Samples.danton.copy(timetable = network, timetableCheckedAt = Samples.now),
        granted.copy(preciseLocation = false),
    ) { open("Réglages") }

    /** Un retard, une suppression et un passage théorique. */
    private fun withIncident(): TramState {
        val board = Samples.danton.board!!
        val north: Direction = Samples.neufchatel
        val changed = DirectionPassages(
            north,
            listOf(
                Samples.passage(north, 4),
                Samples.passage(north, 9, CANCELLED),
                Samples.passage(north, 17, delay = -1),
                Samples.passage(north, 25, SCHEDULED),
            ),
        )
        return Samples.danton.copy(board = board.copy(directions = listOf(changed, board.directions[1])))
    }

    private fun preview(
        name: String,
        state: TramState,
        access: Access = granted,
        night: Boolean = false,
        navigate: () -> Unit = {},
    ) {
        show(state, access, night)
        navigate()
        compose.waitForIdle()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File("build/apercus/ecran_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
