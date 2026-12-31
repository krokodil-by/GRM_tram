package fr.tramreims.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Parcel
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import fr.tramreims.R
import fr.tramreims.Samples
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.gtfs.LineColors
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.Display
import fr.tramreims.model.Theme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w448dp-h997dp-xhdpi", application = android.app.Application::class)
class WidgetRendererTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Un favori à plusieurs lignes, sur la hauteur habituelle d'un emplacement d'écran de verrouillage. */
    private val lockScreen = SizeF(360f, 240f)

    @Test
    fun `affiche l'arrêt, les lignes, les destinations et les attentes`() {
        assertEquals(
            listOf(
                "Danton-Rauseo", "14:31",
                "TRAM", "Neufchâtel", "puis 11 min", "4", "min",
                "TRAM", "Gare Champagne TGV", "puis 19 min (théorique)", "7", "min",
            ),
            texts(render(Samples.danton, SizeF(400f, 190f))),
        )
    }

    @Test
    fun `chaque ligne porte son nom et sa couleur officielle, avec l'icône de son mode`() {
        val rows = rows(render(Samples.hub, lockScreen))
        assertEquals(listOf("TRAM", "TRAM", "C", "E2"), rows.map { it.findViewById<TextView>(R.id.line_name).text })
        val colors = rows.map { it.findViewById<View>(R.id.line).backgroundTintList!!.defaultColor }
        assertEquals(listOf(Samples.tram, Samples.tram, Samples.busC, Samples.busE2).map { it.color }, colors)
        assertEquals(Samples.busE2.textColor, rows[3].findViewById<TextView>(R.id.line_name).currentTextColor)
        val icons = rows.map { shadowOf(it.findViewById<ImageView>(R.id.line_mode).drawable).createdFromResId }
        assertEquals(listOf(R.drawable.ic_tram, R.drawable.ic_tram, R.drawable.ic_bus, R.drawable.ic_bus), icons)
    }

    @Test
    fun `montre autant de passages que la hauteur le permet, les plus proches d'abord`() {
        fun lines(height: Float, display: Display = Display()) =
            rows(render(Samples.hub.copy(display = display), SizeF(360f, height))).size
        assertEquals(listOf(2, 2, 3, 4, 5, 6, 6), listOf(100f, 140f, 180f, 230f, 270f, 310f, 700f).map { lines(it) })
        assertEquals("limite choisie", 2, lines(310f, Display(rows = 2)))
        // Sur deux lignes, le bus C (1 min) et le tram (2 min) passent avant les autres.
        val closest = rows(render(Samples.hub, SizeF(360f, 140f))).map { it.findViewById<TextView>(R.id.line_name).text }
        assertEquals(listOf("TRAM", "C"), closest)
    }

    @Test
    fun `le passage suivant est facultatif`() {
        val without = Samples.danton.copy(display = Display(second = false))
        for (size in listOf(SizeF(400f, 190f), SizeF(180f, 230f))) {
            assertTrue(texts(render(Samples.danton, size)).any { it.startsWith("puis") })
            assertTrue(texts(render(without, size)).none { it.startsWith("puis") })
        }
    }

    @Test
    fun `le thème choisi l'emporte sur celui du téléphone`() {
        fun background(theme: Theme, night: Boolean): Int =
            render(Samples.danton.copy(display = Display(theme = theme)), lockScreen, night = night)
                .findViewById<View>(android.R.id.background).backgroundTintList!!.defaultColor

        val light = background(Theme.SYSTEM, night = false)
        val dark = background(Theme.SYSTEM, night = true)
        assertTrue(Color.luminance(light) > 0.6f && Color.luminance(dark) < 0.1f)
        for (night in listOf(false, true)) {
            assertEquals(light, background(Theme.LIGHT, night))
            assertEquals(dark, background(Theme.DARK, night))
        }
    }

    @Test
    fun `les textes ressortent nettement sur le fond, dans tous les thèmes`() {
        for (state in listOf(Samples.danton, Samples.theoretical, Samples.noTimetable)) for (theme in Theme.entries) for (night in listOf(false, true)) for (size in listOf(lockScreen, SizeF(180f, 230f))) {
            val view = render(state.copy(display = Display(theme = theme)), size, night = night)
            for (text in visible(view).filterIsInstance<TextView>().filter { it.id != R.id.line_name }) {
                // Une attente est écrite sur sa plaque si elle est pleine, le reste sur la carte, le bandeau ou le fond.
                val behind = generateSequence<View>(text) { it.parent as? View }
                    .first { it.id in setOf(R.id.row, R.id.header, android.R.id.background) || it.id == R.id.plate && filled(it) }
                    .backgroundTintList!!.defaultColor
                val contrast = LineColors.contrast(text.currentTextColor, behind)
                assertTrue("« ${text.text} » $theme $night : $contrast", contrast >= 4.5)
            }
        }
    }

    @Test
    fun `l'icône d'en-tête distingue le choix automatique du favori imposé`() {
        fun icon(state: TramState) =
            shadowOf(render(state, lockScreen).findViewById<ImageView>(R.id.icon).drawable).createdFromResId
        assertEquals(R.drawable.ic_nearest, icon(Samples.danton))
        assertEquals(R.drawable.ic_pin, icon(Samples.gareTgv))
    }

    @Test
    fun `annonce clairement les horaires théoriques`() {
        for ((width, title) in listOf(400f to "Horaires théoriques", 300f to "Théorique", 180f to "Théorique")) {
            val view = render(Samples.theoretical, SizeF(width, 190f))
            assertTrue("$width", title in texts(view))
            assertTrue(visible(view).none { it.id == R.id.realtime })
        }
    }

    @Test
    fun `chaque passage théorique isolé est signalé, quelle que soit la taille`() {
        for (size in listOf(SizeF(170f, 230f), SizeF(280f, 230f), SizeF(400f, 230f), SizeF(170f, 100f), SizeF(400f, 100f))) {
            val texts = texts(render(Samples.dantonTheoreticalFirst, size))
            assertTrue("$size : $texts", texts.any { it.startsWith("théo") })
        }
    }

    @Test
    fun `écran éteint, montre des heures de passage plutôt que des minutes`() {
        val view = render(Samples.danton, SizeF(400f, 190f), countdown = false)
        assertTrue(texts(view).containsAll(listOf("14:36", "puis 14:43", "14:39")))
        assertTrue("min" !in texts(view))
    }

    @Test
    fun `sans passage, explique pourquoi`() {
        for ((state, start) in listOf(
            Samples.noTimetable to "Horaires indisponibles",
            Samples.noTimetable.copy(refreshing = true) to "Chargement",
            Samples.noFavorite to "Aucun arrêt favori",
            Samples.danton.copy(board = null, issue = Issue.STOP_REMOVED) to "Cet arrêt ne figure plus",
            Samples.danton.copy(board = DepartureBoard(Samples.now, emptyList(), true)) to "Aucun passage prévu",
            Samples.danton.copy(board = DepartureBoard(Samples.now, emptyList(), true, restricted = true)) to "Aucun passage prévu",
        )) {
            for (size in listOf(lockScreen, SizeF(170f, 100f))) {
                assertTrue("$start $size", texts(render(state, size)).any { it.startsWith(start) })
            }
        }
    }

    @Test
    fun `aucun texte n'est tronqué dans les gabarits courants`() {
        val states = listOf(
            Samples.danton, Samples.gareTgv, Samples.theoretical, Samples.dantonPartialServices,
            Samples.dantonTheoreticalFirst, Samples.night, Samples.nightWithRealtime, Samples.hub,
        )
        val widths = listOf(180f, 220f, 300f, 330f, 360f, 400f)
        val heights = listOf(100f, 120f, 136f, 178f, 190f, 220f, 240f, 290f, 480f)
        for (state in states) {
            for (size in widths.flatMap { width -> heights.map { SizeF(width, it) } } + SizeF(280f, 190f)) {
                assertComplete(render(state, size), "$size")
            }
        }
    }

    @Test
    fun `les plus longs noms du réseau restent entiers, avec les attentes les plus larges`() {
        for (width in listOf(180f, 220f, 280f, 330f, 360f, 400f)) for (height in listOf(100f, 178f, 240f, 330f)) {
            // Dans le plus petit widget, seul le nom de l'arrêt peut être abrégé : il est connu, et peut être raccourci.
            assertComplete(render(Samples.longNames, SizeF(width, height)), "$width x $height", stop = width >= 220f)
        }
    }

    @Test
    fun `aucun texte n'est tronqué sur l'écran de verrouillage quand la police est agrandie`() {
        for (state in listOf(Samples.danton, Samples.theoretical, Samples.dantonPartialServices, Samples.nightWithRealtime, Samples.hub)) {
            for (scale in listOf(0.85f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)) {
                assertComplete(render(state, lockScreen, fontScale = scale), "police × $scale")
            }
        }
    }

    private fun assertComplete(view: View, case: String, stop: Boolean = true) {
        for (text in visible(view).filterIsInstance<TextView>().filter { stop || it.id != R.id.stop }) {
            val ellipsized = text.layout.lineCount > 0 && text.layout.getEllipsisCount(0) > 0
            assertTrue("« ${text.text} » tronqué : $case", !ellipsized)
            assertTrue("« ${text.text} » coupé en hauteur : $case", text.height >= text.layout.height)
        }
    }

    @Test
    fun `le widget reste très en dessous de la limite de taille d'Android`() {
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        // Le plus grand pôle du réseau : douze lignes et vingt-deux destinations.
        val directions = (1..22).map { Samples.passages(Direction(Samples.busU5, "Destination numéro $it"), it, it + 15) }
        val busiest = Samples.hub.copy(board = Samples.hub.board!!.copy(directions = directions))
        for (state in listOf(Samples.dantonPartialServices, busiest)) {
            val parcel = Parcel.obtain()
            WidgetRenderer(context, intent, intent).render(state, Samples.now, true).writeToParcel(parcel, 0)
            // Une transaction système est plafonnée à 1 Mo, partagé avec les autres échanges en cours.
            assertTrue("${parcel.dataSize()} octets", parcel.dataSize() < 300_000)
            parcel.recycle()
        }
    }

    @Test
    fun `une destination unique occupe toute la place disponible`() {
        fun wait(height: Float) = render(Samples.gareTgv, SizeF(360f, height)).findViewById<TextView>(R.id.wait).textSize
        val sizes = listOf(100f, 130f, 190f, 240f).map(::wait)
        assertEquals(sizes.sorted().distinct(), sizes)
        assertTrue("puis 11 min, 19 min" in texts(render(Samples.gareTgv, lockScreen)))
        // Au pôle d'échanges, une seule destination demandée : la plus proche, le bus C dans une minute.
        assertTrue(texts(render(Samples.hub.copy(display = Display(rows = 1)), lockScreen)).containsAll(listOf("Saint-Remi", "1", "puis 13 min")))
    }

    @Test
    fun `deux destinations remplissent un grand widget, texte et pastille compris`() {
        fun sizes(width: Float, height: Float): List<Float> {
            val row = rows(render(Samples.danton, SizeF(width, height))).first()
            return listOf(R.id.destination, R.id.detail, R.id.wait).map { row.findViewById<TextView>(it).textSize } +
                row.findViewById<View>(R.id.line).width.toFloat()
        }
        for ((small, large) in sizes(360f, 178f).zip(sizes(360f, 240f))) assertTrue("$small puis $large", large > small)
        // Étroit mais haut, le widget donne aussi sa place à l'attente.
        assertTrue(sizes(180f, 240f)[2] > 1.5f * sizes(180f, 178f)[2])
    }

    @Test
    fun `le système n'a jamais plus de seize gabarits à choisir`() {
        // Au-delà, Android refuse le widget entier.
        for (rows in 1..12) for (scale in listOf(1f, 2f)) {
            val directions = (1..rows).map { Samples.passages(Direction(Samples.busU5, "Destination $it"), it, it + 15) }
            render(Samples.hub.copy(board = Samples.hub.board!!.copy(directions = directions)), lockScreen, fontScale = scale)
        }
    }

    @Test
    fun `l'aperçu du sélecteur de widgets se dessine sans l'application`() {
        for (night in listOf(false, true)) {
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val themed = context.createConfigurationContext(configuration)
            val view = RemoteViews(context.packageName, R.layout.widget_preview).apply(themed, FrameLayout(themed))
            layout(view, SizeF(360f, 178f))
            assertComplete(view, "aperçu")
            save(view, "selecteur_${if (night) "sombre" else "clair"}", night)
        }
    }

    /** Planche de contrôle visuel : build/apercus/widget_*.png */
    @Test
    fun `dessine une planche de tous les états`() {
        val cases = listOf(
            Triple("danton", Samples.danton, lockScreen),
            Triple("longs", Samples.longNames, lockScreen),
            Triple("longs_etroit", Samples.longNames, SizeF(180f, 290f)),
            Triple("longs_moyen", Samples.longNames, SizeF(280f, 240f)),
            Triple("unique_haut", Samples.gareTgv, SizeF(360f, 330f)),
            Triple("pole", Samples.hub, lockScreen),
            Triple("pole_haut", Samples.hub, SizeF(360f, 320f)),
            Triple("partiels", Samples.dantonPartialServices, lockScreen),
            Triple("gare", Samples.gareTgv, lockScreen),
            Triple("theorique", Samples.theoretical, SizeF(400f, 190f)),
            Triple("nuit", Samples.night, SizeF(400f, 190f)),
            Triple("vide", Samples.noTimetable, SizeF(400f, 190f)),
            Triple("plat", Samples.danton, SizeF(400f, 100f)),
            Triple("plat_1", Samples.gareTgv, SizeF(400f, 100f)),
            Triple("plat_mixte", Samples.hub, SizeF(400f, 100f)),
            Triple("etroit", Samples.hub, SizeF(200f, 220f)),
            Triple("etroit_theorique", Samples.dantonTheoreticalFirst, SizeF(180f, 160f)),
            Triple("moyen", Samples.theoretical, SizeF(300f, 190f)),
            Triple("etroit_1", Samples.danton, SizeF(180f, 100f)),
            Triple("etroit_haut", Samples.danton, SizeF(180f, 260f)),
            Triple("etroit_unique", Samples.gareTgv, SizeF(180f, 178f)),
            Triple("theorique_haut", Samples.theoretical, SizeF(360f, 260f)),
            Triple("unique_geant", Samples.theoretical.copy(display = Display(rows = 1)), SizeF(400f, 420f)),
        )
        for (scale in listOf(1.3f, 2f)) {
            save(render(Samples.hub, lockScreen, fontScale = scale), "police_${(scale * 100).toInt()}", night = false)
        }
        for (night in listOf(false, true)) {
            for ((name, state, size) in cases) {
                save(render(state, size, night = night), "${name}_${if (night) "sombre" else "clair"}", night)
            }
        }
    }

    private fun save(view: View, name: String, night: Boolean) {
        val bitmap = Bitmap.createBitmap(view.width + 40, view.height + 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (night) Color.rgb(20, 40, 60) else Color.rgb(190, 205, 220))
        canvas.translate(20f, 20f)
        view.draw(canvas)
        val file = File("build/apercus/widget_$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun render(
        state: TramState,
        size: SizeF,
        countdown: Boolean = true,
        night: Boolean = false,
        fontScale: Float = 1f,
    ): View {
        val configuration = Configuration(context.resources.configuration).apply {
            uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            this.fontScale = fontScale
        }
        val themed = context.createConfigurationContext(configuration)
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        val views = WidgetRenderer(themed, onOpen = intent, onRefresh = intent).render(state, Samples.now, countdown)
        val parent = FrameLayout(themed)
        // Choix du gabarit par le système, comme le fait le lanceur (méthode interne d'Android).
        val chosen = RemoteViews::class.java
            .getMethod("getRemoteViewsToApply", Context::class.java, SizeF::class.java)
            .invoke(views, themed, size) as RemoteViews
        return chosen.apply(themed, parent).also { layout(it, size) }
    }

    private fun layout(view: View, size: SizeF) {
        val density = context.resources.displayMetrics.density
        view.measure(
            MeasureSpec.makeMeasureSpec((size.width * density).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((size.height * density).toInt(), MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }

    private fun visible(view: View): List<View> = when {
        view.visibility != View.VISIBLE -> emptyList()
        view is ViewGroup -> listOf(view) + (0 until view.childCount).flatMap { visible(view.getChildAt(it)) }
        else -> listOf(view)
    }

    private fun filled(plate: View) = shadowOf(plate.background).createdFromResId == R.drawable.widget_plate

    private fun rows(view: View): List<View> = visible(view).filter { it.id == R.id.row }

    private fun texts(view: View): List<String> =
        visible(view).filterIsInstance<TextView>().map { it.text.toString() }
}
