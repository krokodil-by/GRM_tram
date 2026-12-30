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
import java.time.LocalTime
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

    @Test
    fun `temps réel - un compte à rebours par destination`() {
        val content = content(Samples.danton)
        assertEquals("Danton-Rauseo", content.title)
        assertEquals("Temps réel · 14:31", content.source)
        assertEquals(listOf("Neufchâtel", "Gare Champ. TGV"), content.metrics.map { it.label })
        val value = content.metrics[0].value as Metric.TimeDifference
        assertEquals(Samples.now + Duration.ofSeconds(4 * 60 + 20), value.zeroTime)
        assertTrue(value.isTimer)
    }

    @Test
    fun `horaires théoriques - des heures, jamais de compte à rebours`() {
        val content = content(Samples.theoretical)
        assertEquals("Horaires théoriques", content.source)
        assertEquals(listOf(LocalTime.of(14, 36, 30), LocalTime.of(14, 39, 30)), content.metrics.map { (it.value as Metric.FixedTime).value })
        assertTrue(content.metrics.all { it.semanticStyle == Notification.SEMANTIC_STYLE_UNSPECIFIED })
    }

    @Test
    fun `une seule destination - montre aussi les passages suivants`() {
        assertEquals(listOf("Neufchâtel", "puis", "puis"), content(Samples.gareTgv).metrics.map { it.label })
    }

    @Test
    fun `plusieurs lignes - nomme chacune, et garde les trois départs les plus proches`() {
        assertEquals(
            listOf("TRAM Neufchâtel", "TRAM Gare Champ. TGV", "C St-Remi"),
            content(Samples.hub).metrics.map { it.label },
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
        assertTrue(content.metrics.all { it.value is Metric.FixedTime })
        assertFalse(content.promoted)
        assertTrue(content(Samples.danton).promoted)
        assertFalse(content(Samples.danton, locked = false).promoted)
    }

    @Test
    fun `sans horaires - un message et aucune valeur`() {
        val content = content(Samples.noTimetable)
        assertTrue(content.metrics.isEmpty())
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
}
