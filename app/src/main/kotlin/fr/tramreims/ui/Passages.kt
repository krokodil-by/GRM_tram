package fr.tramreims.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import java.time.ZoneId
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
        Column(Modifier.weight(1f).heightIn(min = 60.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HeaderTitle(name)
            if (board != null) SourceLabel(state, board)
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

@Composable
private fun RefreshButton(refreshing: Boolean, onClick: () -> Unit) {
    val colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = Brand.headerButton,
        contentColor = Brand.onHeaderButton,
        disabledContainerColor = Brand.headerButton,
        disabledContentColor = Brand.onHeaderButton,
    )
    FilledIconButton(onClick, Modifier.size(52.dp), enabled = !refreshing, shape = Brand.plateShape, colors = colors) {
        if (refreshing) {
            CircularProgressIndicator(Modifier.size(24.dp), color = Brand.onHeaderButton, strokeWidth = 3.dp)
        } else {
            Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh))
        }
    }
}

/** Origine des horaires affichés : temps réel, avec l'heure d'actualisation, ou grille théorique. */
@Composable
private fun SourceLabel(state: TramState, board: DepartureBoard) {
    val live = board.realtimeAvailable
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        PassageMark(live, 14.dp, Brand.onHeaderAccent)
        Text(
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
    var pulled by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            scope.launch {
                pulled = true
                actions.refresh().join()
                pulled = false
            }
        },
        content = { content() },
    )
}

/** Prochains passages, une carte par ligne et destination ; toucher une carte la détaille. */
@Composable
fun Passages(board: DepartureBoard, zone: ZoneId) {
    val wording = Wording(LocalResources.current, board.computedAt, zone)
    BoxWithConstraints {
        val preferred = if (board.directions.size <= FEW_DIRECTIONS) PlateSize.LARGE else PlateSize.MEDIUM
        val size = plateBeside(board, maxWidth, preferred)
        Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
            board.directions.forEach { passages ->
                key(passages.direction) {
                    DirectionCard(passages, board, wording, zone, size ?: PlateSize.LARGE, stacked = size == null)
                }
            }
        }
    }
}

/**
 * Taille de plaque qui laisse à côté d'elle la place d'écrire chaque mot en entier ; null s'il n'y en a pas,
 * petit écran ou très grands caractères : la plaque passe alors sous la destination.
 */
@Composable
private fun plateBeside(board: DepartureBoard, width: Dp, preferred: PlateSize): PlateSize? {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val density = LocalDensity.current
    val scale = badgeScale
    return remember(board, width, preferred, style, density, scale) {
        val words = board.directions.flatMap { it.direction.destination.split(' ', '-') }.distinct()
        with(density) {
            val longest = words.maxOf { measurer.measure(it, style).size.width }.toDp()
            // Très agrandis, les autres textes rattraperaient une petite plaque : l'attente doit rester la plus visible.
            val sizes = if (fontScale < LARGE_FONT) listOf(preferred, PlateSize.MEDIUM) else emptyList()
            sizes.firstOrNull { width - CARD_CHROME - 50.dp * scale - it.textWidth(this) >= longest }
        }
    }
}

@Composable
private fun DirectionCard(
    passages: DirectionPassages,
    board: DepartureBoard,
    wording: Wording,
    zone: ZoneId,
    size: PlateSize,
    stacked: Boolean,
) {
    var detailed by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (detailed) R.string.detailed else R.string.folded)
    val upcoming = passages.upcoming
    val first = upcoming.firstOrNull()
    Surface(
        onClick = { detailed = !detailed },
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
        shape = Brand.cardShape,
        color = Brand.card,
    ) {
        Column(Modifier.animateContentSize().padding(dimensionResource(R.dimen.plate_inset))) {
            // La plaque occupe toute la hauteur de la carte.
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    LineTile(passages.direction.line)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(passages.direction.destination, style = MaterialTheme.typography.titleMedium)
                        if (!detailed) Overview(passages, upcoming, board, wording, zone)
                    }
                }
                if (first != null && !stacked) WaitPlate(first, wording, size, Modifier.fillMaxHeight())
            }
            if (first != null && stacked) WaitPlate(first, wording, size, Modifier.fillMaxWidth())
            if (detailed) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = Brand.line)
                    passages.passages.take(DETAILED_PASSAGES).forEach { PassageLine(it, wording, zone) }
                }
            }
        }
    }
}

