package fr.tramreims.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.StopSelector
import fr.tramreims.engine.WaitTime
import fr.tramreims.model.Favorite

/** Accueil : passages détaillés du favori affiché, et choix de ce favori. */
@Composable
fun HomeScreen(
    state: TramState,
    access: Access,
    actions: MainActions,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Favorite) -> Unit,
) {
    Scaffold { insets ->
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(insets).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(state, actions, onSettings)
            FavoriteChips(state, actions, onAdd)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (state.automatic) PositionNotice(state, access, actions)
                Passages(state)
                state.favorite?.let { favorite ->
                    LinkButton(stringResource(R.string.favorite_edit)) { onEdit(favorite) }
                }
            }
        }
    }
}

@Composable
private fun Header(state: TramState, actions: MainActions, onSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = state.favorite?.name ?: stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            SourceLine(state)
        }
        if (state.refreshing) {
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 3.dp)
        } else {
            IconButton(onClick = actions::refresh) {
                Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh))
            }
        }
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
        }
    }
}

/** Origine des horaires affichés : temps réel, avec l'heure d'actualisation, ou grille théorique. */
@Composable
private fun SourceLine(state: TramState) {
    val realtime = state.board?.realtimeAvailable == true
    val text = when {
        state.board == null -> return
        realtime -> stringResource(
            R.string.realtime_header,
            state.refreshedAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty(),
        )
        state.issue == Issue.REALTIME_UNAVAILABLE -> stringResource(R.string.realtime_unavailable)
        else -> stringResource(R.string.theoretical_header)
    }
    val color = if (realtime) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (realtime) Icon(painterResource(R.drawable.ic_realtime), null, Modifier.size(14.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Choix du favori affiché : le plus proche, ou l'un d'eux en particulier. */
@Composable
private fun FavoriteChips(state: TramState, actions: MainActions, onAdd: () -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.favorites.isNotEmpty()) {
            FilterChip(
                selected = state.automatic,
                onClick = { actions.choose(null) },
                label = { Text(stringResource(R.string.automatic)) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_nearest), null, Modifier.size(FilterChipDefaults.IconSize))
                },
            )
        }
        state.favorites.forEach { favorite ->
            FilterChip(
                selected = !state.automatic && favorite.stationId == state.favorite?.stationId,
                onClick = { actions.choose(favorite) },
                label = { Text(favorite.name) },
            )
        }
        AssistChip(
            onClick = onAdd,
            label = { Text(stringResource(R.string.stop_add)) },
            leadingIcon = {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(AssistChipDefaults.IconSize))
            },
        )
    }
}

/** Ce qui empêche, le cas échéant, de choisir l'arrêt le plus proche. */
@Composable
private fun PositionNotice(state: TramState, access: Access, actions: MainActions) {
    when {
        // Avec un seul favori, la position ne servirait à rien.
        state.favorites.size < 2 -> Unit
        !access.location -> Notice(
            text = stringResource(R.string.location_denied),
            button = stringResource(R.string.location_allow),
            onClick = actions::allowLocation,
        )
        !access.locationEnabled -> Notice(
            text = stringResource(R.string.location_disabled),
            button = stringResource(R.string.location_enable),
            onClick = actions::openLocationSettings,
        )
        !access.preciseLocation && StopSelector.needsPrecision(state.favorites) -> Notice(
            text = stringResource(R.string.location_close_favorites),
            button = stringResource(R.string.location_precise_allow),
            onClick = actions::allowPreciseLocation,
        )
    }
}
