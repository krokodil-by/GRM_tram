package fr.tramreims.ui

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.FakeGtfs
import fr.tramreims.R
import fr.tramreims.Samples
import fr.tramreims.engine.GeoPoint
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Display
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.PassageStatus.REALTIME
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.Theme
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenTest : ScreenTest() {
    private fun line(spoken: String) = SemanticsMatcher("ligne $spoken") { node ->
        node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }.orEmpty().contains(spoken)
    }

    private fun title(text: String) =
        compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun menu(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isPopup()))

    // --- Première ouverture ---

    @Test
    fun `première ouverture - chercher autour de soi ou par le nom`() {
        show(Samples.noFavorite.copy(timetable = network))
        title("Le prochain tram ou bus, d'un coup d'œil").assertExists()
        button("Arrêts autour de moi").performClick()
        assertEquals(listOf("autour"), calls)
        compose.onNodeWithText("Hôpital Debré").assertExists()

        tab("Passages")
        button("Rechercher un arrêt").performClick()
        field().assertIsFocused()
    }

    @Test
    fun `première ouverture hors connexion - explique ce qui manque et permet de réessayer`() {
        show(Samples.noFavorite.copy(timetableFailed = true))
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertExists()
        button("Réessayer").performClick()
        tab("Arrêts")
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertExists()
        button("Réessayer").performClick()
        assertEquals(listOf("actualiser", "actualiser"), calls)
    }

    @Test
    fun `première ouverture - la recherche patiente jusqu'à la fin du téléchargement`() {
        show(Samples.noFavorite)
        compose.onNodeWithText("Horaires indisponibles", substring = true).assertDoesNotExist()
        button("Rechercher un arrêt").performClick()
        compose.onNodeWithText("Chargement des horaires…").assertExists()
        compose.onNodeWithText("Aucun arrêt favori", substring = true).assertDoesNotExist()

        state = state.copy(refreshing = true, updatingTimetable = true, timetableFailed = true)
        compose.onNodeWithText("Chargement des horaires…").assertExists()

        state = Samples.noFavorite.copy(timetable = network)
        title("Les 4 arrêts").assertExists()
    }

    // --- Passages ---

    @Test
    fun `résume les passages, puis les détaille d'un toucher`() {
        show(everyday)
        title("Danton-Rauseo").assertExists()
        compose.onNodeWithText("Temps réel · 14:31").assertExists()
        compose.onNodeWithText("14:39 · retard de 2 min").assertExists()
        compose.onNodeWithText("puis 19 min (théorique)").assertExists()
        compose.onNodeWithText("14:51").assertDoesNotExist()

        compose.onNode(hasText("Gare Champagne TGV") and hasText("14:39 · retard de 2 min")).performClick()
        compose.onNodeWithText("14:51", substring = true).assertExists()
        compose.onNodeWithText("puis 19 min (théorique)").assertDoesNotExist()
    }

    @Test
    fun `une seule mention quand les passages suivants sont tous théoriques`() {
        val north = Samples.neufchatel
        fun board(second: PassageStatus) = everyday.board!!.copy(
            directions = listOf(
                DirectionPassages(
                    north,
                    listOf(Samples.passage(north, 4), Samples.passage(north, 17, second), Samples.passage(north, 25, SCHEDULED)),
                ),
            ),
        )
        show(everyday.copy(board = board(SCHEDULED)))
        compose.onNodeWithText("puis 17 min, 25 min (théoriques)").assertExists()
        state = everyday.copy(board = board(REALTIME))
        compose.onNodeWithText("puis 17 min, 25 min (théorique)").assertExists()
    }

    @Test
    fun `une suppression proche est signalée sans rien toucher`() {
        show(incident)
        compose.onNodeWithText("14:41 · supprimé", substring = true).assertExists()
    }

    @Test
    fun `annonce une seule fois que le temps réel est indisponible`() {
        show(Samples.theoretical.copy(timetable = network))
        compose.onNodeWithText("Horaires théoriques · temps réel indisponible").assertExists()
        compose.onAllNodesWithText("à l'heure", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("(théorique)", substring = true).assertCountEquals(0)
    }

    @Test
    fun `choisit l'arrêt affiché, ici comme dans le widget`() {
        show(everyday)
        compose.onNode(hasText("Arrêt le plus proche")).performClick()
        menu("Gare Champagne TGV").performClick()
        compose.onNode(hasText("Arrêt le plus proche")).performClick()
        menu("Arrêt le plus proche").performClick()
        press("Actualiser")
        assertEquals(listOf("arrêt Gare Champagne TGV", "arrêt auto", "actualiser"), calls)
    }

    @Test
    fun `montre aussi les autres favoris, et les ouvre`() {
        show(everyday)
        title("Autres favoris").assertExists()
        compose.onNode(hasText("Gare Champagne TGV") and hasText("Neufchâtel")).performScrollTo().performClick()
        title("Gare Champagne TGV").assertExists()
        compose.onNodeWithText("Gare de Champagne-Ardenne TGV").assertExists()
        press("Retour")
        title("Danton-Rauseo").assertExists()
    }

    @Test
    fun `sans position, explique et propose de l'autoriser`() {
        show(everyday, PhoneState(Access()))
        button("Autoriser la position").performClick()
        assertEquals(listOf("position"), calls)
    }

    @Test
    fun `localisation du téléphone désactivée - ouvre les réglages`() {
        show(everyday, PhoneState(granted.copy(locationEnabled = false)))
        button("Ouvrir les réglages").performClick()
        assertEquals(listOf("réglages"), calls)
    }

    @Test
    fun `favoris voisins - propose la position exacte, jamais pour des favoris éloignés`() {
        val danton = Samples.dantonFavorite
        val neighbour = danton.copy(stationId = "2", stationName = "Voisin", latitude = danton.latitude + 0.004)
        show(everyday, PhoneState(granted.copy(preciseLocation = false)))
        compose.onAllNodesWithText("Utiliser la position exacte").assertCountEquals(0)

        state = everyday.copy(favorites = listOf(danton, neighbour))
        button("Utiliser la position exacte").performClick()
        assertEquals(listOf("position exacte"), calls)
    }

    @Test
    fun `la position en permanence n'est proposée que là où l'application peut la demander`() {
        show(everyday)
        tab("Réglages")
        compose.onNodeWithText("Téléphone verrouillé").assertDoesNotExist()
        button("Autoriser en permanence").performClick()
        assertEquals(listOf("position permanente"), calls)

        phone = PhoneState(granted.copy(backgroundLocationOffered = false))
        compose.onNodeWithText("Autoriser en permanence").assertDoesNotExist()
        compose.onNodeWithText("Téléphone verrouillé").assertExists()
    }

    @Test
    fun `un seul favori ou un arrêt épinglé ne demande aucune position`() {
        show(everyday.copy(favorites = Samples.favorites.take(1)), PhoneState(Access()))
        compose.onAllNodesWithText("Autoriser la position").assertCountEquals(0)
        compose.onAllNodesWithText("Choix automatique").assertCountEquals(0)
        state = Samples.gareTgv
        compose.onAllNodesWithText("Autoriser la position").assertCountEquals(0)
        compose.onNodeWithText("Arrêt épinglé").assertExists()
    }

    @Test
    fun `invite à poser le widget, une fois`() {
        show(everyday, PhoneState(granted, suggestWidget = true))
        button("Ajouter le widget").performClick()
        title("Widget").assertExists()
        press("Retour")
        button("Plus tard").performClick()
        compose.onAllNodesWithText("Ajouter le widget").assertCountEquals(0)
    }

    // --- Arrêts et favoris ---

    @Test
    fun `trouver un arrêt par son nom, le consulter puis l'ajouter`() {
        show(everyday)
        tab("Arrêts")
        title("Les 4 arrêts").assertExists()
        field().performTextInput("debre")
        compose.onAllNodesWithText("Neufchâtel").assertCountEquals(0)
        compose.onNode(line("Bus 21"), useUnmergedTree = true).assertExists()
        button("Hôpital Debré").performClick()
        title("Hôpital Debré").assertExists()

        press("Favori")
        assertEquals("Hôpital Debré", state.favorites.last().name)
        button("Personnaliser").performClick()
        title("Lignes et destinations").assertExists()
        press("Retour")
        press("Retour")
        field().assertTextContains("debre")
    }

    @Test
    fun `retirer un favori se rattrape, à sa place`() {
        show(everyday)
        tab("Arrêts")
        compose.onAllNodes(hasContentDescription("Favori")).assertCountEquals(4)
        field().performTextInput("danton")
        press("Favori")
        assertEquals(listOf("Gare Champagne TGV"), state.favorites.map { it.name })
        button("Annuler").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Danton-Rauseo", "Gare Champagne TGV"), state.favorites.map { it.name })
    }

    @Test
    fun `une recherche sans résultat le dit`() {
        show(everyday)
        tab("Arrêts")
        field().performTextInput("montparnasse")
        compose.onNodeWithText("Aucun arrêt ne correspond.").assertExists()
        press("Effacer")
        compose.onNodeWithText("Hôpital Debré").assertExists()
    }

    @Test
    fun `arrêts alentour - du plus proche au plus éloigné`() {
        show(everyday)
        tab("Arrêts")
        button("Arrêts autour de moi").performClick()
        assertEquals(listOf("autour"), calls)

        phone = phone.copy(around = Around.Searching)
        compose.onNodeWithText("Recherche de la position…").assertExists()

        val danton = Samples.dantonFavorite
        phone = phone.copy(around = Around.Found(GeoPoint(danton.latitude, danton.longitude + 0.001, 20.0)))
        compose.onNode(hasText("Danton-Rauseo") and hasText("70 m")).assertExists()
        compose.onAllNodesWithText("Position approximative").assertCountEquals(0)

        phone = PhoneState(granted.copy(preciseLocation = false), around = Around.Found(GeoPoint(danton.latitude, danton.longitude, 2000.0)))
        button("Position approximative").performClick()

        phone = phone.copy(around = Around.Found(GeoPoint(48.85, 2.35, 20.0)))
        compose.onNodeWithText("Aucun arrêt du réseau à moins de 10 km").assertExists()

        phone = PhoneState(granted.copy(locationEnabled = false), around = Around.NotFound)
        button("Arrêts autour de moi").performClick()
        assertEquals(listOf("autour", "position exacte", "réglages"), calls)
    }

    @Test
    fun `personnaliser un favori s'applique aussitôt, sans jamais tout masquer`() {
        show(everyday)
        tab("Arrêts")
        field().performTextInput("danton")
        button("Danton-Rauseo").performClick()
        press("Personnaliser")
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

        button("Retirer des favoris").performClick()
        title("Danton-Rauseo").assertExists()
        assertEquals(listOf("Gare Champagne TGV"), state.favorites.map { it.name })
    }

    @Test
    fun `un arrêt à plusieurs lignes - les choisir une à une`() {
        show(everyday)
        tab("Arrêts")
        button("Hôpital Debré").performClick()
        press("Favori")
        press("Personnaliser")
        // Le tram dessert deux destinations ici, le bus une seule : elle se choisit avec sa ligne.
        toggle("Gare Champagne TGV").assertIsOn().performClick()
        toggle("C.C. Cormontreuil").assertIsOn().performClick()
        val added = state.favorites.last()
        assertEquals(
            listOf("TRAM Neufchâtel"),
            network.station(added.stationId)!!.directions.filter(added::shows).map { "${it.line.name} ${it.destination}" },
        )
    }

    // --- Réglages ---

    @Test
    fun `règle le contenu du widget`() {
        show(everyday)
        tab("Réglages")
        button("Widget").performClick()
        toggle("3").assertIsOff().performClick()
        toggle("Passage suivant").assertIsOn().performClick()
        assertEquals(Display(rows = 3, second = false), state.display)
        toggle("3").assertIsOn()
    }

    @Test
    fun `le thème vaut pour l'application et le widget`() {
        show(everyday)
        tab("Réglages")
        toggle("Sombre").performClick()
        assertEquals(Theme.DARK, state.display.theme)
        toggle("Sombre").assertIsOn()
        toggle("Clair").assertIsOff()
    }

    @Test
    fun `le suivi en direct est facultatif et désactivé par défaut`() {
        show(everyday, PhoneState(granted.copy(notifications = false)))
        tab("Réglages")
        toggle("Suivi en direct").assertIsOff().performClick()
        toggle("Suivi en direct").assertIsOn()
        button("Autoriser les notifications").performScrollTo().performClick()
        assertEquals(listOf("notifications"), calls)
    }

    @Test
    fun `explique comment ajouter le widget à l'écran d'accueil`() {
        show(everyday)
        tab("Réglages")
        button("Widget").performClick()
        button("Ajouter à l'écran d'accueil").performClick()
        compose.onNodeWithText("Ce lanceur ne permet pas l'ajout direct", substring = true).assertExists()
        assertEquals(listOf("widget"), calls)
    }

    @Test
    fun `décrit les données et permet de les vérifier`() {
        show(everyday.copy(timetableFailed = true))
        tab("Réglages")
        compose.onNodeWithText("2 lignes · 4 arrêts").assertExists()
        compose.onNodeWithText("Valables jusqu'au 31 mars 2027").assertExists()
        compose.onNodeWithText("La dernière tentative a échoué", substring = true).assertExists()
        button("Vérifier maintenant").performClick()
        assertEquals(listOf("horaires"), calls)
        state = everyday
        compose.onNodeWithText("Dernière vérification : 12 janvier 2027 à 14:32", substring = true).assertExists()
    }

    @Test
    fun `à propos - indépendance, sources et licences`() {
        show(everyday)
        tab("Réglages")
        button("À propos").performClick()
        compose.onNodeWithText("Elle ne représente aucun organisme public.", substring = true).assertExists()
        button("Horaires et temps réel").performClick()
        assertTrue(calls.single().startsWith("https://transport.data.gouv.fr/datasets/"))
        compose.onAllNodesWithText("Contact").assertCountEquals(0)
        button("Politique de confidentialité").performClick()
        compose.onNodeWithText("Elle ne leur envoie ni identifiant, ni arrêt, ni position.", substring = true).assertExists()
        press("Retour")
        button("Composants intégrés").performClick()
        compose.onNodeWithText("SIL OPEN FONT LICENSE", substring = true).assertExists()
        compose.onNodeWithText("Apache License", substring = true).assertExists()
    }

    /** Google Play affiche la page web ; elle ne doit rien dire d'autre que l'application. */
    @Test
    fun `la politique de confidentialité publiée est celle de l'application`() {
        val published = File("../docs/confidentialite.md").readLines()
        for (language in listOf("fr", "en")) {
            val configuration = Configuration().apply { setLocale(Locale.forLanguageTag(language)) }
            val resources = ApplicationProvider.getApplicationContext<Application>().createConfigurationContext(configuration).resources
            val text = resources.openRawResource(R.raw.privacy).bufferedReader().readLines().filter { it.isNotBlank() }
            assertEquals(emptyList<String>(), text.filter { it.replace("# ", "## ") !in published })
        }
    }

    // --- Navigation ---

    @Test
    fun `les onglets restent accessibles, et Retour ramène aux passages`() {
        show(everyday)
        compose.onNode(hasText("Passages") and isSelectable()).assertIsSelected()
        tab("Réglages")
        button("Widget").performClick()
        compose.onNode(hasText("Réglages") and isSelectable()).assertIsSelected()
        tab("Réglages")
        title("Réglages").assertExists()
        tab("Passages")
        title("Danton-Rauseo").assertExists()
    }
}
