package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState

/** Ce qui empêche, le cas échéant, de choisir l'arrêt le plus proche. */
@Composable
fun PositionNotice(access: Access, actions: MainActions) {
    when {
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
    }
}

@Composable
private fun Notice(text: String, button: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick, Modifier.align(Alignment.End)) { Text(button) }
        }
    }
}

@Composable
fun SettingsSections(state: TramState, access: Access, live: Boolean, actions: MainActions) {
    WidgetSection(actions)
    HorizontalDivider()
    LiveSection(access, live, actions)
    HorizontalDivider()
    if (state.automatic && access.location) {
        LocationSection(access, live, actions)
        HorizontalDivider()
    }
    Section(stringResource(R.string.data_title)) {
        Paragraph(stringResource(R.string.data_text))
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
        Paragraph(stringResource(R.string.widget_lock_text))
    }
}

@Composable
private fun LiveSection(access: Access, live: Boolean, actions: MainActions) {
    Section(title = null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = live, role = Role.Switch, onValueChange = actions::setLive),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.live),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = live, onCheckedChange = null)
        }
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
private fun Section(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        content()
    }
}

/** Bouton discret, aligné sur le texte qu'il complète. */
@Composable
private fun LinkButton(text: String, onClick: () -> Unit) =
    TextButton(onClick, contentPadding = PaddingValues(vertical = 8.dp)) { Text(text) }

@Composable
private fun Paragraph(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
