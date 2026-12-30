package fr.tramreims.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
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

    @Test
    fun `réglages de départ`() {
        val settings = reload()
        assertEquals(Favorite.DEFAULTS, settings.favorites)
        assertEquals(Favorite.DEFAULTS.first(), settings.displayed)
        assertNull(settings.chosen)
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
    fun `des favoris tous supprimés ne reviennent pas`() {
        reload().favorites = emptyList()
        assertEquals(emptyList<Favorite>(), reload().favorites)
        assertNull(reload().displayed)
    }

    @Test
    fun `un favori choisi puis supprimé laisse la place au premier`() {
        reload().apply {
            favorites = listOf(opera, Favorite.DEFAULTS[0])
            chosen = Favorite.DEFAULTS[0]
            favorites = listOf(opera)
        }
        assertEquals(opera, reload().displayed)
    }

    @Test
    fun `un enregistrement illisible rend les favoris de départ`() {
        context.getSharedPreferences("reglages", Context.MODE_PRIVATE).edit { putString("favoris", "[{") }
        assertEquals(Favorite.DEFAULTS, reload().favorites)
    }
}
