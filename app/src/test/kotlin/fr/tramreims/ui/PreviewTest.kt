package fr.tramreims.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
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
    fun `première ouverture, sombre et hors connexion`() =
        preview("bienvenue_sombre", Samples.noTimetable.copy(favorites = emptyList(), favorite = null), night = true)

    @Test
    fun passages() = preview("passages_clair", incident, PhoneState(granted))

    @Test
    fun `passages détaillés, sombre`() = preview("passages_sombre", incident, PhoneState(Access()), night = true) {
        compose.onNode(hasText("Neufchâtel") and hasText("14:41 · supprimé", substring = true)).performClick()
    }

    @Test
    fun `pôle d'échanges`() = preview("passages_pole", Samples.hub.copy(timetable = network))

    @Test
    fun `invitation à poser le widget`() = preview("passages_invitation", everyday, PhoneState(granted, suggestWidget = true))

    @Test
    fun `temps réel indisponible`() = preview("passages_theoriques", Samples.theoretical.copy(timetable = network))

    @Test
    fun arrêts() = preview(
        "arrets",
        everyday,
        PhoneState(granted, around = Around.Found(GeoPoint(49.2703, 4.0219, 15.0))),
    ) { tab("Arrêts") }

    @Test
    fun `arrêts, avant la recherche, sombre`() = preview("arrets_sombre", everyday, night = true) { tab("Arrêts") }

    @Test
    fun `un arrêt`() = preview("arret", everyday.copy(others = mapOf("151784" to Samples.hub.board!!))) {
        compose.onNode(hasText("Gare Champagne TGV") and hasText("Saint-Remi")).performClick()
    }

    @Test
    fun `un favori`() = preview("favori", everyday, night = true) {
        tab("Arrêts")
        field().performTextInput("danton")
        button("Danton-Rauseo").performClick()
        press("Personnaliser")
        toggle("Gare Champagne TGV").performClick()
    }

    @Test
    fun réglages() = preview("reglages", everyday, PhoneState(granted.copy(preciseLocation = false))) { tab("Réglages") }

    @Test
    @Config(qualifiers = "fr-w448dp-h1500dp-xhdpi")
    fun widget() = preview("widget", everyday) {
        tab("Réglages")
        button("Widget").performClick()
    }

    @Test
    fun `à propos`() = preview("a_propos", everyday, night = true) {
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
        night: Boolean = false,
        navigate: () -> Unit = {},
    ) {
        show(state, phone, night)
        navigate()
        compose.waitForIdle()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File("build/apercus/ecran_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
