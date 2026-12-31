package fr.tramreims.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import fr.tramreims.engine.GeoPoint
import java.io.File
import org.junit.Test
import org.robolectric.annotation.Config

/** Images des écrans, à regarder après une modification : app/build/apercus/ecran_*.png */
@Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
class PreviewTest : ScreenTest() {
    @Test
    fun `première ouverture`() = preview("bienvenue", Samples.noFavorite.copy(timetable = network))

    @Test
    fun `première ouverture, hors connexion`() =
        preview("hors_connexion", Samples.noFavorite.copy(timetableFailed = true))

    @Test
    fun passages() = preview("passages", incident, PhoneState(granted))

    @Test
    fun `passages détaillés`() = preview("passages_detailles", incident, PhoneState(Access())) {
        compose.onNode(hasText("Neufchâtel") and hasText("14:41 · supprimé", substring = true)).performClick()
    }

    @Test
    fun `pôle d'échanges`() = preview("passages_pole", Samples.hub.copy(timetable = network))

    @Test
    fun `invitation à poser le widget`() = preview("passages_invitation", everyday, PhoneState(granted, suggestWidget = true))

    @Test
    @Config(fontScale = 2f)
    fun `très grands caractères`() = preview("passages_grands", incident, fontScale = 2f)

    @Test
    fun `noms longs`() = preview("passages_longs", Samples.longNames.copy(timetable = network))

    @Test
    fun `aucun passage`() = preview(
        "passages_aucun",
        everyday.copy(board = everyday.board!!.copy(directions = emptyList())),
    )

    @Test
    fun `temps réel indisponible`() = preview("passages_theoriques", Samples.theoretical.copy(timetable = network))

    @Test
    fun arrêts() = preview(
        "arrets",
        everyday,
        PhoneState(granted, around = Around.Found(GeoPoint(49.2703, 4.0219, 15.0))),
    ) { tab("Arrêts") }

    @Test
    fun `arrêts, avant la recherche`() = preview("arrets_tous", everyday) { tab("Arrêts") }

    @Test
    fun `un arrêt`() = preview("arret", everyday.copy(others = mapOf("151784" to Samples.hub.board!!))) {
        compose.onNode(hasText("Gare Champagne TGV") and hasText("Saint-Remi")).performClick()
    }

    @Test
    fun `directions d'un arrêt`() = preview("directions", incident) {
        button("Toutes les directions").performClick()
        toggle("Neufchâtel").performClick()
    }

    @Test
    fun `toutes les directions`() = preview("directions_toutes", incident) {
        button("Toutes les directions").performClick()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun `directions, petit écran et grands caractères`() = preview("directions_petit", incident) {
        button("All directions").performClick()
    }

    @Test
    fun `une seule direction`() = preview("direction_unique", oneDirection)

    @Test
    fun `un favori`() = preview("favori", everyday) {
        tab("Arrêts")
        field().performTextInput("danton")
        button("Danton-Rauseo").performClick()
        press("Personnaliser")
        toggle("Neufchâtel").performClick()
    }

    @Test
    fun réglages() = preview("reglages", everyday, PhoneState(granted.copy(preciseLocation = false))) { tab("Réglages") }

    @Test
    @Config(qualifiers = "fr-w448dp-h1500dp-xhdpi")
    fun widget() = preview("widget", oneDirection) {
        tab("Réglages")
        button("Widget").performClick()
    }

    @Test
    fun `à propos`() = preview("a_propos", everyday) {
        tab("Réglages")
        button("À propos").performScrollTo().performClick()
    }

    @Test
    fun confidentialité() = preview("confidentialite", everyday) {
        tab("Réglages")
        button("À propos").performScrollTo().performClick()
        button("Politique de confidentialité").performClick()
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun `en anglais, sur un téléphone courant`() = preview("anglais", incident)

    @Test
    @Config(qualifiers = "fr-w841dp-h700dp-xhdpi")
    fun `téléphone déplié`() = preview("deplie", incident)

    private fun preview(
        name: String,
        state: TramState,
        phone: PhoneState = PhoneState(granted),
        fontScale: Float = 1f,
        navigate: () -> Unit = {},
    ) {
        show(state, phone, fontScale)
        navigate()
        for (theme in listOf("clair", "sombre")) {
            night = theme == "sombre"
            compose.waitForIdle()
            save("${name}_$theme")
        }
    }

    private fun save(name: String) {
        val image = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        // Un panneau est une fenêtre à part, posée sur l'écran.
        val panels = compose.onAllNodes(isDialog())
        repeat(panels.fetchSemanticsNodes().size) {
            val panel = panels[it].captureToImage().asAndroidBitmap()
            Canvas(image).drawBitmap(panel.copy(Bitmap.Config.ARGB_8888, false), 0f, (image.height - panel.height).toFloat(), null)
        }
        val file = File("build/apercus/ecran_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
