package fr.tramreims.data

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.Samples
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.HiddenDestination
import fr.tramreims.model.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Relit tout depuis le stockage, comme après un redémarrage du téléphone. */
    private fun reload() = Settings(context)

    private val opera = Favorite(
        stationId = "103100",
        stationName = "Opéra-Cathédrale",
        latitude = 49.2538,
        longitude = 4.0317,
        customName = "Travail « centre »",
        lineIds = setOf("TRAM", "C"),
        hidden = setOf(HiddenDestination("TRAM", "Léon Blum"), HiddenDestination("C", "Dépôt")),
    )

    /** Réglages laissés par une version antérieure à la 2.0. */
    private fun stored(edit: SharedPreferences.Editor.() -> Unit) =
        context.getSharedPreferences("reglages", Context.MODE_PRIVATE).edit(action = edit)

    @Test
    fun `une nouvelle installation commence sans aucun arrêt`() {
        val settings = reload()
        assertEquals(emptyList<Favorite>(), settings.favorites)
        assertNull(settings.displayed)
        assertNull(settings.chosen)
        assertFalse(settings.widgetDeclined)
        assertTrue(settings.automatic)
        assertFalse(settings.live)
        assertEquals(Display(rows = null, second = true, theme = Theme.SYSTEM), settings.display)
    }

    @Test
    fun `tous les choix sont conservés`() {
        val everyLine = Favorite("2", "Gare Centre", 49.259, 4.0245)
        reload().apply {
            favorites = listOf(opera, everyLine)
            automatic = false
            chosen = everyLine
            display = Display(rows = 3, second = false, theme = Theme.DARK)
            live = true
        }
        val settings = reload()
        assertEquals(listOf(opera, everyLine), settings.favorites)
        assertEquals(everyLine, settings.displayed)
        assertFalse(settings.automatic)
        assertEquals(Display(rows = 3, second = false, theme = Theme.DARK), settings.display)
        assertTrue(settings.live)
    }

    @Test
    fun `une installation 1_0 jamais modifiée garde ses deux favoris`() {
        stored { putLong("horaires_verifies", 1_798_000_000_000) }
        assertEquals(listOf("Danton-Rauseo", "Gare Champagne TGV"), reload().favorites.map { it.name })
        assertEquals("208401", reload().displayed?.stationId)
        assertEquals("une seule fois", listOf(opera), reload().run { favorites = listOf(opera); reload().favorites })
    }

    @Test
    fun `une installation 1_0 garde les favoris choisis, même tous supprimés`() {
        stored { putString("favoris", "[]") }
        assertEquals(emptyList<Favorite>(), reload().favorites)
    }

    @Test
    fun `des favoris tous supprimés ne reviennent pas`() {
        reload().favorites = emptyList()
        assertEquals(emptyList<Favorite>(), reload().favorites)
        assertNull(reload().displayed)
    }

    @Test
    fun `un favori choisi puis supprimé laisse la place au premier`() {
        reload().apply {
            favorites = listOf(opera, Samples.dantonFavorite)
            chosen = Samples.dantonFavorite
            favorites = listOf(opera)
        }
        assertEquals(opera, reload().displayed)
    }

    @Test
    fun `un enregistrement illisible n'empêche pas l'ouverture`() {
        stored { putString("favoris", "[{") }
        assertEquals(emptyList<Favorite>(), reload().favorites)
    }
}
