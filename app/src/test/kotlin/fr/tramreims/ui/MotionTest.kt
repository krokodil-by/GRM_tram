package fr.tramreims.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import fr.tramreims.Samples
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Animations, image par image : le temps est arrêté puis avancé à la main. Les bandes d'images sont à regarder
 * après une modification : app/build/apercus/film_*.png
 */
@Config(qualifiers = "fr-w448dp-h997dp-xhdpi")
class MotionTest : ScreenTest() {
    private val clock get() = compose.mainClock

    /** Le même tableau, [time] plus tard : les attentes ont diminué, les passages n'ont pas bougé. */
    private fun TramState.later(time: Duration): TramState = copy(board = board!!.copy(computedAt = board.computedAt.plus(time)))

    /** Le même tableau, après [change] sur les passages de sa première direction. */
    private fun TramState.firstDirection(change: (List<Passage>) -> List<Passage>): TramState {
        val first = board!!.directions[0]
        return copy(board = board.copy(directions = listOf(DirectionPassages(first.direction, change(first.passages))) + board.directions.drop(1)))
    }

    private val theoretical = everyday.firstDirection { list -> list.map { it.copy(status = PassageStatus.SCHEDULED) } }

    @Test
    fun `une attente qui diminue fait défiler ses chiffres sans rien déplacer`() {
        show(everyday)
        val plate = plate("4 min, temps réel").getUnclippedBoundsInRoot()
        val film = film("chiffres", { plate(it) }, listOf("4 min, temps réel", "3 min, temps réel")) {
            state = everyday.later(Duration.ofMinutes(1))
        }
        assertMoves(film)
        assertEquals(plate, plate("3 min, temps réel").getUnclippedBoundsInRoot())
    }

    @Test
    fun `une simple actualisation ne rejoue aucune animation`() {
        show(everyday)
        compose.waitForIdle()
        val before = picture()
        clock.autoAdvance = false
        // Mêmes attentes, recalculées quelques secondes plus tard à partir de nouvelles données.
        state = everyday.later(Duration.ofSeconds(5)).copy(refreshedAt = everyday.refreshedAt!!.plusMillis(900))
        repeat(12) {
            clock.advanceTimeBy(40)
            assertTrue("image $it", before.sameAs(picture()))
        }
    }

    @Test
    fun `le passage suivant prend la place de celui qui vient de passer`() {
        val leaving = everyday.firstDirection { it + Samples.passage(Samples.neufchatel, 19) }.later(Duration.ofMinutes(4))
        show(leaving)
        val before = plate("<1 min, temps réel").getUnclippedBoundsInRoot()
        val film = film("passage_suivant", { plate(it) }, listOf("<1 min, temps réel", "7 min, temps réel")) {
            state = leaving.firstDirection { it.drop(1) }
        }
        assertMoves(film)
        assertEquals(before, plate("7 min, temps réel").getUnclippedBoundsInRoot())
    }

    @Test
    fun `un horaire théorique devenu temps réel remplit sa plaque`() {
        show(theoretical)
        val film = film("theorique_reel", { plate(it) }, listOf("4 min, horaire théorique", "4 min, temps réel")) { state = everyday }
        assertMoves(film)
        // Le fond passe par des teintes intermédiaires, de la carte à la plaque pleine.
        val inside = film.map { it.getPixel(it.width / 2, 12) }
        assertTrue("$inside", inside.distinct().size > 2 && inside.first() != inside.last())
    }

    @Test
    fun `une carte se déplie et se replie sans à-coup`() {
        show(incident)
        val card = { compose.onNode(hasText("Neufchâtel") and hasClickAction() and !hasText("Gare Champagne TGV")) }
        val heights = heights(card)
        assertGradual(heights { card().performClick() })
        film("carte_repliee", { root() }, listOf("")) { card().performClick() }
        assertGradual(heights { card().performClick() })
        film("carte_depliee", { root() }, listOf("")) { card().performClick() }
    }

