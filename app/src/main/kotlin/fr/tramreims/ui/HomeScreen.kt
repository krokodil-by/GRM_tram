package fr.tramreims.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.StopSelector
import fr.tramreims.engine.SummaryRow
import fr.tramreims.engine.Wording
import fr.tramreims.engine.emptyMessage
import fr.tramreims.engine.soonest
import fr.tramreims.engine.summary
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Favorite

/** Accueil : passages détaillés de l'arrêt affiché dans le widget, puis l'essentiel des autres favoris. */
@Composable
fun HomeScreen(state: TramState, phone: PhoneState, actions: MainActions, open: (Screen) -> Unit) {
    val favorite = state.favorite ?: return Welcome(state, actions, open)
    Refreshable(actions) {
        Page {
            Spacer(Modifier.size(12.dp))
            // Avec un seul favori, il n'y a rien à choisir.
            if (state.favorites.size > 1) StopChooser(state, phone.access, actions)
            StopHeader(favorite.name, state, state.board, actions)
            Board(state, state.board, state.emptyMessage(state.board?.directions.isNullOrEmpty()), actions)
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.automatic) PositionNotice(state, phone.access, actions)
                if (phone.suggestWidget && state.board != null) WidgetInvitation(actions, open)
            }
            OtherFavorites(state, open)
            FilledTonalButton(
                onClick = { open(Screen.Stops()) },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp).heightIn(min = 48.dp),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                ButtonIcon(R.drawable.ic_add)
                Text(stringResource(R.string.stop_add))
            }
        }
    }
}

/** Premier téléchargement du réseau : en cours, ou impossible sans connexion. */
@Composable
fun FirstDownload(state: TramState, actions: MainActions) {
    val message = if (state.firstDownloadFailed) R.string.no_timetable else R.string.loading
    // Peu importe ici qu'il n'y ait pas encore de favori : ce sont les arrêts qui manquent.
    Board(state.copy(issue = Issue.NO_TIMETABLE), null, message, actions)
}

private val TramState.firstDownloadFailed: Boolean
    get() = timetable == null && timetableFailed && !refreshing && !updatingTimetable

/** Passages d'un arrêt ou, à défaut, ce qui empêche de les afficher. */
@Composable
fun Board(state: TramState, board: DepartureBoard?, message: Int?, actions: MainActions) {
    if (board != null && message == null) return Passages(board, state.zone)
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.card) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val loading = message == null || message == R.string.loading
            if (loading) CircularProgressIndicator() else IconDisc(R.drawable.ic_offline.takeIf { state.offline } ?: R.drawable.ic_info)
            Text(
                text = stringResource(message ?: R.string.loading),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (state.offline && !loading) {
                FilledTonalButton(onClick = { actions.refresh() }) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}

/** Vrai si une connexion suffit à rétablir l'affichage. */
private val TramState.offline: Boolean get() = issue == Issue.NO_TIMETABLE || issue == Issue.TIMETABLE_EXPIRED

/** Arrêt affiché ici et dans le widget : le plus proche, ou l'un des favoris en particulier. */
@Composable
fun StopChooser(state: TramState, access: Access, actions: MainActions) {
    var opened by remember { mutableStateOf(false) }
    val automatic = stringResource(
        if (access.location && access.locationEnabled) R.string.stop_nearest else R.string.stop_automatic,
    )
    Box {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.DropdownList) { opened = true }
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = MaterialTheme.colorScheme.primary
            val icon = if (state.automatic) R.drawable.ic_nearest else R.drawable.ic_pin
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
            Text(
                text = if (state.automatic) automatic else stringResource(R.string.stop_pinned),
                style = MaterialTheme.typography.titleSmall,
                color = color,
            )
            Icon(painterResource(R.drawable.ic_expand), stringResource(R.string.stop_choose), Modifier.size(20.dp), tint = color)
        }
        DropdownMenu(opened, onDismissRequest = { opened = false }, shape = RoundedCornerShape(20.dp)) {
            @Composable
            fun Option(name: String, icon: Int, favorite: Favorite?, selected: Boolean) = DropdownMenuItem(
                text = { Text(name, style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    opened = false
                    actions.choose(favorite)
                },
                leadingIcon = { Icon(painterResource(icon), null) },
                trailingIcon = if (selected) {
                    { Icon(painterResource(R.drawable.ic_check), stringResource(R.string.spoken_selected)) }
                } else {
                    null
                },
            )
            Option(automatic, R.drawable.ic_nearest, null, state.automatic)
            state.favorites.forEach {
                Option(it.name, R.drawable.ic_pin, it, !state.automatic && it.stationId == state.favorite?.stationId)
            }
        }
    }
}

