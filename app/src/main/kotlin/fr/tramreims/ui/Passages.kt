package fr.tramreims.ui

import android.content.res.Resources
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import java.time.ZoneId
import kotlin.math.floor
import kotlinx.coroutines.launch

/** Passages montrés sur une carte dépliée, et parmi eux sur une carte repliée. */
private const val DETAILED_PASSAGES = 6
private const val PASSAGES = 3

/** Au-delà, l'arrêt est un pôle d'échanges : les cartes se resserrent. */
private const val FEW_DIRECTIONS = 4

/** Agrandissement des caractères à partir duquel la plaque passe toujours sous la destination. */
private const val LARGE_FONT = 1.5f

/** Marges d'une carte autour de la pastille, de la destination et de la plaque. */
private val CARD_CHROME = 48.dp

/** Bandeau d'un arrêt : nom, origine des horaires, actualisation, puis [choosers] et, pour un favori, directions. */
@Composable
fun StopHeader(
    name: String,
    stationId: String,
    state: TramState,
    actions: MainActions,
    onDirections: (stationId: String) -> Unit,
    choosers: @Composable () -> Unit = {},
) {
    val board = state.boardOf(stationId)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).heightIn(min = 60.dp)) {
            // Un autre arrêt : son nom monte prendre la place du précédent.
            AnimatedContent(
                targetState = name,
                transitionSpec = {
                    (slideInVertically(Motion.component()) { it / 3 } + fadeIn(tween(Motion.VALUE, Motion.MICRO / 2, LinearOutSlowInEasing))) togetherWith
                        (slideOutVertically(Motion.component()) { -it / 3 } + fadeOut(tween(Motion.MICRO))) using
                        SizeTransform(clip = false) { _, _ -> Motion.component() }
                },
                label = "arrêt",
            ) { HeaderTitle(it) }
            AnimatedVisibility(board != null, enter = Motion.open, exit = Motion.close, label = "origine") {
                if (board != null) SourceLabel(state, board)
            }
        }
        RefreshButton(state.refreshing) { actions.refresh() }
    }
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choosers()
        state.directionChoice(stationId)?.let { (favorite, station) ->
            DirectionChooser(favorite, station) { onDirections(stationId) }
        }
    }
}

/** Actualisation : la flèche tourne tant que les horaires se font attendre. */
@Composable
private fun RefreshButton(refreshing: Boolean, onClick: () -> Unit) {
    val colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = Brand.headerButton,
        contentColor = Brand.onHeaderButton,
        disabledContainerColor = Brand.headerButton,
        disabledContentColor = Brand.onHeaderButton,
    )
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    val pulse = LocalPulse.current
    var taps by remember { mutableIntStateOf(0) }
    val angle = rememberSpin(refreshing, taps)
    // Animations réduites, la flèche ne tourne pas : c'est elle qui, estompée, montre l'actualisation en cours.
    val presence = animateFloatAsState(if (refreshing) 0.6f else 1f, Motion.value(), label = "actualisation")
    FilledIconButton(
        onClick = {
            taps++
            haptics.tapped()
            pulse?.emit()
            onClick()
        },
        modifier = Modifier.onPlaced { pulse?.button = it }.pressed(interactions, Press.BUTTON).size(52.dp),
        enabled = !refreshing,
        shape = Brand.plateShape,
        colors = colors,
        interactionSource = interactions,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_refresh),
            contentDescription = stringResource(if (refreshing) R.string.refreshing else R.string.refresh),
            modifier = Modifier.graphicsLayer {
                rotationZ = angle()
                alpha = presence.value
            },
        )
    }
}

/**
 * Angle d'une flèche qui s'élance dès l'appui ([taps]), tourne tant que [active] est vrai, puis finit son tour
 * en ralentissant. Un tour au moins est complet : le geste se voit même si la réponse est immédiate.
 */