    @Test
    fun `les cartes arrivent l'une après l'autre, une seule fois`() {
        val loading = everyday.copy(board = null, refreshing = true)
        show(loading)
        film("chargement", { root() }, listOf(""), step = 60) { state = everyday }
        tab("Réglages")
        film("retour_accueil", { root() }, listOf(""), step = 60) { tab("Passages") }
        // De retour à l'accueil, les cartes sont déjà en place : rien ne bouge une fois l'écran arrivé.
        val done = picture()
        clock.advanceTimeBy(400)
        assertTrue(done.sameAs(picture()))
    }

    @Test
    fun `un autre arrêt remplace le précédent`() {
        show(everyday)
        film("changement_arret", { root() }, listOf(""), step = 60) {
            state = everyday.copy(
                automatic = false,
                favorite = Samples.gareFavorite,
                board = Samples.gareTgv.board,
                others = mapOf(Samples.dantonFavorite.stationId to everyday.board!!),
            )
        }
        plate("3 min, temps réel").assertExists()
    }

    @Test
    fun `d'un onglet à l'autre, les écrans glissent du bon côté`() {
        show(everyday)
        val films = listOf(
            film("onglet_reglages", { root() }, listOf(""), step = 50) { tab("Réglages") },
            film("onglet_arrets", { root() }, listOf(""), step = 50) { tab("Arrêts") },
        )
        // Le bandeau reste plein d'un bout à l'autre, au lieu de clignoter quand un écran remplace l'autre.
        films.flatten().forEachIndexed { index, it -> assertEquals("image $index", films[0][0].getPixel(6, 6), it.getPixel(6, 6)) }
        compose.onNode(hasText("Arrêts") and isSelectable()).assertExists()
    }

    @Test
    fun `un écran secondaire arrive par-dessus et repart`() {
        show(everyday.copy(others = mapOf("151784" to Samples.hub.board!!)))
        film("ouvrir_arret", { root() }, listOf(""), step = 50) {
            compose.onNode(hasText("Gare Champagne TGV") and hasText("Saint-Remi")).performClick()
        }
        assertEquals("151784", visited)
        film("fermer_arret", { root() }, listOf(""), step = 50) {
            press("Retour")
            clock.advanceTimeBy(100)
            assertEquals("ses horaires restent affichés tant qu'il part", "151784", visited)
        }
        assertNull(visited)
        compose.onNodeWithContentDescription("Retour").assertDoesNotExist()
    }

