package fr.tramreims.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Favorite

/** Nom et directions d'un favori. Chaque changement est enregistré aussitôt. */
@Composable
fun FavoriteScreen(stationId: String, state: TramState, actions: MainActions, onBack: () -> Unit, onDelete: () -> Unit) {
    val favorite = state.favorite(stationId) ?: return
    Column(Modifier.imePadding()) {
        TopBar(onBack, stringResource(R.string.favorite_edit))
        Page {
            NameField(favorite) { actions.save(it) }
            state.directionChoice(stationId)?.let { (_, station) ->
                GroupTitle(stringResource(R.string.favorite_directions))
                Directions(station, favorite) { actions.save(it) }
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