@Composable
private fun rememberSpin(active: Boolean, taps: Int): () -> Float {
    val angle = remember { mutableFloatStateOf(0f) }
    var answered by remember { mutableIntStateOf(taps) }
    LaunchedEffect(active, taps) {
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale == 0f) return@LaunchedEffect
        if (active) {
            val start = withFrameMillis { it }
            var last = start
            val launched = angle.floatValue > 0f
            while (true) {
                withInfiniteAnimationFrameMillis { now ->
                    val momentum = if (launched) 1f else ((now - start) / (Motion.COMPONENT * scale)).coerceAtMost(1f)
                    angle.floatValue += momentum * (now - last) / (TURN * scale) * 360f
                    last = now
                }
            }
        }
        if (angle.floatValue == 0f && answered == taps) return@LaunchedEffect
        val end = (floor(angle.floatValue / 360f) + 1f) * 360f
        animate(angle.floatValue, end, animationSpec = tween(TURN, easing = Motion.enter)) { value, _ -> angle.floatValue = value }
        angle.floatValue = 0f
        answered = taps
    }
    return angle::floatValue
}

/** Durée d'un tour de la flèche. */
private const val TURN = 900

/** Origine des horaires affichés : temps réel, avec l'heure d'actualisation, ou grille théorique. */
@Composable
private fun SourceLabel(state: TramState, board: DepartureBoard) {
    val live = board.realtimeAvailable
    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(live, transitionSpec = { Motion.swap() }, label = "origine") { PassageMark(it, 14.dp, Brand.onHeaderAccent) }
        FadingText(
            text = when {
                live -> stringResource(
                    R.string.realtime_header,
                    state.refreshedAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty(),
                )
                state.issue == Issue.REALTIME_UNAVAILABLE -> stringResource(R.string.realtime_unavailable)
                else -> stringResource(R.string.theoretical_header)
            },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Contenu qui s'actualise en le tirant vers le bas. */
@Composable
fun Refreshable(actions: MainActions, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var pulled by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            haptics.tapped()
            scope.launch {
                pulled = true
                actions.refresh().join()
                pulled = false
            }
        },
        content = { content() },
    )
}

/**
 * Ce qu'une carte montre, prêt à afficher. Les horaires sont recalculés toutes les quelques secondes, mais une
 * carte n'est recomposée que si l'un de ces textes change.
 */
@Immutable
private data class DirectionView(
    val direction: Direction,
    /** Premier passage, sur la plaque ; null s'il n'y en a plus. */
    val first: PassageView?,
    val overview: List<Note>,
    val passages: List<PassageView>,
) {
    val key = "${direction.line.id} ${direction.destination}"
}

@Immutable
private data class PassageView(
    val trip: String,
    val wait: WaitTime,
    val live: Boolean,
    val cancelled: Boolean,
    val clock: String,
    val status: String,
)

/** Une ligne sous la destination, reconnue d'une fois sur l'autre par sa [key]. */
@Immutable
private data class Note(val key: String, val text: String, val error: Boolean = false)

/** Prochains passages, une carte par ligne et destination ; toucher une carte la détaille. */
@Composable
fun Passages(board: DepartureBoard, zone: ZoneId) {
    val resources = LocalResources.current
    val cards = remember(board, zone, resources) {
        val writer = PassageWriter(resources, Wording(resources, board.computedAt, zone), board, zone)
        board.directions.map(writer::view)
    }
    val arriving = rememberFirstAppearance()
    BoxWithConstraints {
        val preferred = if (cards.size <= FEW_DIRECTIONS) PlateSize.LARGE else PlateSize.MEDIUM
        val size = plateBeside(cards.map { it.direction.destination }, maxWidth, preferred)
        LivingColumn(cards, { it.key }) { card, index, _ ->
            DirectionCard(
                view = card,
                size = size ?: PlateSize.LARGE,
                stacked = size == null,
                modifier = Modifier.arriving(index, arriving).padding(bottom = CARD_GAP),
            )
        }
    }
}

/**
 * Taille de plaque qui laisse à côté d'elle la place d'écrire chaque mot en entier ; null s'il n'y en a pas,
 * petit écran ou très grands caractères : la plaque passe alors sous la destination.
 */