    @Test
    fun `le geste de retour découvre l'écran précédent, et s'annule`() {
        show(everyday)
        compose.onNode(hasText("Gare Champagne TGV") and hasClickAction() and !hasText("14:3", substring = true)).performClick()
        compose.waitForIdle()
        val opened = picture()
        val dispatcher = compose.runOnIdle {
            val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).first()
            (activity as ComponentActivity).onBackPressedDispatcher
        }
        fun event(progress: Float) = BackEventCompat(0f, 900f, progress, BackEventCompat.EDGE_LEFT)
        fun drag() {
            compose.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
            compose.waitForIdle()
            compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(0.9f)) }
            compose.waitForIdle()
        }
        drag()
        save("geste_retour", listOf(opened, picture()))
        assertFalse(opened.sameAs(picture()))
        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertTrue("revenu à l'écran ouvert", opened.sameAs(picture()))
        drag()
        compose.runOnUiThread { dispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Retour").assertDoesNotExist()
    }

    @Test
    fun `erreur puis rétablissement`() {
        val failed = Samples.noTimetable.copy(issue = Issue.NO_TIMETABLE)
        show(failed)
        film("retablissement", { root() }, listOf(""), step = 60) { state = everyday }
    }

    @Test
    fun `l'étoile s'anime quand on ajoute un favori, pas à l'affichage`() {
        show(everyday)
        tab("Arrêts")
        field().performTextInput("hop")
        compose.waitForIdle()
        val star = { compose.onNodeWithContentDescription("Favori") }
        film("etoile", { star() }, listOf("")) { star().performClick() }
    }

    @Test
    fun `le repère d'un choix glisse jusqu'à la nouvelle valeur`() {
        show(everyday)
        tab("Réglages")
        val choice = { name: String -> compose.onNode(hasText(name) and isToggleable()) }
        film("theme_repere", { root() }, listOf("")) { choice("Sombre").performClick() }
    }

    @Test
    fun `la flèche tourne pendant l'actualisation puis finit son tour`() {
        show(everyday)
        val film = film("actualiser", { root() }, listOf(""), step = 90) { press("Actualiser") }
        assertMoves(film)
    }

    @Test
    fun `le thème sombre se découvre depuis le doigt`() {
        show(everyday)
        tab("Réglages")
        film("theme", { root() }, listOf(""), step = 60) { night = true }
    }

    private fun plate(description: String) = compose.onAllNodesWithContentDescription(description).onFirst()
    private fun root() = compose.onAllNodes(isRoot()).onFirst()
    private fun picture() = root().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

    /** Au moins une image diffère à la fois du départ et de l'arrivée. */
    private fun assertMoves(film: List<Bitmap>) =
        assertTrue(film.any { frame -> !frame.sameAs(film.first()) && !frame.sameAs(film.last()) })

    /** Hauteurs successives de [node] pendant les images qui suivent un geste. */
    private fun heights(node: () -> SemanticsNodeInteraction): (() -> Unit) -> List<Float> = { gesture ->
        compose.waitForIdle()
        clock.autoAdvance = false
        fun height() = node().getUnclippedBoundsInRoot().height.value
        val heights = arrayListOf(height())
        gesture()
        repeat(30) {
            clock.advanceTimeByFrame()
            heights += height()
        }
        clock.autoAdvance = true
        heights
    }

    /** La hauteur change en plusieurs fois, et jamais de beaucoup d'une image à la suivante. */
    private fun assertGradual(heights: List<Float>) {
        val total = kotlin.math.abs(heights.last() - heights.first())
        val largest = heights.zipWithNext { a, b -> kotlin.math.abs(a - b) }.max()
        assertTrue("$heights", total > 20f)
        assertTrue("$heights", largest < total * 0.35f)
    }

    /**
     * Filme [target] pendant l'animation que lance [change], jusqu'à ce que plus rien ne bouge. [names] sont les
     * descriptions que prend l'élément, avant puis après.
     */
    private fun film(
        name: String,
        target: (String) -> SemanticsNodeInteraction,
        names: List<String>,
        step: Long = 40,
        change: () -> Unit,
    ): List<Bitmap> {
        fun frame(): Bitmap {
            val node = names.reversed().map(target).firstOrNull { runCatching { it.assertExists() }.isSuccess } ?: target(names.last())
            return node.captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        }
        compose.waitForIdle()
        clock.autoAdvance = false
        val frames = arrayListOf(frame())
        change()
        clock.advanceTimeByFrame()
        repeat(11) {
            frames += frame()
            clock.advanceTimeBy(step)
        }
        clock.autoAdvance = true
        compose.waitForIdle()
        frames += frame()
        save(name, frames)
        return frames
    }

    /** Images côte à côte, réduites si elles montrent tout l'écran. */
    private fun save(name: String, frames: List<Bitmap>) {
        val scale = if (frames.first().width > 600) 0.4f else 1f
        val scaled = frames.map { Bitmap.createScaledBitmap(it, (it.width * scale).toInt(), (it.height * scale).toInt(), true) }
        val (width, height) = scaled.maxOf { it.width } + 8 to scaled.maxOf { it.height } + 8
        val columns = 7
        val strip = Bitmap.createBitmap(width * columns, height * ((scaled.size + columns - 1) / columns), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(strip).apply { drawColor(0xFF808080.toInt()) }
        scaled.forEachIndexed { index, frame ->
            canvas.drawBitmap(frame, (index % columns * width + 4).toFloat(), (index / columns * height + 4).toFloat(), null)
        }
        val file = File("build/apercus/film_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
