package fr.tramreims.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.WaitTime
import fr.tramreims.model.Theme
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Widget, suivi en direct, apparence, position et données. */
@Composable
fun SettingsScreen(state: TramState, phone: PhoneState, actions: MainActions, open: (Screen) -> Unit) = Page {
    Text(
        text = stringResource(R.string.settings),
        style = MaterialTheme.typography.headlineLarge,
        modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 20.dp).semantics { heading() },
    )
    Group {
        item {
            Item(
                title = stringResource(R.string.widget_title),
                text = stringResource(R.string.widget_summary),
                icon = R.drawable.ic_widget,
                onClick = { open(Screen.Widget) },
                trailing = { Chevron() },
            )
        }
        item {
            SwitchItem(
                title = stringResource(R.string.live),
                text = stringResource(R.string.live_summary),
                icon = R.drawable.ic_live,
                checked = phone.live,
                onChange = actions::setLive,
            )
        }
        if (phone.live && !phone.access.notifications) {
            item {
                Item(
                    title = stringResource(R.string.notifications_allow),
                    text = stringResource(R.string.notifications_denied),
                    onClick = actions::allowNotifications,
                    trailing = { Chevron() },
                )
            }
        }
    }
    Hint(stringResource(R.string.live_text))
    PositionGroup(phone, actions)
    Group(stringResource(R.string.display_theme)) {
        item {
            Box(Modifier.padding(16.dp)) {
                Choices(
                    choices = Theme.entries,
                    selected = state.display.theme,
                    label = { stringResource(it.label) },
                    onSelect = { actions.setDisplay(state.display.copy(theme = it)) },
                )
            }
        }
    }
    TimetableGroup(state, actions)
    Group("") {
        item {
            Item(
                title = stringResource(R.string.about),
                text = stringResource(R.string.about_summary),
                icon = R.drawable.ic_info,
                onClick = { open(Screen.About) },
                trailing = { Chevron() },
            )
        }
    }
}

private val Theme.label: Int
    get() = when (this) {
        Theme.SYSTEM -> R.string.theme_system
        Theme.LIGHT -> R.string.theme_light
        Theme.DARK -> R.string.theme_dark
    }

/** Autorisations de position, toutes facultatives, de la moins à la plus étendue. */
@Composable
private fun PositionGroup(phone: PhoneState, actions: MainActions) {
    val access = phone.access
    Group(stringResource(R.string.stop_nearest)) {
        if (!access.location) {
            item {
                Item(
                    title = stringResource(R.string.location_allow),
                    text = stringResource(R.string.location_text),
                    icon = R.drawable.ic_nearest,
                    onClick = actions::allowLocation,
                    trailing = { Chevron() },
                )
            }
            return@Group
        }
        item {
            Item(
                title = stringResource(if (access.preciseLocation) R.string.location_precise else R.string.location_rough),
                text = stringResource(if (access.preciseLocation) R.string.location_precise_text else R.string.location_rough_text),
                icon = R.drawable.ic_nearest,
                onClick = if (access.preciseLocation) null else actions::allowPreciseLocation,
                trailing = if (access.preciseLocation) null else ({ Chevron() }),
            )
        }
        if (!access.backgroundLocationOffered) {
            item {
                Item(
                    title = stringResource(R.string.location_locked),
                    text = stringResource(R.string.location_locked_text),
                    icon = R.drawable.ic_lock,
                )
            }
        } else if (!access.backgroundLocation) {
            item {
                Item(
                    title = stringResource(R.string.location_background_allow),
                    text = stringResource(if (phone.live) R.string.location_background_live else R.string.location_background_text),
                    icon = R.drawable.ic_lock,
                    onClick = actions::allowBackgroundLocation,
                    trailing = { Chevron() },
                )
            }
        }
    }
    Hint(stringResource(R.string.location_privacy))
}

@Composable
private fun TimetableGroup(state: TramState, actions: MainActions) {
    val timetable = state.timetable
    val locale = LocalConfiguration.current.locales[0]
    Group(stringResource(R.string.data_title)) {
        if (timetable != null) {
            item {
                val lastDay = timetable.lastDay?.let(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)::format)
                val lines = pluralStringResource(R.plurals.lines, timetable.lines.size, timetable.lines.size)
                val stops = pluralStringResource(R.plurals.stops, timetable.stations.size, timetable.stations.size)
                Item(
                    title = "$lines · $stops",
                    text = lastDay?.let { stringResource(R.string.data_valid, it) },
                    icon = R.drawable.ic_schedule,
                )
            }
        }
        item {
            val checkedAt = state.timetableCheckedAt?.atZone(state.zone)
            val checked = checkedAt?.let {
                val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(it)
                stringResource(R.string.data_checked, day, WaitTime.clockTime(it.toInstant(), state.zone))
            }
            Item(
                title = stringResource(if (state.updatingTimetable) R.string.data_updating else R.string.data_update),
                text = if (state.timetableFailed) stringResource(R.string.data_failed) else checked,
                icon = R.drawable.ic_update,
                onClick = if (state.updatingTimetable) null else actions::updateTimetable,
                trailing = if (state.updatingTimetable) {
                    { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
fun Chevron() = Icon(painterResource(R.drawable.ic_next), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
