package fr.tramreims.widget

import android.app.PendingIntent
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.LayoutRes
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.SummaryRow
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.engine.emptyMessage
import fr.tramreims.engine.soonest
import fr.tramreims.engine.summary
import fr.tramreims.gtfs.Names
import fr.tramreims.model.Line
import fr.tramreims.model.Mode
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.Theme
import java.time.Instant

/**
 * Dessine le widget avec les vues natives d'Android ([RemoteViews]).
 *
 * Une variante est fournie pour chaque gabarit ; le lanceur ou l'écran de verrouillage choisit
 * lui-même la plus grande qui tient dans l'espace disponible, y compris pendant un
 * redimensionnement.
 */
class WidgetRenderer(
    private val context: Context,
    private val onOpen: PendingIntent? = null,
    private val onRefresh: PendingIntent? = null,
) {
    /**
     * @param countdown vrai pour des minutes restantes, faux pour des heures de passage (écran
     * éteint : le widget ne sera pas redessiné avant le prochain réveil du téléphone).
     */
    fun render(state: TramState, now: Instant, countdown: Boolean): RemoteViews {
        val rows = state.board?.summary(state.display.second).orEmpty()
        val wording = Wording(context.resources, now, state.zone, countdown)
        return RemoteViews(frames(state, rows).associate { it.size to draw(it, state, rows, wording) })
    }

    /** Un seul gabarit, celui qu'Android choisirait pour cette taille ; sert à l'aperçu dans l'application. */
    fun renderAt(size: SizeF, state: TramState, now: Instant, countdown: Boolean): RemoteViews {
        val rows = state.board?.summary(state.display.second).orEmpty()
        val frames = frames(state, rows)
        val frame = frames
            .filter { it.size.width <= size.width && it.size.height <= size.height }
            .maxByOrNull { it.size.width * it.size.height } ?: frames.minBy { it.size.width * it.size.height }
        return draw(frame, state, rows, Wording(context.resources, now, state.zone, countdown))
    }

    private fun frames(state: TramState, rows: List<SummaryRow>): List<Frame> = frames(
        count = minOf(rows.size, state.display.rows ?: Int.MAX_VALUE),
        fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f),
    )

    /**
     * Gabarit pour [wanted] destinations, défini par la place laissée aux textes : [width] sur
     * chaque ligne, [body] sous l'en-tête. Ces mesures sont en sp : si l'utilisateur agrandit la
     * police, chaque gabarit demande un widget plus grand.
     */
    private class Frame(width: Float, body: Float, wanted: Int, fontScale: Float) {
        val headerHeight = HEADER * fontScale

        /** Taille du widget à partir de laquelle ce gabarit convient, en dp. */
        val size = SizeF(ROW_CHROME + width * fontScale, headerHeight + BOTTOM + body * fontScale)

        /** Une seule information par ligne. */
        val narrow = width < MEDIUM

        /** Noms et mentions abrégés. */
        val short = width < WIDE

        /** Pas assez haut pour deux lignes : deux destinations passent côte à côte. */
        val sideBySide = !short && wanted > 1 && body < 2 * MIN_ROW

        /** Destination unique et de la place : l'attente occupe tout le widget. */
        val hero = !narrow && wanted == 1 && body >= HERO

        /** L'attente passe sous la destination au lieu d'occuper le bord droit. */
        val cells = narrow || sideBySide

        val count = when {
            sideBySide -> 2
            else -> (body / if (cells) MIN_CELL else MIN_ROW).toInt().coerceAtLeast(1).coerceAtMost(wanted)
        }
        private val rowHeight = if (sideBySide) body else body / count.coerceAtLeast(1)

        /** Vrai si la mention du passage suivant tient sous l'attente. */
        val detailed = !cells || rowHeight >= DETAILED_CELL

        /** L'attente grandit avec la place disponible. */
        val scale = when {
            hero && body >= HUGE_HERO -> Scale.HUGE_HERO
            hero -> if (body < LARGE_HERO) Scale.HERO else Scale.LARGE_HERO
            // Très étroit, un widget peut quand même être haut : l'attente prend alors cette hauteur.
            cells -> if (narrow && width >= LARGE_CELL_WIDTH && rowHeight >= LARGE_CELL) Scale.LARGE_CELL else Scale.CELL
            short || rowHeight < MEDIUM_ROW -> Scale.SMALL
            rowHeight < LARGE_ROW -> Scale.MEDIUM
            else -> Scale.LARGE
        }

        /** Dans une carte haute, la destination et la pastille grandissent avec l'attente. */
        val large = scale == Scale.LARGE || scale == Scale.HUGE_HERO
        val tile = when (scale) {
            Scale.LARGE -> 1.12f
            Scale.HUGE_HERO -> 1.45f
            else -> 1f
        }

        /** La pastille d'une ligne est à égale distance des bords de sa carte, sans excès dans une carte haute. */
        val inset = ((rowHeight * fontScale - GAP - TILE * tile) / 2).coerceIn(MIN_INSET, MAX_INSET)
    }

    /** Tailles de l'attente, en sp. Elle domine toujours nettement le reste. */
    private enum class Scale(
        val wait: Float,
        val unit: Float,
        /** Une heure (« 05:12 ») est plus large qu'un nombre de minutes. */
        val clock: Float,
    ) {
        CELL(26f, 13f, 20f),
        LARGE_CELL(42f, 17f, 28f),
        SMALL(29f, 14f, 23f),
        MEDIUM(37f, 16f, 28f),
        LARGE(50f, 19f, 34f),
        HERO(58f, 23f, 46f),
        LARGE_HERO(84f, 30f, 64f),
        HUGE_HERO(120f, 38f, 84f),
    }

    /** Couleurs de l'application (voir `colors.xml`), appliquées par le lanceur. */
    private class Palette(
        @param:ColorRes val page: Int,
        @param:ColorRes val card: Int,
        @param:ColorRes val header: Int,
        @param:ColorRes val onHeader: Int,
        @param:ColorRes val onHeaderAccent: Int,
        @param:ColorRes val headerButton: Int,
        @param:ColorRes val onHeaderButton: Int,
        @param:ColorRes val text: Int,
        @param:ColorRes val secondary: Int,
        @param:ColorRes val live: Int,
        @param:ColorRes val onLive: Int,
        @param:ColorRes val scheduled: Int,
    )

    private fun draw(frame: Frame, state: TramState, rows: List<SummaryRow>, wording: Wording): RemoteViews {
        val palette = palette(state.display.theme)
        val views = inflate(if (frame.sideBySide) R.layout.widget_columns else R.layout.widget_rows)
        views.setColorStateList(android.R.id.background, "setBackgroundTintList", palette.page)
        drawHeader(views, frame, state, palette)
        views.removeAllViews(R.id.content)
        val message = state.emptyMessage(rows.isEmpty())
        if (message != null) {
            val text = inflate(R.layout.widget_message)
            text.setTextViewText(R.id.message, context.getString(message))
            text.setColor(R.id.message, "setTextColor", palette.secondary)
            views.addStableView(R.id.content, text, MESSAGE_ID)
        } else {
            val shown = rows.soonest(frame.count)
            val plateWidth = plateWidth(frame.scale, clocks = shown.any { wording.wait(it.first).unit == null })
            shown.forEachIndexed { index, row ->
                val view = drawRow(frame, state, row, wording, palette)
                if (!frame.cells && !frame.hero) {
                    view.setViewLayoutWidth(R.id.plate, plateWidth, TypedValue.COMPLEX_UNIT_DIP)
                }
                views.addStableView(R.id.content, view, index)
            }
        }
        views.setOnClickPendingIntent(android.R.id.background, onOpen)
        views.setOnClickPendingIntent(R.id.refresh, onRefresh)
        return views
    }

    private fun drawHeader(views: RemoteViews, frame: Frame, state: TramState, palette: Palette) {
        views.setViewLayoutHeight(R.id.header, frame.headerHeight, TypedValue.COMPLEX_UNIT_DIP)
        views.setColorStateList(R.id.header, "setBackgroundTintList", palette.header)
        // Flèche : favori le plus proche. Repère : favori imposé.
        views.setImageViewResource(R.id.icon, if (state.automatic) R.drawable.ic_nearest else R.drawable.ic_pin)
        views.show(R.id.icon, !frame.narrow && state.favorite != null)
        val name = state.favorite?.name ?: context.getString(R.string.app_name)
        views.setTextViewText(R.id.stop, if (frame.short) Names.shorten(name) else name)
        val realtime = state.board?.realtimeAvailable == true
        val updated = when {
            state.board == null -> ""
            realtime -> state.refreshedAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty()
            frame.short -> context.getString(R.string.theoretical_header_short)
            else -> context.getString(R.string.theoretical_header)
        }
        val place = if (frame.narrow) R.id.updated_below else R.id.updated
        views.setTextViewText(place, updated)
        views.setColor(place, "setTextColor", palette.onHeader)
        views.setContentDescription(place, if (realtime) context.getString(R.string.spoken_updated, updated) else null)
        views.show(R.id.updated, !frame.narrow && updated.isNotEmpty())
        views.show(R.id.updated_below, frame.narrow && updated.isNotEmpty())
        views.setViewVisibility(R.id.refresh, if (state.refreshing) View.INVISIBLE else View.VISIBLE)
        views.show(R.id.progress, state.refreshing)

        views.setColor(R.id.stop, "setTextColor", palette.onHeader)
        views.setColorStateList(R.id.icon, "setImageTintList", palette.onHeaderAccent)
        views.setColorStateList(R.id.refresh, "setBackgroundTintList", palette.headerButton)
        views.setColorStateList(R.id.refresh, "setImageTintList", palette.onHeaderButton)
        views.setColorStateList(R.id.progress, "setIndeterminateTintList", palette.onHeaderAccent)
    }

    private fun drawRow(
        frame: Frame,
        state: TramState,
        row: SummaryRow,
        wording: Wording,
        palette: Palette,
    ): RemoteViews {
        val views = inflate(
            when {
                frame.hero -> if (frame.large) R.layout.widget_hero_large else R.layout.widget_hero
                frame.cells -> R.layout.widget_cell
                frame.large -> R.layout.widget_row_large
                else -> R.layout.widget_row
            },
        )
        val short = frame.short || frame.cells
        val destination = row.direction.destination
        drawLine(views, row.direction.line, frame.tile)
        if (!frame.hero) {
            views.setViewLayoutMargin(R.id.line, RemoteViews.MARGIN_START, frame.inset, TypedValue.COMPLEX_UNIT_DIP)
        }
        views.setTextViewText(R.id.destination, if (short) Names.shorten(destination) else destination)

        val live = row.first.status == PassageStatus.REALTIME
        drawWait(views, wording.wait(row.first), live, frame.scale, palette)

        // Sans temps réel, l'en-tête annonce déjà que tout est théorique.
        val announce = state.board?.realtimeAvailable == true
        val detail = if (frame.detailed) wording.detail(row, announce, short = short, all = frame.hero) else ""
        views.setTextViewText(R.id.detail, detail)
        views.show(R.id.detail, detail.isNotEmpty())
        // La plaque d'une cellule porte aussi la destination.
        val onPlate = frame.cells && live
        val secondary = if (onPlate) palette.onLive else palette.secondary
        views.setColor(R.id.destination, "setTextColor", if (onPlate) palette.onLive else palette.text)
        views.setColor(R.id.detail, "setTextColor", secondary)
        if (frame.cells) {
            views.show(R.id.theoretical, announce && !live && !frame.detailed)
            views.setColor(R.id.theoretical, "setTextColor", secondary)
        }
        views.setColorStateList(R.id.row, "setBackgroundTintList", palette.card)
        views.setContentDescription(R.id.row, wording.spoken(row))
        return views
    }

    /** Temps réel : plaque pleine, chiffres gras et ondes. Théorique : contour, chiffres plus légers et horloge. */
    private fun drawWait(views: RemoteViews, wait: WaitTime, live: Boolean, scale: Scale, palette: Palette) {
        views.setInt(R.id.plate, "setBackgroundResource", if (live) R.drawable.widget_plate else R.drawable.widget_plate_outline)
        views.setColorStateList(R.id.plate, "setBackgroundTintList", if (live) palette.live else palette.scheduled)
        val value = SpannableString(wait.value)
        if (live) value.setSpan(StyleSpan(Typeface.BOLD), 0, value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        views.setTextViewText(R.id.wait, value)
        views.setTextSize(R.id.wait, if (wait.unit == null) scale.clock else scale.wait)
        // Vide après une heure, l'unité garde sa place : c'est elle qui aligne le symbole.
        views.setTextViewText(R.id.unit, wait.unit.orEmpty())
        views.setTextSize(R.id.unit, scale.unit)
        views.show(R.id.realtime, live)
        views.show(R.id.scheduled, !live)
        val color = if (live) palette.onLive else palette.text
        views.setColor(R.id.wait, "setTextColor", color)
        views.setColor(R.id.unit, "setTextColor", color)
        views.setColorStateList(R.id.realtime, "setImageTintList", color)
        views.setColorStateList(R.id.scheduled, "setImageTintList", color)
    }

    /** Largeur commune aux plaques empilées, en dp : deux chiffres et « min », ou une heure et son symbole. */
    private fun plateWidth(scale: Scale, clocks: Boolean): Float {
        val metrics = context.resources.displayMetrics
        fun dp(sp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics) / metrics.density
        val minutes = 1.2f * dp(scale.wait) + 1.9f * dp(scale.unit) + PLATE_CHROME
        return if (clocks) maxOf(minutes, 2.65f * dp(scale.clock) + CLOCK_MARK + PLATE_CHROME) else minutes
    }

    private fun drawLine(views: RemoteViews, line: Line, scale: Float) {
        views.setViewLayoutWidth(R.id.line, TILE_WIDTH * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.line, TILE * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutWidth(R.id.line_mode, MODE_ICON * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.line_mode, MODE_ICON * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setColorStateList(R.id.line, "setBackgroundTintList", ColorStateList.valueOf(line.color))
        views.setImageViewResource(R.id.line_mode, line.mode.icon)
        views.setColorStateList(R.id.line_mode, "setImageTintList", ColorStateList.valueOf(line.textColor))
        views.setTextViewText(R.id.line_name, line.name)
        views.setTextColor(R.id.line_name, line.textColor)
        views.setTextViewTextSize(R.id.line_name, TypedValue.COMPLEX_UNIT_DIP, scale * if (line.name.length > 2) 12f else 15f)
    }

    private fun inflate(@LayoutRes layout: Int) = RemoteViews(context.packageName, layout)

    private fun RemoteViews.show(id: Int, visible: Boolean) =
        setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)

    private fun RemoteViews.setTextSize(id: Int, size: Float) =
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size)

    private companion object {
        /** Hauteur de l'en-tête en sp, marges au-dessus et au-dessous des cartes en dp ; voir `dimens.xml`. */
        const val HEADER = 42f
        const val BOTTOM = 7f

        /** Ce qui n'est pas du texte sur une ligne, en dp : marges et pastille. */
        const val ROW_CHROME = 108f

        /** Espace sous une carte, taille d'une pastille et distance au bord de la carte, en dp. */
        const val GAP = 3f
        const val TILE = 34f
        const val TILE_WIDTH = 44f
        const val MODE_ICON = 15f
        const val MIN_INSET = 4f
        const val MAX_INSET = 10f

        /** Marges d'une plaque, et symbole qui suit une heure, en dp. */
        const val PLATE_CHROME = 17f
        const val CLOCK_MARK = 13f

        /** Largeurs laissées aux textes. */
        const val NARROW = 0f
        const val MEDIUM = 164f
        const val WIDE = 218f

        /** Hauteur minimale d'une ligne, espace compris, puis hauteurs où l'attente peut grandir. */
        const val MIN_ROW = 43f
        const val MEDIUM_ROW = 56f
        const val LARGE_ROW = 78f
        const val HERO = 140f
        const val LARGE_HERO = 172f
        const val HUGE_HERO = 236f

        /** Mêmes seuils pour une cellule : sans, puis avec le passage suivant. */
        const val MIN_CELL = 50f
        const val DETAILED_CELL = 66f

        /** Cellule où deux grands chiffres et leur unité tiennent, en largeur puis en hauteur. */
        const val LARGE_CELL_WIDTH = 56f
        const val LARGE_CELL = 92f

        const val MAX_SIZES = 16
        const val MAX_WIDE_SIZES = 10
        const val MESSAGE_ID = 100

        /**
         * Gabarits proposés au système pour [count] destinations (16 au plus) : un par hauteur où
         * une ligne de plus, ou une taille de texte supérieure, devient possible.
         */
        fun frames(count: Int, fontScale: Float): List<Frame> {
            fun frames(width: Float, row: Float, larger: List<Float>, limit: Int): List<Frame> {
                val bodies = listOf(MIN_CELL) + (2..count).map { it * row } + larger.map { maxOf(count, 1) * it }
                return bodies.distinct().sorted().take(limit).map { Frame(width, it, count, fontScale) }
            }
            val growth = listOf(MEDIUM_ROW, LARGE_ROW) + if (count == 1) listOf(HERO, LARGE_HERO, HUGE_HERO) else emptyList()
            val wide = frames(WIDE, MIN_ROW, growth, MAX_WIDE_SIZES)
            val limit = (MAX_SIZES - wide.size) / 2
            return wide + frames(MEDIUM, MIN_ROW, growth, limit) +
                frames(NARROW, MIN_CELL, listOf(DETAILED_CELL), limit - 1) + Frame(LARGE_CELL_WIDTH, maxOf(count, 1) * LARGE_CELL, count, fontScale)
        }

        fun palette(theme: Theme) = when (theme) {
            Theme.SYSTEM -> Palette(
                page = R.color.page,
                card = R.color.card,
                header = R.color.header,
                onHeader = R.color.on_header,
                onHeaderAccent = R.color.on_header_accent,
                headerButton = R.color.header_button,
                onHeaderButton = R.color.on_header_button,
                text = R.color.text,
                secondary = R.color.text_secondary,
                live = R.color.live,
                onLive = R.color.on_live,
                scheduled = R.color.scheduled,
            )
            Theme.LIGHT -> Palette(
                page = R.color.page_light,
                card = R.color.card_light,
                header = R.color.header_light,
                onHeader = R.color.on_header_light,
                onHeaderAccent = R.color.on_header_accent_light,
                headerButton = R.color.header_button_light,
                onHeaderButton = R.color.on_header_button_light,
                text = R.color.text_light,
                secondary = R.color.text_secondary_light,
                live = R.color.live_light,
                onLive = R.color.on_live_light,
                scheduled = R.color.scheduled_light,
            )
            Theme.DARK -> Palette(
                page = R.color.page_dark,
                card = R.color.card_dark,
                header = R.color.header_dark,
                onHeader = R.color.on_header_dark,
                onHeaderAccent = R.color.on_header_accent_dark,
                headerButton = R.color.header_button_dark,
                onHeaderButton = R.color.on_header_button_dark,
                text = R.color.text_dark,
                secondary = R.color.text_secondary_dark,
                live = R.color.live_dark,
                onLive = R.color.on_live_dark,
                scheduled = R.color.scheduled_dark,
            )
        }
    }
}

/** Icône qui distingue le bus du tramway. */
val Mode.icon: Int get() = if (this == Mode.TRAM) R.drawable.ic_tram else R.drawable.ic_bus
