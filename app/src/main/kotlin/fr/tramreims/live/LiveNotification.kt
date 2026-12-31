package fr.tramreims.live

import android.app.Notification
import android.app.Notification.Metric
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.CINNAMON_BUN
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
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
 * Notification du suivi en direct.
 *
 * Un passage en temps réel est affiché comme une attente, un passage théorique comme une heure : les
 * deux ne peuvent pas être confondus. Android 17 présente chaque passage en colonne et entretient
 * lui-même le compte à rebours ; les versions antérieures reçoivent les mêmes informations en texte.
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
        val entries: List<Entry>,
        /** Vrai si [source] annonce du temps réel : chaque passage théorique doit alors être signalé. */
        val mixed: Boolean,
        /** Mise en avant (« Live Update »), réservée à l'écran de verrouillage allumé. */
        val promoted: Boolean,
    ) {
        companion object {
            private const val MAX_ENTRIES = 3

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
                    upcoming.take(MAX_ENTRIES).mapIndexed { index, passage ->
                        (if (index == 0) label(passage.direction) else context.getString(R.string.next)) to passage
                    }
                } else {
                    rows.soonest(MAX_ENTRIES).map { label(it.direction) to it.first }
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
                    entries = passages.map { (label, passage) -> entry(label, passage, state, now, screenOn) },
                    mixed = board?.realtimeAvailable == true,
                    promoted = screenOn && locked,
                )
            }

            private fun entry(label: String, passage: Passage, state: TramState, now: Instant, screenOn: Boolean): Entry {
                val live = passage.status == PassageStatus.REALTIME
                // Écran éteint, rien n'est actualisé : une heure reste juste, pas un nombre de minutes.
                val wait = if (live && screenOn) {
                    WaitTime.until(passage.expected, now, state.zone)
                } else {
                    WaitTime.atClock(passage.expected, state.zone)
                }
                // La dernière minute n'est pas décomptée : une seconde près serait une fausse précision.
                val counted = SDK_INT >= CINNAMON_BUN && wait.unit != null &&
                    Duration.between(now, passage.expected) >= Duration.ofMinutes(1)
                return Entry(label, if (counted) "" else wait.toString(), live, passage.expected.takeIf { counted })
            }
        }
    }

    /** Un passage : [text], ou un compte à rebours jusqu'à [countdown] quand le système sait l'entretenir. */
    data class Entry(val label: String, val text: String, val live: Boolean, val countdown: Instant? = null)

    fun show(content: Content) {
        if (content != shown) manager.notify(ID, build(content))
    }

    fun build(content: Content): Notification {
        shown = content
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(content.icon)
            .setColor(context.getColor(R.color.live))
            .setContentTitle(content.title)
            .setContentText(content.message ?: content.entries.joinToString(" · ") { summary(it, content.mixed) })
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
            // Sans effet avant Android 16 QPR2, qui a introduit cette mise en avant.
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, content.promoted) })
        if (content.entries.isNotEmpty()) {
            builder.setStyle(if (SDK_INT >= CINNAMON_BUN) columns(content) else lines(content))
        }
        return builder.build()
    }

    @RequiresApi(CINNAMON_BUN)
    private fun columns(content: Content): Notification.Style {
        val metrics = content.entries.map { entry ->
            val value = entry.countdown
                ?.let { Metric.TimeDifference.forTimer(it, Metric.TimeDifference.FORMAT_ADAPTIVE) }
                ?: Metric.FixedText(entry.text, if (content.mixed && !entry.live) abbreviated else null)
            val style = if (entry.live) Notification.SEMANTIC_STYLE_INFO else Notification.SEMANTIC_STYLE_UNSPECIFIED
            Metric(value, entry.label, style)
        }
        return Notification.MetricStyle()
            .setMetrics(metrics)
            // Pas de pastille dans la barre d'état : l'information reste sur l'écran de verrouillage.
            .setCriticalMetric(Notification.MetricStyle.METRIC_INDEX_NONE)
    }

    private val abbreviated get() = context.getString(R.string.theoretical_abbreviated)

    /** Un passage dans la notification repliée ; un compte à rebours n'y a pas de texte. */
    private fun summary(entry: Entry, mixed: Boolean): String =
        listOf(entry.label, entry.text, if (mixed && !entry.live) "($abbreviated)" else "").filter { it.isNotEmpty() }.joinToString(" ")

    private fun lines(content: Content): Notification.Style {
        val lines = content.entries.map { entry ->
            val template = if (entry.live || !content.mixed) R.string.live_entry else R.string.live_entry_theoretical
            context.getString(template, entry.label, entry.text)
        }
        return Notification.BigTextStyle().bigText(lines.joinToString("\n"))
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

        /** Même valeur que `Notification.EXTRA_REQUEST_PROMOTED_ONGOING`, déclarée depuis Android 16 QPR2. */
        private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    }
}