/** L'essentiel sur les passages d'une carte repliée : ponctualité du premier, suivants, suppressions. */
@Composable
private fun Overview(
    passages: DirectionPassages,
    upcoming: List<Passage>,
    board: DepartureBoard,
    wording: Wording,
    zone: ZoneId,
) {
    val first = upcoming.firstOrNull()
    if (first != null) {
        // Au-delà d'une heure, l'attente est déjà donnée sous forme d'heure.
        val clock = clock(first, zone).takeIf { wording.wait(first).unit != null }
        // Sans temps réel, l'en-tête annonce déjà que tout est théorique.
        val status = status(first, wording).takeIf { board.realtimeAvailable || wording.isTomorrow(first) }
        Detail(listOfNotNull(clock, status).joinToString(" · "))
    }
    val following = upcoming.take(PASSAGES).drop(1)
    if (following.isNotEmpty()) {
        // Un retour à la ligne ne doit pas séparer un nombre de son unité.
        Detail(wording.following(following, announceTheoretical = board.realtimeAvailable).replace(" min", "\u00A0min"))
    }
    // Une suppression n'est signalée d'emblée que si elle concerne les passages montrés.
    val horizon = upcoming.getOrNull(PASSAGES - 1)?.expected
    passages.passages
        .filter { it.status == PassageStatus.CANCELLED && (horizon == null || it.expected <= horizon) }
        .take(PASSAGES)
        .forEach { Detail("${clock(it, zone)} · ${status(it, wording)}", error = true) }
}

@Composable
private fun Detail(text: String, error: Boolean = false) {
    if (text.isEmpty()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (error) FontWeight.SemiBold else null,
        color = if (error) Brand.error else Brand.textSecondary,
    )
}

/** Attente, heure et état. Les colonnes suivent la taille des caractères ; faute de place, l'état passe dessous. */
@Composable
private fun PassageLine(passage: Passage, wording: Wording, zone: ZoneId) {
    val live = passage.status == PassageStatus.REALTIME
    val cancelled = passage.status == PassageStatus.CANCELLED
    val typography = MaterialTheme.typography
    val wait = wording.wait(passage)
    val (waitWidth, clockWidth) = with(LocalDensity.current) { 74.sp.toDp() to 60.sp.toDp() }
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (cancelled) "—" else wait.toString(),
            style = waitStyle(20.sp, live),
            maxLines = 1,
            modifier = Modifier.width(waitWidth),
        )
        Text(
            text = if (wait.unit == null && !cancelled) "" else clock(passage, zone),
            style = typography.bodyLarge,
            textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            maxLines = 1,
            modifier = Modifier.width(clockWidth),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!cancelled) PassageMark(live, 11.dp, Brand.text, Modifier.padding(end = 6.dp))
            Text(
                text = status(passage, wording),
                style = typography.bodyMedium,
                color = if (cancelled) Brand.error else Brand.textSecondary,
            )
        }
    }
}

private fun clock(passage: Passage, zone: ZoneId): String = WaitTime.clockTime(
    if (passage.status == PassageStatus.CANCELLED) passage.scheduled ?: passage.expected else passage.expected,
    zone,
)

@Composable
private fun status(passage: Passage, wording: Wording): String {
    val delay = passage.delayMinutes
    val status = when (passage.status) {
        PassageStatus.CANCELLED -> stringResource(R.string.cancelled)
        PassageStatus.SCHEDULED -> stringResource(R.string.theoretical)
        PassageStatus.REALTIME -> when {
            passage.scheduled == null -> stringResource(R.string.realtime)
            delay > 0 -> stringResource(R.string.late, delay)
            delay < 0 -> stringResource(R.string.early, -delay)
            else -> stringResource(R.string.on_time)
        }
    }
    return if (wording.isTomorrow(passage)) "${stringResource(R.string.tomorrow)} · $status" else status
}
