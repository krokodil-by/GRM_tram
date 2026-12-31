package fr.tramreims

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.gtfs.LineColors
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lisibilité de la palette, en clair et en sombre, pour les écrans comme pour le widget. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PaletteTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `les textes se lisent sur leur fond`() = check(
        4.5,
        "text" to "page", "text" to "card",
        "text_secondary" to "page", "text_secondary" to "card", "text_secondary" to "field",
        "on_header" to "header", "on_live" to "live", "on_soft" to "soft",
        "error" to "page", "error" to "card",
    )

    @Test
    fun `les symboles, les plaques et les contours se distinguent de leur fond`() = check(
        3.0,
        "live" to "card", "live" to "page", "scheduled" to "card", "scheduled" to "page",
        "on_header_accent" to "header", "on_header_button" to "header_button", "accent" to "card",
    )

    private fun check(minimum: Double, vararg pairs: Pair<String, String>) {
        for (theme in listOf("light", "dark")) for ((front, back) in pairs) {
            val contrast = LineColors.contrast(color("${front}_$theme"), color("${back}_$theme"))
            assertTrue("$front sur $back, $theme : $contrast", contrast >= minimum)
        }
    }

    private fun color(name: String): Int =
        context.getColor(context.resources.getIdentifier(name, "color", context.packageName))
}
