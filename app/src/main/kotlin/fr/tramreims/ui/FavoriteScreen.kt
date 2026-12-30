package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Direction
import fr.tramreims.model.Favorite
import fr.tramreims.model.Line
import fr.tramreims.model.Station

/**
 * Nom, lignes et destinations d'un arrêt.
 *
 * Pour un favori existant, chaque changement est enregistré aussitôt. Pour un nouvel arrêt, rien ne
 * l'est avant « Ajouter aux favoris ».
 */
@Composable
fun FavoriteScreen(
    stationId: String,
    state: TramState,
    actions: MainActions,
    onBack: () -> Unit,
    onAdded: () -> Unit,
) {
    val saved = state.favorites.find { it.stationId == stationId }
    val station = state.timetable?.station(stationId)
    var draft by rememberSaveable { mutableStateOf(saved ?: station?.let(Favorite::of)) }
    var existing by rememberSaveable { mutableStateOf(saved != null) }
    val favorite = draft ?: return

    fun change(changed: Favorite) {
        draft = changed
        if (existing) actions.save(changed)
    }

    Scaffold { insets ->
        Column(Modifier.padding(insets).imePadding()) {
            BackHeader(favorite.stationName, onBack)
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NameField(favorite, ::change)
                if (station != null) {
                    Section(stringResource(R.string.favorite_directions)) {
                        station.lines.forEach { LineCard(it, station, favorite, ::change) }
                    }
                }
                if (existing) {
                    TextButton(
                        onClick = {
                            actions.delete(favorite)
                            onBack()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.favorite_delete))
                    }
                } else {
                    Button(
                        onClick = {
                            existing = true
                            actions.save(favorite)
                            onAdded()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.favorite_add))
                    }
                }
            }
        }
    }
}

/** Vidé, le champ rend à l'arrêt son nom officiel. */
@Composable
private fun NameField(favorite: Favorite, onChange: (Favorite) -> Unit) {
    var name by rememberSaveable { mutableStateOf(favorite.name) }
    OutlinedTextField(
        value = name,
        onValueChange = { typed ->
            name = typed
            onChange(favorite.copy(customName = typed.trim().takeIf { it.isNotEmpty() && it != favorite.stationName }))
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.favorite_name)) },
        placeholder = { Text(favorite.stationName) },
        singleLine = true,
    )
}

/** Une ligne et ses destinations. Il en reste toujours au moins une affichée pour l'arrêt. */
@Composable
private fun LineCard(line: Line, station: Station, favorite: Favorite, onChange: (Favorite) -> Unit) {
    val directions = station.directions.filter { it.line == line }
    val shown = directions.any(favorite::shows)

    @Composable
    fun Choice(checked: Boolean, changed: Favorite, label: @Composable () -> Unit) = CheckRow(
        checked = checked,
        enabled = !checked || station.directions.any(changed::shows),
        onChange = { onChange(changed) },
        label = label,
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Choice(shown, favorite.withLine(station, line, !shown)) {
                LineBadge(line)
                // Une destination unique se choisit avec sa ligne.
                directions.singleOrNull()?.let { Text(it.destination) }
            }
            if (shown && directions.size > 1) {
                directions.forEach { direction: Direction ->
                    val visible = favorite.shows(direction)
                    Choice(visible, favorite.withDirection(direction, !visible)) { Text(direction.destination) }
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
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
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