@Composable
private fun plateBeside(destinations: List<String>, width: Dp, preferred: PlateSize): PlateSize? {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val density = LocalDensity.current
    val scale = badgeScale
    return remember(destinations, width, preferred, style, density, scale) {
        val words = destinations.flatMap { it.split(' ', '-') }.distinct()
        with(density) {
            val longest = words.maxOf { measurer.measure(it, style).size.width }.toDp()
            // Très agrandis, les autres textes rattraperaient une petite plaque : l'attente doit rester la plus visible.
            val sizes = if (fontScale < LARGE_FONT) listOf(preferred, PlateSize.MEDIUM) else emptyList()
            sizes.firstOrNull { width - CARD_CHROME - 50.dp * scale - it.textWidth(this) >= longest }
        }
    }
}

@Composable
private fun DirectionCard(view: DirectionView, size: PlateSize, stacked: Boolean, modifier: Modifier = Modifier) {
    var detailed by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (detailed) R.string.detailed else R.string.folded)
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    val plate: (@Composable (Modifier) -> Unit)? = view.first?.let { first ->
        { WaitPlate(first.wait, first.live, first.trip, size, it) }
    }
    Surface(
        onClick = {
            detailed = !detailed
            haptics.picked()
        },
        modifier = modifier.pressed(interactions, Press.CARD).fillMaxWidth().semantics { stateDescription = state },
        shape = Brand.cardShape,
        color = Brand.card,
        interactionSource = interactions,
    ) {
        Column(Modifier.padding(dimensionResource(R.dimen.plate_inset))) {
            PlateRow(plate.takeIf { !stacked }) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    LineTile(view.direction.line)
                    Column(Modifier.weight(1f)) {
                        Text(view.direction.destination, style = MaterialTheme.typography.titleMedium)
                        // Une carte dépliée dit la même chose plus en détail : l'aperçu lui cède la place.
                        AnimatedVisibility(!detailed, enter = Motion.open, exit = Motion.close, label = "aperçu") {
                            LivingColumn(view.overview, Note::key) { note, _, _ -> Overview(note) }
                        }
                    }
                }
            }
            if (stacked) plate?.invoke(Modifier.fillMaxWidth())
            AnimatedVisibility(detailed, enter = Motion.open, exit = Motion.close, label = "détail") {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)) {
                    HorizontalDivider(color = Brand.line)
                    LivingColumn(view.passages, PassageView::trip) { passage, _, _ -> PassageLine(passage) }
                }
            }
        }
    }
}

/**
 * Place [plate] à droite du contenu, sur toute sa hauteur, même pendant que celle-ci change : une rangée
 * ordinaire se réglerait d'emblée sur la hauteur finale, et la carte sauterait.
 */
@Composable
private fun PlateRow(plate: (@Composable (Modifier) -> Unit)?, content: @Composable () -> Unit) = Layout(
    contents = listOf(content, { if (plate != null) plate(Modifier) }),
) { (contents, plates), constraints ->
    val beside = plates.firstOrNull()
    val side = beside?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
    val texts = contents.first().measure(Constraints.fixedWidth(constraints.maxWidth - side))
    val height = maxOf(texts.height, beside?.minIntrinsicHeight(side) ?: 0)
    val shown = beside?.measure(Constraints.fixed(side, height))
    layout(constraints.maxWidth, height) {
        texts.placeRelative(0, (height - texts.height) / 2)
        shown?.placeRelative(constraints.maxWidth - side, 0)
    }
}

@Composable
private fun Overview(note: Note) = FadingText(
    text = note.text,
    modifier = Modifier.padding(top = 2.dp),
    style = MaterialTheme.typography.bodyMedium.let { if (note.error) it.copy(fontWeight = FontWeight.SemiBold) else it },
    color = if (note.error) Brand.error else Brand.textSecondary,
)

