package fr.tramreims.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.Theme
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Favoris, affichage du widget, autorisations et données. */
@Composable
fun SettingsScreen(
    state: TramState,
    access: Access,
    live: Boolean,
    actions: MainActions,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Favorite) -> Unit,
) {
    Scaffold { insets ->
        Column(Modifier.padding(insets)) {
            BackHeader(stringResource(R.string.settings), onBack)
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                FavoritesSection(state, onAdd, onEdit)
                HorizontalDivider()
                DisplaySection(state.display, actions)
                HorizontalDivider()
                WidgetSection(actions)
                HorizontalDivider()
                LiveSection(access, live, actions)
                HorizontalDivider()
                if (state.automatic && access.location) {
                    LocationSection(access, live, actions)
                    HorizontalDivider()
                }
                DataSection(state, actions)
            }
        }
    }
}

@Composable
private fun FavoritesSection(state: TramState, onAdd: () -> Unit, onEdit: (Favorite) -> Unit) {
    Section(stringResource(R.string.favorites_title)) {
        state.favorites.forEach { favorite ->
            val station = state.timetable?.station(favorite.stationId)
            val lines = station?.directions.orEmpty().filter(favorite::shows).map { it.line }.distinct()
            Column(
                modifier = Modifier.fillMaxWidth().clickable { onEdit(favorite) }.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(favorite.name, style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    lines.forEach { LineBadge(it) }
                }
            }
        }
        LinkButton(stringResource(R.string.stop_add), onAdd)
    }
}

@Composable
private fun DisplaySection(display: Display, actions: MainActions) {
    Section(stringResource(R.string.display_title)) {
        Subtitle(stringResource(R.string.display_rows))
        Choices(
            choices = listOf(null) + (1..Display.MAX_ROWS),
            selected = display.rows,
            label = { it?.toString() ?: stringResource(R.string.automatic) },
            onSelect = { actions.setDisplay(display.copy(rows = it)) },
        )
        Paragraph(stringResource(R.string.display_rows_text))
        SwitchRow(
            title = stringResource(R.string.display_second),
            checked = display.second,
            onChange = { actions.setDisplay(display.copy(second = it)) },
        )
        Paragraph(stringResource(R.string.display_second_text))
        Subtitle(stringResource(R.string.display_theme))
        Choices(
            choices = Theme.entries,
            selected = display.theme,
            label = {
                stringResource(
                    when (it) {
                        Theme.SYSTEM -> R.string.theme_system
                        Theme.LIGHT -> R.string.theme_light
                        Theme.DARK -> R.string.theme_dark
                    },
                )
            },
            onSelect = { actions.setDisplay(display.copy(theme = it)) },
        )
    }
}

@Composable
private fun WidgetSection(actions: MainActions) {
    var unsupported by rememberSaveable { mutableStateOf(false) }
    Section(stringResource(R.string.widget_title)) {
        Paragraph(stringResource(R.string.widget_home_text))
        FilledTonalButton(onClick = { unsupported = !actions.addWidget() }) {
            Text(stringResource(R.string.widget_add))
        }
        if (unsupported) Paragraph(stringResource(R.string.widget_add_unsupported))
        Subtitle(stringResource(R.string.widget_lock_title))
        Paragraph(stringResource(R.string.widget_lock_step_1))
        LinkButton(stringResource(R.string.widget_lock_settings), actions::openLockScreenSettings)
        Paragraph(stringResource(R.string.widget_lock_step_2))
        Paragraph(stringResource(R.string.widget_lock_step_3))
    }
}

@Composable
private fun LiveSection(access: Access, live: Boolean, actions: MainActions) {
    Section(stringResource(R.string.live)) {
        SwitchRow(stringResource(R.string.live_switch), live, actions::setLive)
        Paragraph(stringResource(R.string.live_text))
        if (live && !access.notifications) {
            Paragraph(stringResource(R.string.notifications_denied))
            LinkButton(stringResource(R.string.notifications_allow), actions::allowNotifications)
        }
    }
}

@Composable
private fun LocationSection(access: Access, live: Boolean, actions: MainActions) {
    Section(stringResource(R.string.location_title)) {
        Paragraph(stringResource(R.string.location_privacy))
        if (!access.backgroundLocation) {
            Paragraph(stringResource(if (live) R.string.location_background_live else R.string.location_background_text))
            LinkButton(stringResource(R.string.location_background_allow), actions::allowBackgroundLocation)
        }
        if (!access.preciseLocation) {
            Paragraph(stringResource(R.string.location_precise_text))
            LinkButton(stringResource(R.string.location_precise_allow), actions::allowPreciseLocation)
        }
    }
}

@Composable
private fun DataSection(state: TramState, actions: MainActions) {
    val checkedAt = state.timetableCheckedAt?.atZone(state.zone)
    Section(stringResource(R.string.data_title)) {
        state.timetable?.let { timetable ->
            val lastDay = timetable.lastDay?.let(longDate::format).orEmpty()
            Paragraph(stringResource(R.string.data_network, timetable.lines.size, timetable.stations.size, lastDay))
        }
        if (checkedAt != null) Paragraph(stringResource(R.string.data_checked, dateTime.format(checkedAt)))
        if (state.timetableFailed) Paragraph(stringResource(R.string.data_failed))
        FilledTonalButton(onClick = actions::updateTimetable, enabled = !state.updatingTimetable) {
            Text(stringResource(if (state.updatingTimetable) R.string.data_updating else R.string.data_update))
        }
        Paragraph(stringResource(R.string.data_text))
    }
}

private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
private val dateTime = DateTimeFormatter.ofPattern("d MMMM 'à' HH:mm", Locale.FRENCH)

@Composable
private fun <T> Choices(choices: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, choice ->
            val text = label(choice)
            SegmentedButton(
                selected = choice == selected,
                onClick = { onSelect(choice) },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                // Un mot prend deux fois la place d'un chiffre.
                modifier = Modifier.weight(if (text.length > 1) 2f else 1f),
                // La coche prendrait la place du texte ; la couleur suffit à montrer le choix.
                icon = {},
                label = { Text(text, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun Subtitle(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
)
