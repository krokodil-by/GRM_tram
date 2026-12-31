package fr.tramreims.live

import android.app.Application
import android.app.Notification
import android.app.Notification.Metric
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.R
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import fr.tramreims.model.Mode
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "fr")
class LiveNotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun content(state: TramState, screenOn: Boolean = true, locked: Boolean = true) =
        LiveNotification.Content.of(context, state, Samples.now, screenOn, locked)

    @Suppress("DEPRECATION")
    private fun metrics(content: LiveNotification.Content): List<Metric> =
        (Notification.Builder.recoverBuilder(context, LiveNotification(context).build(content)).style as Notification.MetricStyle).metrics

    @Test
    fun `temps réel - un compte à rebours par destination`() {
        val content = content(Samples.danton)
        assertEquals("Danton-Rauseo", content.title)
        assertEquals("Temps réel · 14:31", content.source)
        assertEquals(listOf("Neufchâtel", "Gare Champ. TGV"), content.entries.map { it.label })
        assertEquals(Samples.now + Duration.ofSeconds(4 * 60 + 20), content.entries[0].countdown)
        val metric = metrics(content)[0]
        assertTrue((metric.value as Metric.TimeDifference).isTimer)
        assertEquals(Notification.SEMANTIC_STYLE_INFO, metric.semanticStyle)
    }

    @Test
    fun `la dernière minute n'est pas décomptée seconde par seconde`() {
        val entry = content(Samples.dantonPartialServices).entries.first()
        assertEquals("<1 min", entry.text)
        assertNull(entry.countdown)
    }

    @Test
    fun `horaires théoriques - des heures, jamais de compte à rebours`() {
        val content = content(Samples.theoretical)
        assertEquals("Horaires théoriques", content.source)
        assertEquals(listOf("14:36", "14:39"), content.entries.map { it.text })
        assertTrue(content.entries.none { it.live || it.countdown != null })
        assertTrue(metrics(content).all { it.semanticStyle == Notification.SEMANTIC_STYLE_UNSPECIFIED })
    }

    @Test
    fun `un horaire théorique est signalé par un mot dès que l'en-tête annonce du temps réel`() {
        fun units(state: TramState) = metrics(content(state)).map { (it.value as? Metric.FixedText)?.unit?.toString() }
        assertEquals(listOf("théo.", null), units(Samples.dantonTheoreticalFirst))
        assertEquals(listOf("théo.", "théo."), units(Samples.nightWithRealtime))
        assertEquals("l'en-tête l'annonce déjà", listOf(null, null), units(Samples.theoretical))
        val folded = LiveNotification(context).build(content(Samples.nightWithRealtime)).extras.getCharSequence(Notification.EXTRA_TEXT)
        assertEquals("Neufchâtel 05:12 (théo.) · Gare Champ. TGV 05:16 (théo.)", folded)
    }

    @Test
    fun `une seule destination - montre aussi les passages suivants`() {
        assertEquals(listOf("Neufchâtel", "puis", "puis"), content(Samples.gareTgv).entries.map { it.label })
    }

    @Test
    fun `plusieurs lignes - nomme chacune, et garde les trois départs les plus proches`() {
        assertEquals(
            listOf("TRAM Neufchâtel", "TRAM Gare Champ. TGV", "C St-Remi"),
            content(Samples.hub).entries.map { it.label },
        )
    }

    @Test
    fun `l'icône est celle du mode affiché`() {
        val board = Samples.hub.board!!
        val buses = board.copy(directions = board.directions.filter { it.direction.line.mode == Mode.BUS })
        assertEquals(R.drawable.ic_tram, content(Samples.danton).icon)
        assertEquals(R.drawable.ic_bus, content(Samples.hub.copy(board = buses)).icon)
    }

    @Test
    fun `écran éteint - des heures, et plus de mise en avant`() {
        val content = content(Samples.danton, screenOn = false)
        assertEquals(listOf("14:36", "14:39"), content.entries.map { it.text })
        assertFalse(content.promoted)
        assertTrue(content(Samples.danton).promoted)
        assertFalse(content(Samples.danton, locked = false).promoted)
    }

    @Test
    fun `sans horaires - un message et aucune valeur`() {
        val content = content(Samples.noTimetable)
        assertTrue(content.entries.isEmpty())
        assertTrue(content.message!!.startsWith("Horaires indisponibles"))
        assertNull(content.source)
        assertNull(LiveNotification(context).build(content).extras.getString(Notification.EXTRA_TEMPLATE))
        assertTrue(content(Samples.noFavorite).message!!.startsWith("Aucun arrêt favori"))
    }

    @Test
    fun `respecte les critères d'Android pour une mise en avant`() {
        val notification = LiveNotification(context).build(content(Samples.danton))
        assertTrue(notification.hasPromotableCharacteristics())
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals(2, notification.actions.size)
    }

    @Test
    fun `deux contenus identiques sont reconnus comme tels`() {
        assertEquals(content(Samples.danton), content(Samples.danton))
        assertNotEquals(content(Samples.danton), content(Samples.theoretical))
    }

    @Test
    @Config(sdk = [31, 34])
    fun `avant Android 17, les mêmes informations en texte`() {
        fun lines(state: TramState) = LiveNotification(context).build(content(state)).extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
        assertEquals("Neufchâtel : 4 min\nGare Champ. TGV : 7 min", lines(Samples.danton))
        assertEquals("tout est déjà annoncé théorique", "Neufchâtel : 14:36\nGare Champ. TGV : 14:39", lines(Samples.theoretical))
        assertEquals("Neufchâtel : 14:36 (théorique)\nGare Champ. TGV : 7 min", lines(Samples.dantonTheoreticalFirst))
        assertEquals("Neufchâtel : 05:12 (théorique)\nGare Champ. TGV : 05:16 (théorique)", lines(Samples.nightWithRealtime))
        val short = LiveNotification(context).build(content(Samples.danton)).extras.getCharSequence(Notification.EXTRA_TEXT)
        assertEquals("Neufchâtel 4 min · Gare Champ. TGV 7 min", short)
    }
}