/** Attente, heure et état. Les colonnes suivent la taille des caractères ; faute de place, l'état passe dessous. */
@Composable
private fun PassageLine(passage: PassageView) {
    val typography = MaterialTheme.typography
    val ink = Brand.text
    val (waitWidth, clockWidth) = with(LocalDensity.current) { 74.sp.toDp() to 60.sp.toDp() }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) {},
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(waitWidth)) {
            RollingText(
                text = if (passage.cancelled) "—" else passage.wait.toString(),
                style = waitStyle(20.sp, passage.live),
                color = { ink },
            )
        }
        Box(Modifier.width(clockWidth)) {
            FadingText(
                text = if (passage.wait.unit == null && !passage.cancelled) "" else passage.clock,
                style = typography.bodyLarge.copy(textDecoration = if (passage.cancelled) TextDecoration.LineThrough else null),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!passage.cancelled) PassageMark(passage.live, 11.dp, Brand.text, Modifier.padding(end = 6.dp))
            FadingText(
                text = passage.status,
                style = typography.bodyMedium,
                color = if (passage.cancelled) Brand.error else Brand.textSecondary,
            )
        }
    }
}

/** Écrit les textes d'une carte à partir de ses passages. */
private class PassageWriter(
    private val resources: Resources,
    private val wording: Wording,
    private val board: DepartureBoard,
    private val zone: ZoneId,
) {
    fun view(passages: DirectionPassages): DirectionView {
        val upcoming = passages.upcoming
        return DirectionView(
            direction = passages.direction,
            first = upcoming.firstOrNull()?.let(::view),
            overview = overview(passages, upcoming),
            passages = passages.passages.take(DETAILED_PASSAGES).map(::view),
        )
    }

    private fun view(passage: Passage) = PassageView(
        // La même course revient chaque jour : son heure prévue la distingue de celle du lendemain.
        trip = "${passage.tripId} ${passage.scheduled ?: ""}",
        wait = wording.wait(passage),
        live = passage.status == PassageStatus.REALTIME,
        cancelled = passage.status == PassageStatus.CANCELLED,
        clock = clock(passage),
        status = status(passage),
    )

    /** L'essentiel sur les passages d'une carte repliée : ponctualité du premier, suivants, suppressions. */
    private fun overview(passages: DirectionPassages, upcoming: List<Passage>): List<Note> = buildList {
        val first = upcoming.firstOrNull()
        if (first != null) {
            // Au-delà d'une heure, l'attente est déjà donnée sous forme d'heure.
            val clock = clock(first).takeIf { wording.wait(first).unit != null }
            // Sans temps réel, l'en-tête annonce déjà que tout est théorique.
            val status = status(first).takeIf { board.realtimeAvailable || wording.isTomorrow(first) }
            add(Note("premier", listOfNotNull(clock, status).joinToString(" · ")))
        }
        val following = upcoming.take(PASSAGES).drop(1)
        if (following.isNotEmpty()) {
            // Un retour à la ligne ne doit pas séparer un nombre de son unité.
            add(Note("suivants", wording.following(following, announceTheoretical = board.realtimeAvailable).replace(" min", "\u00A0min")))
        }
        // Une suppression n'est signalée d'emblée que si elle concerne les passages montrés.
        val horizon = upcoming.getOrNull(PASSAGES - 1)?.expected
        passages.passages
            .filter { it.status == PassageStatus.CANCELLED && (horizon == null || it.expected <= horizon) }
            .take(PASSAGES)
            .forEach { add(Note(it.tripId, "${clock(it)} · ${status(it)}", error = true)) }
    }.filter { it.text.isNotEmpty() }

    private fun clock(passage: Passage): String = WaitTime.clockTime(
        if (passage.status == PassageStatus.CANCELLED) passage.scheduled ?: passage.expected else passage.expected,
        zone,
    )

    private fun status(passage: Passage): String {
        val delay = passage.delayMinutes
        val status = when (passage.status) {
            PassageStatus.CANCELLED -> resources.getString(R.string.cancelled)
            PassageStatus.SCHEDULED -> resources.getString(R.string.theoretical)
            PassageStatus.REALTIME -> when {
                passage.scheduled == null -> resources.getString(R.string.realtime)
                delay > 0 -> resources.getString(R.string.late, delay)
                delay < 0 -> resources.getString(R.string.early, -delay)
                else -> resources.getString(R.string.on_time)
            }
        }
        return if (wording.isTomorrow(passage)) "${resources.getString(R.string.tomorrow)} · $status" else status
    }
}
