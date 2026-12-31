package fr.tramreims.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Direction
import fr.tramreims.model.Favorite
import fr.tramreims.model.Station
import kotlinx.coroutines.launch

/** Un favori et son arrêt, lorsque celui-ci offre plusieurs directions entre lesquelles choisir. */
fun TramState.directionChoice(stationId: String): Pair<Favorite, Station>? {
    val station = timetable?.station(stationId)?.takeIf { it.directions.size > 1 } ?: return null
    return favorite(stationId)?.to(station)
}

/** Directions affichées pour un favori : toutes, ou celles qui ont été choisies. */
@Composable
fun DirectionChooser(favorite: Favorite, station: Station, onClick: () -> Unit) {
    val chosen = favorite.chosen(station).size
    Chooser(
        icon = R.drawable.ic_directions,
        text = if (chosen == 0) {
            stringResource(R.string.directions_all)
        } else {
            pluralStringResource(R.plurals.directions_some, chosen, chosen, station.directions.size)
        },
        description = stringResource(R.string.directions_choose),
        onClick = onClick,
    )
}

/** Choix des directions d'un favori, proposé dès son ajout puis à tout moment. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectionSheet(
    favorite: Favorite,
    station: Station,
    onChange: (Favorite) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()

    fun slideAway(then: () -> Unit) = scope.launch { sheet.hide() }.invokeOnCompletion { then() }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Brand.page,
        // L'heure et les symboles d'Android restent clairs : le bandeau foncé de l'écran est toujours dessous.
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = !Brand.dark,
        ),
    ) {
        // Le panneau se prolonge lui aussi sous les boutons d'Android, sans voile.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.isNavigationBarContrastEnforced = false }
        Column(Modifier.padding(horizontal = PAGE_MARGIN)) {
            Text(
                text = favorite.name,
                style = MaterialTheme.typography.titleSmall,
                color = Brand.textSecondary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Text(
                text = stringResource(R.string.directions_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 8.dp).padding(top = 2.dp, bottom = 16.dp).semantics { heading() },
            )
            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Directions(station, favorite, onChange)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { slideAway(onEdit) }) { ButtonContent(stringResource(R.string.favorite_edit), null) }
                MainButton(stringResource(R.string.done)) { slideAway(onClose) }
            }
        }
    }
}

/**
 * Directions d'un arrêt, à cocher : la première touchée devient la seule affichée, les suivantes s'y
 * ajoutent. Chaque changement est enregistré aussitôt.
 */
@Composable
fun Directions(station: Station, favorite: Favorite, onChange: (Favorite) -> Unit) {
    // Retenu ici, le choix se voit sans attendre que les passages soient recalculés.
    var chosen by remember(station) { mutableStateOf(favorite.chosen(station)) }

    fun choose(directions: Set<Direction>) {
        val changed = favorite.choosing(station, directions)
        chosen = changed.chosen(station)
        onChange(changed)
    }

    Group {
        item {
            CheckRow(chosen.isEmpty(), onChange = { choose(emptySet()) }) {
                Text(stringResource(R.string.directions_all), style = MaterialTheme.typography.titleMedium)
            }
        }
        station.directions.forEach { direction ->
            item {
                CheckRow(direction in chosen, onChange = { choose(if (it) chosen + direction else chosen - direction) }) {
                    LineBadge(direction.line)
                    Text(direction.destination, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, label: @Composable () -> Unit) {
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    // La direction choisie se détache des autres, en plus de sa case.
    val tint by Brand.shade(Brand.soft.copy(alpha = if (checked) 0.55f else 0f))
    Row(
        modifier = Modifier
            .toggleable(checked, interactions, LocalIndication.current, role = Role.Checkbox) {
                haptics.toggled(it)
                onChange(it)
            }
            .drawBehind { drawRect(tint) }
            .pressed(interactions, Press.CARD)
            .fillMaxWidth()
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
        Checkbox(checked, onCheckedChange = null, interactionSource = interactions)
    }
}
