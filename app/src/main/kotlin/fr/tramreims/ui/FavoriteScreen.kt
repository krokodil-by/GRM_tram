package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Favorite
import fr.tramreims.model.Line
import fr.tramreims.model.Station

/** Nom, lignes et destinations d'un favori. Chaque changement est enregistré aussitôt. */
@Composable
fun FavoriteScreen(stationId: String, state: TramState, actions: MainActions, onBack: () -> Unit, onDelete: () -> Unit) {
    val favorite = state.favorite(stationId) ?: return
    val station = state.timetable?.station(stationId)
    Column(Modifier.imePadding()) {
        TopBar(onBack, stringResource(R.string.favorite_edit))
        Page {
            NameField(favorite) { actions.save(it) }
            if (station != null) {
                GroupTitle(stringResource(R.string.favorite_directions))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    station.lines.forEach { line -> LineGroup(line, station, favorite) { actions.save(it) } }
                }
                Hint(stringResource(R.string.favorite_directions_text))
            }
            TextButton(
                onClick = onDelete,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                ButtonIcon(R.drawable.ic_delete)
                Text(stringResource(R.string.favorite_delete))
            }
        }
    }
}

/** Vidé, le champ rend à l'arrêt son nom officiel. */
@Composable
private fun NameField(favorite: Favorite, onChange: (Favorite) -> Unit) {
    var name by rememberSaveable { mutableStateOf(favorite.name) }
    val manager = LocalFocusManager.current
    OutlinedTextField(
        value = name,
        onValueChange = { typed ->
            name = typed
            onChange(favorite.copy(customName = typed.trim().takeIf { it.isNotEmpty() && it != favorite.stationName }))
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text(stringResource(R.string.favorite_name)) },
        placeholder = { Text(favorite.stationName) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { manager.clearFocus() }),
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.card,
            unfocusedContainerColor = MaterialTheme.colorScheme.card,
        ),
    )
}

/** Une ligne et ses destinations. Il en reste toujours au moins une affichée pour l'arrêt. */
@Composable
private fun LineGroup(line: Line, station: Station, favorite: Favorite, onChange: (Favorite) -> Unit) {
    val directions = station.directions.filter { it.line == line }
    val shown = directions.any(favorite::shows)

    @Composable
    fun Choice(checked: Boolean, changed: Favorite, label: @Composable () -> Unit) = CheckRow(
        checked = checked,
        enabled = !checked || station.directions.any(changed::shows),
        onChange = { onChange(changed) },
        label = label,
    )

    Group {
        item {
            Choice(shown, favorite.withLine(station, line, !shown)) {
                LineBadge(line)
                // Une destination unique se choisit avec sa ligne.
                directions.singleOrNull()?.let { Text(it.destination, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        if (shown && directions.size > 1) {
            directions.forEach { direction ->
                val visible = favorite.shows(direction)
                item {
                    Choice(visible, favorite.withDirection(direction, !visible)) {
                        Text(direction.destination, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit, label: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) { label() }
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
    }
}
