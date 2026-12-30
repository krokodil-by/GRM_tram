package fr.tramreims.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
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

/** Nom de l'arrêt, origine de ses horaires, bouton d'actualisation et, pour un favori, directions affichées. */
@Composable
fun StopHeader(
    name: String,
    stationId: String,
    state: TramState,
    actions: MainActions,
    onDirections: (stationId: String) -> Unit,
) {
    val board = state.boardOf(stationId)
    val choice = state.directionChoice(stationId)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = if (choice != null) 8.dp else 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            if (board != null) SourceLabel(state, board)
        }
        FilledTonalIconButton(onClick = { actions.refresh() }, modifier = Modifier.size(52.dp), enabled = !state.refreshing) {
            if (state.refreshing) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            } else {
                Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh))
            }
        }
    }
    choice?.let { (favorite, station) -> DirectionChooser(favorite, station) { onDirections(stationId) } }
}

/** Origine des horaires affichés : temps réel, avec l'heure d'actualisation, ou grille théorique. */
@Composable
private fun SourceLabel(state: TramState, board: DepartureBoard) {
    val colors = MaterialTheme.colorScheme
    val realtime = board.realtimeAvailable
    val content = if (realtime) colors.onPrimaryContainer else colors.onSurfaceVariant
    Row(
        modifier = Modifier
            .background(if (realtime) colors.primaryContainer else colors.surfaceContainerHighest, CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (realtime) R.drawable.ic_realtime else R.drawable.ic_schedule),
            contentDescription = null,
            modifier = Modifier.size(if (realtime) 12.dp else 16.dp),
            tint = content,
        )
        Text(
            text = when {
                realtime -> stringResource(
                    R.string.realtime_header,
                    state.refreshedAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty(),
                )
                state.issue == Issue.REALTIME_UNAVAILABLE -> stringResource(R.string.realtime_unavailable)
                else -> stringResource(R.string.theoretical_header)
            },
            style = MaterialTheme.typography.labelLarge,
            color = content,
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
    val size = if (board.directions.size <= FEW_DIRECTIONS) 44.sp else 34.sp
    Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
        board.directions.forEachIndexed { index, passages ->
            key(passages.direction) {
                DirectionCard(passages, index, board, wording, zone, size)
            }
        }
    }
}

@Composable
private fun DirectionCard(
    passages: DirectionPassages,
    index: Int,
    board: DepartureBoard,
    wording: Wording,
    zone: ZoneId,
    size: TextUnit,
) {
    var detailed by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (detailed) R.string.detailed else R.string.folded)
    val upcoming = passages.upcoming
    val first = upcoming.firstOrNull()
    Surface(
        onClick = { detailed = !detailed },
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
        shape = segment(index, board.directions.size),
        color = MaterialTheme.colorScheme.card,
    ) {
        Column(
            modifier = Modifier.animateContentSize().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LineTile(passages.direction.line)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(passages.direction.destination, style = MaterialTheme.typography.titleMedium)
                    if (!detailed) Overview(passages, upcoming, board, wording, zone)
                }
                if (first != null) WaitLabel(first, wording, size)
            }
            if (detailed) {
                passages.passages.take(DETAILED_PASSAGES).forEach { PassageLine(it, wording, zone) }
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
    if (following.isNotEmpty()) Detail(wording.following(following, announceTheoretical = board.realtimeAvailable))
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
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Attente : couleur d'accent et ondes en temps réel, couleur neutre sans symbole sinon. */
@Composable
fun WaitLabel(passage: Passage, wording: Wording, size: TextUnit) {
    val live = passage.status == PassageStatus.REALTIME
    val color = if (live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val wait = wording.wait(passage)
    val spoken = "$wait, ${stringResource(if (live) R.string.realtime else R.string.theoretical_long)}"
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        if (live) RealtimeMark(Modifier.padding(end = 5.dp).align(Alignment.CenterVertically))
        Text(
            text = wait.value,
            style = waitStyle(if (wait.unit == null) size * 0.72f else size),
            color = color,
            maxLines = 1,
            modifier = Modifier.alignByBaseline(),
        )
        if (wait.unit != null) {
            Text(
                text = wait.unit,
                style = waitStyle(size * 0.4f).copy(fontWeight = FontWeight(600)),
                color = color,
                maxLines = 1,
                modifier = Modifier.padding(start = 3.dp).alignByBaseline(),
            )
        }
    }
}

@Composable
private fun RealtimeMark(modifier: Modifier = Modifier) =
    Icon(painterResource(R.drawable.ic_realtime), null, modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)

/** Attente, heure et état. Les colonnes suivent la taille des caractères ; faute de place, l'état passe dessous. */
@Composable
private fun PassageLine(passage: Passage, wording: Wording, zone: ZoneId) {
    val live = passage.status == PassageStatus.REALTIME
    val cancelled = passage.status == PassageStatus.CANCELLED
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val wait = wording.wait(passage)
    val (waitWidth, clockWidth) = with(LocalDensity.current) { 74.sp.toDp() to 60.sp.toDp() }
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (cancelled) "—" else wait.toString(),
            style = waitStyle(19.sp),
            color = if (live) colors.primary else colors.onSurface,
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
            if (live) RealtimeMark(Modifier.padding(end = 6.dp))
            Text(
                text = status(passage, wording),
                style = typography.bodyMedium,
                color = if (cancelled) colors.error else colors.onSurfaceVariant,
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
