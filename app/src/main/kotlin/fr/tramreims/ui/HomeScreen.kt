package fr.tramreims.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.engine.StopSelector
import fr.tramreims.engine.WaitTime
import fr.tramreims.engine.Wording
import fr.tramreims.engine.emptyMessage
import fr.tramreims.engine.soonest
import fr.tramreims.engine.summary
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.Favorite
import fr.tramreims.model.PassageStatus

/** Accueil : passages détaillés de l'arrêt affiché dans le widget, puis l'essentiel des autres favoris. */
@Composable
fun HomeScreen(
    state: TramState,
    phone: PhoneState,
    actions: MainActions,
    open: (Screen) -> Unit,
    onDirections: (stationId: String) -> Unit,
) {
    val favorite = state.favorite ?: return Welcome(state, actions, open)
    Refreshable(actions) {
        Page(
            header = {
                StopHeader(favorite.name, favorite.stationId, state, actions, onDirections) {
                    // Avec un seul favori, il n'y a rien à choisir.
                    if (state.favorites.size > 1) StopChooser(state, phone.access, actions)
                }
            },
        ) {
            Board(state, favorite.stationId, state.board, state.emptyMessage(state.board?.directions.isNullOrEmpty()), actions)
            val invitations = listOfNotNull(
                Invitation.POSITION.takeIf { state.automatic && positionProblem(state, phone.access, actions) != null },
                Invitation.WIDGET.takeIf { phone.suggestWidget && state.board != null },
            )
            LivingColumn(invitations, { it }, Modifier.padding(top = 6.dp)) { invitation, _, _ ->
                Box(Modifier.padding(bottom = CARD_GAP)) {
                    when (invitation) {
                        Invitation.POSITION -> PositionNotice(state, phone.access, actions)
                        Invitation.WIDGET -> WidgetInvitation(actions, open)
                    }
                }
            }
            OtherFavorites(state, open)
            SoftButton(
                text = stringResource(R.string.stop_add),
                icon = R.drawable.ic_add,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp),
            ) { open(Screen.Stops()) }
        }
    }
}

private enum class Invitation { POSITION, WIDGET }

/** Premier téléchargement du réseau : en cours, ou impossible sans connexion. */
@Composable
fun FirstDownload(state: TramState, actions: MainActions) {
    val message = if (state.firstDownloadFailed) R.string.no_timetable else R.string.loading
    // Peu importe ici qu'il n'y ait pas encore de favori : ce sont les arrêts qui manquent.
    Board(state.copy(issue = Issue.NO_TIMETABLE), "", null, message, actions)
}

private val TramState.firstDownloadFailed: Boolean
    get() = timetable == null && timetableFailed && !refreshing && !updatingTimetable

/** Ce que montre un arrêt à un instant donné. Deux contenus de même [kind] se mettent à jour sur place. */
private class BoardView(val stationId: String, val board: DepartureBoard?, val message: Int?, val state: TramState) {
    val passages = board.takeIf { message == null }
    val loading = passages == null && (message == null || message == R.string.loading)
    val kind = "$stationId ${if (passages != null) "passages" else if (loading) "chargement" else "message $message"}"
}

/**
 * Passages d'un arrêt ou, à défaut, ce qui empêche de les afficher. D'un arrêt à l'autre, ou du chargement aux
 * passages, l'ancien contenu s'efface pendant que le nouveau arrive et que la suite de l'écran suit la hauteur.
 */
