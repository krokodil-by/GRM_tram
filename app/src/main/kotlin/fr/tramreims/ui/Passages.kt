package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.engine.emptyMessage
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus

private const val PASSAGES_PER_DIRECTION = 5

/** Passages détaillés, une carte par ligne et destination. */
@Composable
fun Passages(state: TramState) {
    val board = state.board
    val message = state.emptyMessage(board?.directions.isNullOrEmpty())
    if (board == null || message != null) {
        Text(
            text = stringResource(message ?: R.string.loading),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        return
    }
    val wording = Wording(LocalResources.current, board.computedAt, state.zone)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        board.directions.forEach { DirectionCard(it, state, wording) }
    }
}

@Composable
private fun DirectionCard(passages: DirectionPassages, state: TramState, wording: Wording) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineBadge(passages.direction.line)
                Text(passages.direction.destination, style = MaterialTheme.typography.titleMedium)
            }
            passages.passages.take(PASSAGES_PER_DIRECTION).forEachIndexed { index, passage ->
                PassageLine(passage, state, wording, prominent = index == 0)
            }
        }
    }
}

/** Attente, heure et état. Les colonnes suivent la taille des caractères ; faute de place, l'état passe dessous. */
@Composable
private fun PassageLine(passage: Passage, state: TramState, wording: Wording, prominent: Boolean) {
    val live = passage.status == PassageStatus.REALTIME
    val cancelled = passage.status == PassageStatus.CANCELLED
    val typography = MaterialTheme.typography
    val wait = wording.wait(passage)
    val (waitWidth, clockWidth) = with(LocalDensity.current) {
        typography.headlineMedium.fontSize.toDp() * 4 to typography.bodyLarge.fontSize.toDp() * 3.5f
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (cancelled) "—" else wait.toString(),
            style = if (prominent) typography.headlineMedium else typography.titleMedium,
            fontWeight = if (prominent) FontWeight.Bold else FontWeight.Medium,
            color = if (live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.width(waitWidth),
        )
        Text(
            // Au-delà d'une heure, l'attente est déjà donnée sous forme d'heure.
            text = if (wait.unit == null && !cancelled) "" else clock(passage, state),
            style = typography.bodyLarge,
            textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            maxLines = 1,
            modifier = Modifier.width(clockWidth),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (live) {
                Icon(
                    painterResource(R.drawable.ic_realtime),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp).size(12.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = status(passage, wording),
                style = typography.bodyMedium,
                color = if (cancelled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun clock(passage: Passage, state: TramState): String = WaitTime.clockTime(
    if (passage.status == PassageStatus.CANCELLED) passage.scheduled ?: passage.expected else passage.expected,
    state.zone,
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
