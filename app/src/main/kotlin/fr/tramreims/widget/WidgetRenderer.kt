package fr.tramreims.widget

import android.app.PendingIntent
import android.content.Context
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.SummaryRow
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.engine.summary
import fr.tramreims.gtfs.Destinations
import fr.tramreims.model.PassageStatus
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
    private val onOpen: PendingIntent,
    private val onRefresh: PendingIntent,
) {
    /**
     * @param countdown vrai pour des minutes restantes, faux pour des heures de passage (écran
     * éteint : le widget ne sera pas redessiné avant le prochain réveil du téléphone).
     */
    fun render(state: TramState, now: Instant, countdown: Boolean): RemoteViews {
        val rows = state.board?.summary().orEmpty()
        val wording = Wording(context.resources, now, state.zone, countdown)
        return RemoteViews(SIZES.associateWith { draw(Frame(it, rows.size), state, rows, wording) })
    }

    /** Ce que permet un gabarit donné (en dp) pour [available] destinations. */
    private class Frame(size: SizeF, available: Int) {
        private val body = size.height - CHROME

        /** Deux cellules de large : une seule information par ligne. */
        val narrow = size.width < MEDIUM

        /** Noms et mentions abrégés. */
        val short = size.width < WIDE

        /** Pas assez haut pour deux lignes : les destinations passent côte à côte. */
        val columns = !narrow && available > 1 && body < 2 * MIN_ROW

        val rowCount: Int =
            (if (columns) COLUMNS else (body / MIN_ROW).toInt().coerceAtLeast(1)).coerceAtMost(available)

        /** Les textes grandissent quand chaque ligne dispose de plus de hauteur. */
        val scale: Scale = (body / rowCount.coerceAtLeast(1)).let { rowHeight ->
            when {
                narrow -> Scale.TINY
                short -> Scale.SMALL
                else -> Scale.entries.last { rowHeight >= it.minRowHeight }
            }
        }
    }

    /** Tailles de texte, en sp. L'attente domine toujours nettement le reste. */
    private enum class Scale(
        val minRowHeight: Float,
        val destination: Float,
        val detail: Float,
        val wait: Float,
        val unit: Float,
        /** Une heure (« 05:12 ») est plus large qu'un nombre de minutes. */
        val clock: Float,
    ) {
        TINY(0f, 14f, 12f, 26f, 13f, 22f),
        SMALL(0f, 15f, 12f, 28f, 14f, 26f),
        MEDIUM(56f, 16f, 13f, 36f, 16f, 32f),
        LARGE(78f, 18f, 14f, 48f, 20f, 36f),
    }

    private fun draw(frame: Frame, state: TramState, rows: List<SummaryRow>, wording: Wording): RemoteViews {
        val views = inflate(if (frame.columns) R.layout.widget_columns else R.layout.widget_rows)
        drawHeader(views, frame, state)
        views.removeAllViews(R.id.content)
        val message = message(state, rows)
        if (message != null) {
            val text = inflate(R.layout.widget_message)
            text.setTextViewText(R.id.message, message)
            views.addStableView(R.id.content, text, MESSAGE_ID)
        } else {
            rows.take(frame.rowCount).forEachIndexed { index, row ->
                views.addStableView(R.id.content, drawRow(frame, state, row, wording), index)
            }
        }
        views.setOnClickPendingIntent(android.R.id.background, onOpen)
        views.setOnClickPendingIntent(R.id.refresh, onRefresh)
        return views
    }

    private fun drawHeader(views: RemoteViews, frame: Frame, state: TramState) {
        views.show(R.id.icon, !frame.narrow)
        views.setTextViewText(R.id.stop, if (frame.short) state.stop.shortName else state.stop.displayName)
        val realtime = state.board?.realtimeAvailable == true
        val updated = when {
            state.board == null -> ""
            realtime -> state.realtimeAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty()
            frame.narrow -> ""
            frame.short -> context.getString(R.string.theoretical_header_short)
            else -> context.getString(R.string.theoretical_header)
        }
        views.setTextViewText(R.id.updated, updated)
        views.setContentDescription(
            R.id.updated,
            if (realtime) context.getString(R.string.spoken_updated, updated) else null,
        )
        views.show(R.id.updated, updated.isNotEmpty())
        views.setViewVisibility(R.id.refresh, if (state.refreshing) View.INVISIBLE else View.VISIBLE)
        views.show(R.id.progress, state.refreshing)
    }

    private fun drawRow(frame: Frame, state: TramState, row: SummaryRow, wording: Wording): RemoteViews {
        val views = inflate(if (frame.columns) R.layout.widget_column else R.layout.widget_row)
        val short = frame.short || frame.columns
        views.setTextViewText(R.id.destination, if (short) Destinations.shorten(row.destination) else row.destination)

        val wait = wording.wait(row.first)
        views.setTextViewText(R.id.wait, wait.value)
        views.setTextViewText(R.id.unit, wait.unit.orEmpty())
        views.show(R.id.unit, wait.unit != null)

        // L'en-tête étroit n'a pas la place d'annoncer des horaires théoriques.
        val announce = state.board?.realtimeAvailable == true || frame.narrow
        val live = row.first.status == PassageStatus.REALTIME
        val detail = when {
            !frame.columns -> wording.detail(row, announceTheoretical = announce, short = frame.short)
            announce && !live -> context.getString(R.string.theoretical)
            else -> ""
        }
        views.setTextViewText(R.id.detail, detail)
        views.show(R.id.detail, detail.isNotEmpty())
        if (!frame.columns) {
            views.setTextSize(R.id.destination, frame.scale.destination)
            views.setTextSize(R.id.detail, frame.scale.detail)
            views.setTextSize(R.id.wait, if (wait.unit == null) frame.scale.clock else frame.scale.wait)
            views.setTextSize(R.id.unit, frame.scale.unit)
        }

        // Temps réel : couleur d'accent et ondes. Théorique : couleur neutre, sans symbole.
        val color = if (live) R.color.widget_realtime else R.color.widget_text
        views.setColor(R.id.wait, "setTextColor", color)
        views.setColor(R.id.unit, "setTextColor", color)
        views.show(R.id.realtime, live && !frame.narrow)
        views.setContentDescription(R.id.row, wording.spoken(row))
        return views
    }

    private fun message(state: TramState, rows: List<SummaryRow>): String? = when {
        state.board == null && state.refreshing -> context.getString(R.string.loading)
        state.board == null -> context.getString(R.string.no_timetable)
        rows.isNotEmpty() -> null
        state.issue == Issue.TIMETABLE_EXPIRED -> context.getString(R.string.timetable_expired)
        else -> context.getString(R.string.no_departure)
    }

    private fun inflate(@LayoutRes layout: Int) = RemoteViews(context.packageName, layout)

    private fun RemoteViews.show(id: Int, visible: Boolean) =
        setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)

    private fun RemoteViews.setTextSize(id: Int, size: Float) =
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size)

    private companion object {
        /** En-tête et marge basse ; voir `dimens.xml`. */
        const val CHROME = 52f
        const val MIN_ROW = 42f
        const val MEDIUM = 220f
        const val WIDE = 330f
        const val COLUMNS = 2
        const val MESSAGE_ID = 100

        /**
         * Gabarits proposés au système (16 au plus). Chaque hauteur correspond au seuil où une
         * ligne de plus, ou une taille de texte supérieure, devient possible.
         */
        val SIZES: List<SizeF> =
            listOf(100f, MEDIUM).flatMap { width -> listOf(100f, 136f, 178f, 220f).map { SizeF(width, it) } } +
                listOf(100f, 108f, 136f, 164f, 178f, 208f, 220f, 286f).map { SizeF(WIDE, it) }
    }
}
