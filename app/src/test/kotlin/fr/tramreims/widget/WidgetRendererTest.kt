package fr.tramreims.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.R
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w448dp-h997dp-xhdpi", application = android.app.Application::class)
class WidgetRendererTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `affiche l'arrêt, les destinations et les attentes`() {
        val view = render(Samples.danton, SizeF(400f, 190f))
        assertEquals(
            listOf(
                "Danton-Rauseo", "14:31",
                "Neufchâtel", "puis 11 min", "4", "min",
                "Gare Champagne TGV", "puis 19 min (théorique)", "7", "min",
            ),
            texts(view),
        )
    }

    @Test
    fun `annonce clairement les horaires théoriques`() {
        val view = render(Samples.theoretical, SizeF(400f, 190f))
        assertTrue("Horaires théoriques" in texts(view))
        assertTrue(visible(view).none { it.id == R.id.realtime })
    }

    @Test
    fun `chaque passage théorique isolé est signalé, quelle que soit la taille`() {
        for (size in listOf(SizeF(170f, 230f), SizeF(280f, 230f), SizeF(400f, 230f), SizeF(170f, 100f), SizeF(400f, 100f))) {
            val view = render(Samples.dantonTheoreticalFirst, size)
            assertTrue("$size : ${texts(view)}", texts(view).any { it.startsWith("théorique") })
        }
    }

    @Test
    fun `écran éteint, montre des heures de passage plutôt que des minutes`() {
        val view = render(Samples.danton, SizeF(400f, 190f), countdown = false)
        assertTrue(texts(view).containsAll(listOf("14:36", "puis 14:43", "14:39")))
        assertTrue("min" !in texts(view))
    }

    @Test
    fun `aucun texte n'est tronqué dans les gabarits courants`() {
        val states = listOf(
            Samples.danton, Samples.gareTgv, Samples.theoretical, Samples.dantonPartialServices, Samples.night,
        )
        val widths = listOf(170f, 220f, 280f, 330f, 400f)
        val heights = listOf(100f, 120f, 136f, 178f, 190f, 220f, 290f)
        for (state in states) {
            for (size in widths.flatMap { width -> heights.map { SizeF(width, it) } }) {
                for (text in visible(render(state, size)).filterIsInstance<TextView>()) {
                    val ellipsized = text.layout.lineCount > 0 && text.layout.getEllipsisCount(0) > 0
                    assertTrue("« ${text.text} » tronqué en $size", !ellipsized)
                    assertTrue("« ${text.text} » coupé en hauteur en $size", text.height >= text.layout.height)
                }
            }
        }
    }

    /** Planche de contrôle visuel : build/apercus/widget.png */
    @Test
    fun `dessine une planche de tous les états`() {
        val cases = listOf(
            Triple("danton", Samples.danton, SizeF(400f, 190f)),
            Triple("partiels", Samples.dantonPartialServices, SizeF(400f, 230f)),
            Triple("gare", Samples.gareTgv, SizeF(400f, 190f)),
            Triple("theorique", Samples.theoretical, SizeF(400f, 190f)),
            Triple("nuit", Samples.night, SizeF(400f, 190f)),
            Triple("vide", Samples.noTimetable, SizeF(400f, 190f)),
            Triple("colonnes", Samples.danton, SizeF(400f, 100f)),
            Triple("gare_1", Samples.gareTgv, SizeF(400f, 100f)),
            Triple("colonnes_mixtes", Samples.dantonTheoreticalFirst, SizeF(400f, 100f)),
            Triple("etroit", Samples.danton, SizeF(180f, 190f)),
            Triple("moyen", Samples.theoretical, SizeF(280f, 190f)),
            Triple("etroit_1", Samples.danton, SizeF(180f, 100f)),
            Triple("grand", Samples.danton, SizeF(400f, 280f)),
        )
        for (night in listOf(false, true)) {
            for ((name, state, size) in cases) {
                val view = render(state, size, night = night)
                val bitmap = Bitmap.createBitmap(view.width + 40, view.height + 40, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(if (night) Color.rgb(20, 40, 60) else Color.rgb(190, 205, 220))
                canvas.translate(20f, 20f)
                view.draw(canvas)
                val file = File("build/apercus/widget_${name}_${if (night) "sombre" else "clair"}.png")
                file.parentFile!!.mkdirs()
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun render(state: TramState, size: SizeF, countdown: Boolean = true, night: Boolean = false): View {
        val configuration = Configuration(context.resources.configuration).apply {
            uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        val themed = context.createConfigurationContext(configuration)
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        val views = WidgetRenderer(context, onOpen = intent, onRefresh = intent).render(state, Samples.now, countdown)
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(themed)
        // Choix du gabarit par le système, comme le fait le lanceur (méthode interne d'Android).
        val chosen = RemoteViews::class.java
            .getMethod("getRemoteViewsToApply", Context::class.java, SizeF::class.java)
            .invoke(views, themed, size) as RemoteViews
        val view = chosen.apply(themed, parent)
        view.measure(
            MeasureSpec.makeMeasureSpec((size.width * density).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((size.height * density).toInt(), MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        return view
    }

    private fun visible(view: View): List<View> = when {
        view.visibility != View.VISIBLE -> emptyList()
        view is ViewGroup -> listOf(view) + (0 until view.childCount).flatMap { visible(view.getChildAt(it)) }
        else -> listOf(view)
    }

    private fun texts(view: View): List<String> =
        visible(view).filterIsInstance<TextView>().map { it.text.toString() }
}
