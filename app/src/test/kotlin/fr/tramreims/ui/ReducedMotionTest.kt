package fr.tramreims.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import fr.tramreims.Samples
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.PassageStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** « Supprimer les animations » dans les réglages d'accessibilité : chaque changement est affiché aussitôt. */
@Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
class ReducedMotionTest : ScreenTest() {
    override val motionScale get() = 0f

    @Test
    fun `les horaires changent aussitôt`() {
        val board = everyday.board!!
        val theoretical = everyday.copy(
            board = board.copy(
                directions = board.directions.map { DirectionPassages(it.direction, it.passages.map { p -> p.copy(status = PassageStatus.SCHEDULED) }) },
            ),
        )
        show(theoretical)
        assertImmediate { state = everyday }
        assertImmediate { state = everyday.copy(board = board.copy(computedAt = board.computedAt.plusSeconds(60))) }
    }

    @Test
    fun `les passages chargés s'affichent aussitôt`() {
        show(everyday.copy(board = null, refreshing = true))
        assertImmediate { state = everyday }
    }

    @Test
    fun `un autre arrêt s'affiche aussitôt`() {
        show(everyday)
        assertImmediate { state = everyday.copy(favorite = Samples.gareFavorite, board = Samples.gareTgv.board) }
    }

    @Test
    fun `les onglets, les cartes et le thème changent aussitôt`() {
        show(everyday)
        assertImmediate {
            compose.onNode(hasText("Neufchâtel") and hasClickAction() and !hasText("Gare Champagne TGV")).performClick()
        }
        assertImmediate { tab("Réglages") }
        assertImmediate { night = true }
    }

    /** Quatre images après [change], l'écran est déjà dans son état final. Le halo de l'appui, lui, est d'Android. */
    private fun assertImmediate(change: () -> Unit) {
        compose.waitForIdle()
        val before = picture()
        compose.mainClock.autoAdvance = false
        change()
        val soon = List(4) {
            compose.mainClock.advanceTimeByFrame()
            picture()
        }.last()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val settled = picture()
        assertFalse(before.sameAs(settled))
        val changed = different(soon, settled)
        assertTrue("$changed points changent encore", changed == 0)
    }

    /** Points nettement différents : un halo d'appui ne change que légèrement les couleurs. */
    private fun different(a: Bitmap, b: Bitmap): Int {
        fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        fun far(x: Int, y: Int, shift: Int) = kotlin.math.abs((x shr shift and 0xFF) - (y shr shift and 0xFF)) > 40
        return pixels(a).zip(pixels(b)).count { (x, y) -> listOf(0, 8, 16).any { far(x, y, it) } }
    }

    private fun picture() =
        compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
}
