package fr.tramreims.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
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
    SubScreen(
        onBack = onBack,
        joined = true,
        actions = {
            if (favorite != null) IconAction(R.drawable.ic_tune, stringResource(R.string.favorite_edit), onEdit)
            if (favorite != null || station != null) Star(favorite != null, Brand.onHeaderAccent, onStar)
        },
    ) {
        Refreshable(actions) {
            Page(
                waves = false,
                header = {
                    val name = favorite?.name ?: station?.name.orEmpty()
                    val official = favorite?.stationName?.takeIf { it != name }
                    if (official != null) Text(official, style = MaterialTheme.typography.titleSmall)
                    StopHeader(name, stationId, state, actions, onDirections)
                },
            ) {
                val message = when {
                    state.timetable != null && station == null -> R.string.stop_removed
                    else -> state.emptyMessage(board?.directions.isNullOrEmpty(), board)
                }
                Board(state, stationId, board, message, actions)
            }
        }
    }
}
