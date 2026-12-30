package fr.tramreims.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.emptyMessage

/** Passages d'un arrêt, favori ou non. */
@Composable
fun StopScreen(
    stationId: String,
    state: TramState,
    actions: MainActions,
    onBack: () -> Unit,
    onStar: () -> Unit,
    onEdit: () -> Unit,
    onDirections: (stationId: String) -> Unit,
) {
    val favorite = state.favorite(stationId)
    val station = state.timetable?.station(stationId)
    val board = state.boardOf(stationId)
    Column {
        TopBar(onBack) {
            if (favorite != null) IconAction(R.drawable.ic_tune, stringResource(R.string.favorite_edit), onEdit)
            if (favorite != null || station != null) Star(favorite != null, onStar)
        }
        Refreshable(actions) {
            Page {
                val name = favorite?.name ?: station?.name.orEmpty()
                val official = favorite?.stationName?.takeIf { it != name }
                if (official != null) {
                    Text(
                        text = official,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
                StopHeader(name, stationId, state, actions, onDirections)
                val message = when {
                    state.timetable != null && station == null -> R.string.stop_removed
                    else -> state.emptyMessage(board?.directions.isNullOrEmpty(), board)
                }
                Board(state, board, message, actions)
            }
        }
    }
}
