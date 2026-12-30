package fr.tramreims.live

import android.app.Notification
import android.app.Notification.Metric
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.annotation.DrawableRes
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.emptyMessage
import fr.tramreims.engine.soonest
import fr.tramreims.engine.summary
import fr.tramreims.gtfs.Names
import fr.tramreims.model.Direction
import fr.tramreims.model.Mode
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.ui.MainActivity
import fr.tramreims.widget.icon
import java.time.Duration
import java.time.Instant

/**
 * Notification du suivi en direct, au format natif « Metric » d'Android 17.
 *
 * Un passage en temps réel est affiché comme un compte à rebours, entretenu par le système
 * lui-même ; un passage théorique est affiché comme une heure. Les deux ne peuvent pas être
 * confondus.
 */
class LiveNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var shown: Content? = null

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.live), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.live_channel_description)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    /** Contenu affiché, comparable pour ne republier la notification que si elle change. */
    data class Content(
        @param:DrawableRes val icon: Int,
        val title: String,
        val source: String?,
        val message: String?,
        val metrics: List<Metric>,
        /** Mise en avant (« Live Update »), réservée à l'écran de verrouillage allumé. */
        val promoted: Boolean,
    ) {
        companion object {
            private const val MAX_METRICS = 3
            private val COUNTDOWN_LIMIT = Duration.ofHours(1)

            fun of(context: Context, state: TramState, now: Instant, screenOn: Boolean, locked: Boolean): Content {
                val board = state.board
                val rows = board?.summary().orEmpty()
                val severalLines = rows.distinctBy { it.direction.line }.size > 1
                fun label(direction: Direction): String {
                    val destination = Names.shorten(direction.destination)
                    return if (severalLines) "${direction.line.name} $destination" else destination
                }
                val passages: List<Pair<String, Passage>> = if (rows.size == 1) {
                    // Une seule destination : la place libre sert aux passages suivants.
                    val upcoming = board!!.directions.first { it.direction == rows[0].direction }.upcoming
                    upcoming.take(MAX_METRICS).mapIndexed { index, passage ->
                        (if (index == 0) label(passage.direction) else context.getString(R.string.next)) to passage
                    }
                } else {
                    rows.soonest(MAX_METRICS).map { label(it.direction) to it.first }
                }
                return Content(
                    icon = (rows.firstOrNull()?.direction?.line?.mode ?: Mode.TRAM).icon,
                    title = state.favorite?.name ?: context.getString(R.string.app_name),
                    source = when {
                        board == null -> null
                        board.realtimeAvailable -> state.refreshedAt?.let {
                            context.getString(R.string.realtime_header, WaitTime.clockTime(it, state.zone))
                        }
                        else -> context.getString(R.string.theoretical_header)
                    },
                    message = state.emptyMessage(passages.isEmpty())?.let(context::getString),
                    metrics = passages.map { (label, passage) -> metric(label, passage, state, now, screenOn) },
                    promoted = screenOn && locked,
                )
            }

            private fun metric(label: String, passage: Passage, state: TramState, now: Instant, screenOn: Boolean): Metric {
                val live = passage.status == PassageStatus.REALTIME
                val remaining = Duration.between(now, passage.expected)
                val value = when {
                    // Écran éteint, rien n'est actualisé : une heure reste juste, pas un compte à rebours.
                    !screenOn || !live || remaining >= COUNTDOWN_LIMIT ->
                        Metric.FixedTime(passage.expected.atZone(state.zone).toLocalTime())
                    remaining <= Duration.ZERO ->
                        Metric.FixedText(WaitTime.until(passage.expected, now, state.zone).toString())
                    else -> Metric.TimeDifference.forTimer(passage.expected, Metric.TimeDifference.FORMAT_ADAPTIVE)
                }
                val style = if (live) Notification.SEMANTIC_STYLE_INFO else Notification.SEMANTIC_STYLE_UNSPECIFIED
                return Metric(value, label, style)
            }
        }
    }

    fun show(content: Content) {
        if (content != shown) manager.notify(ID, build(content))
    }

    fun build(content: Content): Notification {
        shown = content
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(content.icon)
            .setContentTitle(content.title)
            .setContentText(content.message)
            .setSubText(content.source)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            // Balayer la notification arrête le suivi : rien ne tourne à l'insu de l'utilisateur.
            .setDeleteIntent(stopIntent())
            .addAction(action(R.string.refresh, refreshIntent()))
            .addAction(action(R.string.live_stop, stopIntent()))
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED)
            .setRequestPromotedOngoing(content.promoted)
        if (content.metrics.isNotEmpty()) {
            builder.setStyle(
                Notification.MetricStyle()
                    .setMetrics(content.metrics)
                    // Pas de pastille dans la barre d'état : l'information reste sur l'écran de verrouillage.
                    .setCriticalMetric(Notification.MetricStyle.METRIC_INDEX_NONE),
            )
        }
        return builder.build()
    }

    private fun action(label: Int, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_refresh), context.getString(label), intent)
            .build()

    private fun refreshIntent() = PendingIntent.getForegroundService(
        context, 0, LiveService.refreshIntent(context), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent() = PendingIntent.getService(
        context, 0, LiveService.stopIntent(context), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ID = 1
        private const val CHANNEL = "suivi_en_direct"
    }
}
