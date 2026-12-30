package fr.tramreims.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import fr.tramreims.Samples
import fr.tramreims.engine.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Chaque écran, sur un petit téléphone ou avec de grands caractères, dans les deux langues. */
class ReadabilityTest : ScreenTest() {
    @Test
    @Config(qualifiers = "fr-w320dp-h2400dp-xhdpi")
    fun `écran étroit`() = checkEveryScreen(fontScale = 1f)

    @Test
    @Config(qualifiers = "fr-w360dp-h2400dp-xhdpi", fontScale = 1.3f)
    fun `grands caractères`() = checkEveryScreen(fontScale = 1.3f)

    @Test
    @Config(fontScale = 2f)
    fun `plus grands caractères`() = checkEveryScreen(fontScale = 2f)

    @Test
    @Config(qualifiers = "en-w360dp-h2400dp-xhdpi", fontScale = 1.3f)
    fun `grands caractères, en anglais`() = checkEveryScreen(
        fontScale = 1.3f,
        texts = Texts("Stops", "Settings", "About", "Privacy policy", "Back", "Customise", "All directions", "Done"),
    )

    private class Texts(
        val stops: String = "Arrêts",
        val settings: String = "Réglages",
        val about: String = "À propos",
        val privacy: String = "Politique de confidentialité",
        val back: String = "Retour",
        val edit: String = "Personnaliser",
        val directions: String = "Toutes les directions",
        val done: String = "Terminé",
    )

    private fun checkEveryScreen(fontScale: Float, texts: Texts = Texts()) {
        show(Samples.noFavorite.copy(timetableFailed = true), fontScale = fontScale)
        assertReadable("première ouverture, hors connexion")
        state = Samples.noFavorite.copy(timetable = network)
        assertReadable("première ouverture")

        state = incident
        phone = PhoneState(Access(), live = true, suggestWidget = true)
        assertReadable("passages")
        button(texts.directions).performClick()
        assertReadable("directions")
        button(texts.done).performClick()

        val danton = Samples.dantonFavorite
        phone = phone.copy(around = Around.Found(GeoPoint(danton.latitude, danton.longitude, 2000.0)))
        tab(texts.stops)
        assertReadable("arrêts")
        field().performTextInput("danton")
        button("Danton-Rauseo").performClick()
        assertReadable("arrêt")
        press(texts.edit)
        assertReadable("favori")

        tab(texts.settings)
        assertReadable("réglages")
        button("Widget").performClick()
        assertReadable("widget")
        press(texts.back)
        button(texts.about).performScrollTo().performClick()
        assertReadable("à propos")
        button(texts.privacy).performScrollTo().performClick()
        assertReadable("politique de confidentialité")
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
}