/** Ce qui empêche, le cas échéant, de choisir l'arrêt le plus proche. */
@Composable
private fun PositionNotice(state: TramState, access: Access, actions: MainActions) {
    val (text, button, action) = when {
        // Avec un seul favori, la position ne servirait à rien.
        state.favorites.size < 2 -> return
        !access.location -> Triple(R.string.location_denied, R.string.location_allow, actions::allowLocation)
        !access.locationEnabled -> Triple(R.string.location_disabled, R.string.location_enable, actions::openLocationSettings)
        !access.preciseLocation && StopSelector.needsPrecision(state.favorites) ->
            Triple(R.string.location_close_favorites, R.string.location_precise_allow, actions::allowPreciseLocation)
        else -> return
    }
    Notice(R.drawable.ic_nearest, stringResource(R.string.stop_nearest), stringResource(text)) {
        TextButton(onClick = { action() }) { Text(stringResource(button)) }
    }
}

@Composable
private fun WidgetInvitation(actions: MainActions, open: (Screen) -> Unit) {
    Notice(R.drawable.ic_lock, stringResource(R.string.widget_invitation), stringResource(R.string.widget_invitation_text)) {
        TextButton(onClick = actions::declineWidget) { Text(stringResource(R.string.not_now)) }
        TextButton(onClick = { open(Screen.Widget) }) { Text(stringResource(R.string.widget_invitation_accept)) }
    }
}

@Composable
private fun OtherFavorites(state: TramState, open: (Screen) -> Unit) {
    val others = state.favorites.filter { it.stationId != state.favorite?.stationId }
    if (others.isEmpty()) return
    Group(stringResource(R.string.favorites_others)) {
        others.forEach { favorite -> item { FavoriteSummary(favorite, state) { open(Screen.Stop(favorite.stationId)) } } }
    }
}

/** Nom d'un favori et ses départs les plus proches. */
@Composable
private fun FavoriteSummary(favorite: Favorite, state: TramState, onClick: () -> Unit) {
    val board = state.boardOf(favorite.stationId)
    val rows = board?.summary().orEmpty().soonest(SUMMARY_ROWS)
    Column(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(favorite.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(painterResource(R.drawable.ic_next), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (board != null) {
            val wording = Wording(LocalResources.current, board.computedAt, state.zone)
            rows.forEach { SummaryLine(it, wording) }
            if (rows.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_departure),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(row: SummaryRow, wording: Wording) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineBadge(row.direction.line)
        Text(
            text = row.direction.destination,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        WaitLabel(row.first, wording, 22.sp)
    }
}

/** Première ouverture : à quoi sert l'application, et par où commencer. */
@Composable
private fun Welcome(state: TramState, actions: MainActions, open: (Screen) -> Unit) {
    Page {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Une marge fixe, et non un centrage : rien ne bouge sous le doigt si un message apparaît.
            Spacer(Modifier.size(LocalWindowInfo.current.containerDpSize.height * 0.12f))
            AppIcon(104.dp)
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 32.dp).semantics { heading() },
            )
            Text(
                text = stringResource(R.string.welcome_text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 36.dp),
            )
            Button(
                onClick = {
                    open(Screen.Stops())
                    actions.lookAround()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                ButtonIcon(R.drawable.ic_locate)
                Text(stringResource(R.string.around))
            }
            FilledTonalButton(
                onClick = { open(Screen.Stops(typing = true)) },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp),
            ) {
                ButtonIcon(R.drawable.ic_search)
                Text(stringResource(R.string.search_hint))
            }
            // Le premier téléchargement se fait sans rien dire ; seul un échec est signalé.
            if (state.firstDownloadFailed) {
                Spacer(Modifier.size(32.dp))
                FirstDownload(state, actions)
            }
        }
    }
}

@Composable
fun ButtonIcon(icon: Int) =
    Icon(painterResource(icon), null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))

@Composable
fun AppIcon(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(28)).background(MaterialTheme.colorScheme.card)) {
        // Une icône adaptative déborde de son cadre visible : 108 unités pour 72 affichées.
        listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach {
            Image(painterResource(it), null, Modifier.align(Alignment.Center).requiredSize(size * 1.5f))
        }
    }
}

private const val SUMMARY_ROWS = 2