@Composable
fun Board(state: TramState, stationId: String, board: DepartureBoard?, message: Int?, actions: MainActions) {
    AnimatedContent(
        targetState = BoardView(stationId, board, message, state),
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            // Les cartes de passages ont leur propre arrivée, l'une après l'autre.
            val enter = if (targetState.passages != null) EnterTransition.None else fadeIn(Motion.value()) + scaleIn(Motion.component(), 0.97f)
            enter togetherWith (fadeOut(Motion.micro()) + slideOutVertically(Motion.component()) { -it / 24 }) using
                SizeTransform(clip = false) { _, _ -> Motion.component() }
        },
        contentKey = { it.kind },
        label = "passages",
    ) { shown ->
        if (shown.passages != null) {
            Passages(shown.passages, shown.state.zone)
        } else {
            Card {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val offline = shown.state.offline
                    if (shown.loading) CircularProgressIndicator() else IconTile(if (offline) R.drawable.ic_offline else R.drawable.ic_info)
                    Text(
                        text = stringResource(shown.message ?: R.string.loading),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (offline && !shown.loading) SoftButton(stringResource(R.string.retry)) { actions.refresh() }
                }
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
    val haptics = LocalHapticFeedback.current
    val located = access.location && access.locationEnabled
    val automatic = stringResource(if (located) R.string.stop_nearest else R.string.stop_automatic)
    Box {
        Chooser(
            icon = if (state.automatic) R.drawable.ic_nearest else R.drawable.ic_pin,
            text = if (state.automatic) stringResource(if (located) R.string.stop_nearest_short else R.string.stop_automatic) else stringResource(R.string.stop_pinned),
            description = stringResource(R.string.stop_choose),
        ) { opened = true }
        DropdownMenu(opened, onDismissRequest = { opened = false }, shape = Brand.plateShape) {
            @Composable
            fun Option(name: String, icon: Int, favorite: Favorite?, selected: Boolean) = DropdownMenuItem(
                text = { Text(name, style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    opened = false
                    haptics.picked()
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

/** Ce qui empêche, le cas échéant, de choisir l'arrêt le plus proche : explication, bouton et ce qu'il fait. */
private fun positionProblem(state: TramState, access: Access, actions: MainActions): Triple<Int, Int, () -> Unit>? = when {
    // Avec un seul favori, la position ne servirait à rien.
    state.favorites.size < 2 -> null
    !access.location -> Triple(R.string.location_denied, R.string.location_allow, actions::allowLocation)
    !access.locationEnabled -> Triple(R.string.location_disabled, R.string.location_enable, actions::openLocationSettings)
    !access.preciseLocation && StopSelector.needsPrecision(state.favorites) ->
        Triple(R.string.location_close_favorites, R.string.location_precise_allow, actions::allowPreciseLocation)
    else -> null
}

@Composable
private fun PositionNotice(state: TramState, access: Access, actions: MainActions) {
    // Résolu, le problème reste écrit le temps que l'encadré se referme.
    val last = remember { arrayOfNulls<Triple<Int, Int, () -> Unit>>(1) }
    val problem = positionProblem(state, access, actions) ?: last[0] ?: return
    last[0] = problem
    val (text, button, action) = problem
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
    AnimatedVisibility(others.isNotEmpty(), enter = Motion.open, exit = Motion.close, label = "favoris") {
        Group(stringResource(R.string.favorites_others)) {
            others.forEach { favorite ->
                item(favorite.stationId) { FavoriteSummary(favorite, state) { open(Screen.Stop(favorite.stationId)) } }
            }
        }
    }
}

/** Nom d'un favori et ses départs les plus proches. */
@Composable
private fun FavoriteSummary(favorite: Favorite, state: TramState, onClick: () -> Unit) {
    val board = state.boardOf(favorite.stationId)
    val rows = board?.summary().orEmpty().soonest(SUMMARY_ROWS)
    Column(
        modifier = Modifier.touchable(onClick = onClick).fillMaxWidth().padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(favorite.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(painterResource(R.drawable.ic_next), null, tint = Brand.textSecondary)
        }
        if (board != null) {
            val wording = Wording(LocalResources.current, board.computedAt, state.zone)
            LivingColumn(rows, { "${it.direction.line.id} ${it.direction.destination}" }) { row, _, _ ->
                SummaryLine(
                    direction = row.direction,
                    wait = wording.wait(row.first),
                    live = row.first.status == PassageStatus.REALTIME,
                    trip = "${row.first.tripId} ${row.first.scheduled ?: ""}",
                )
            }
            if (rows.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_departure),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(direction: Direction, wait: WaitTime, live: Boolean, trip: String) {
    Row(
        modifier = Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LineBadge(direction.line)
        Text(
            text = direction.destination,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        WaitPlate(wait, live, trip, PlateSize.SMALL)
    }
}

/** Première ouverture : à quoi sert l'application, et par où commencer. */
@Composable
private fun Welcome(state: TramState, actions: MainActions, open: (Screen) -> Unit) {
    Page(
        header = {
            // Une hauteur fixe, et non un centrage : rien ne bouge sous le doigt si un message apparaît.
            Spacer(Modifier.size(LocalWindowInfo.current.containerDpSize.height * 0.1f))
            AppIcon(96.dp)
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(top = 28.dp).semantics { heading() },
            )
            Text(
                text = stringResource(R.string.welcome_text),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp, bottom = 20.dp),
            )
        },
    ) {
        MainButton(stringResource(R.string.around), Modifier.fillMaxWidth().padding(top = 12.dp), R.drawable.ic_locate) {
            open(Screen.Stops())
            actions.lookAround()
        }
        SoftButton(stringResource(R.string.search_hint), Modifier.fillMaxWidth().padding(top = 10.dp), R.drawable.ic_search) {
            open(Screen.Stops(typing = true))
        }
        // Le premier téléchargement se fait sans rien dire ; seul un échec est signalé.
        AnimatedVisibility(state.firstDownloadFailed, enter = Motion.open, exit = Motion.close, label = "échec") {
            Box(Modifier.padding(top = 24.dp)) { FirstDownload(state, actions) }
        }
    }
}

@Composable
fun AppIcon(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(28)).background(Brand.card)) {
        // Une icône adaptative déborde de son cadre visible : 108 unités pour 72 affichées.
        listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach {
            Image(painterResource(it), null, Modifier.align(Alignment.Center).requiredSize(size * 1.5f))
        }
    }
}

private const val SUMMARY_ROWS = 2
