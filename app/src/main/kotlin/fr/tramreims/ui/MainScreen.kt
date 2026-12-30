package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import fr.tramreims.engine.WaitTime
import fr.tramreims.model.TramStop

/** Gestes de l'utilisateur, mis en œuvre par [MainActivity]. */
interface MainActions {
    fun refresh()

    /** Null : choix automatique selon la position. */
    fun chooseStop(stop: TramStop?)
    fun setLive(enabled: Boolean)

    /** Renvoie faux si le lanceur ne sait pas ajouter un widget à la demande. */
    fun addWidget(): Boolean
    fun allowLocation()
    fun allowPreciseLocation()
    fun allowBackgroundLocation()
    fun allowNotifications()
    fun openLocationSettings()
}

@Composable
fun MainScreen(state: TramState, access: Access, live: Boolean, actions: MainActions) {
    Scaffold { insets ->
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(insets)
                .padding(PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(state, actions)
            StopSelector(state, actions)
            if (state.automatic) PositionNotice(access, actions)
            Passages(state)
            Spacer(Modifier.height(8.dp))
            SettingsSections(state, access, live, actions)
        }
    }
}

@Composable
private fun Header(state: TramState, actions: MainActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = state.stop.displayName,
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
    }
}

/** Origine des horaires affichés : temps réel, avec son heure, ou grille théorique. */
@Composable
private fun SourceLine(state: TramState) {
    val realtime = state.board?.realtimeAvailable == true
    val text = when {
        state.board == null -> return
        realtime -> stringResource(
            R.string.realtime_header,
            state.realtimeAt?.let { WaitTime.clockTime(it, state.zone) }.orEmpty(),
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

@Composable
private fun StopSelector(state: TramState, actions: MainActions) {
    val choices = listOf<TramStop?>(null) + TramStop.entries
    val selected = if (state.automatic) null else state.stop
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, choice ->
            SegmentedButton(
                selected = choice == selected,
                onClick = { actions.chooseStop(choice) },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                label = { Text(choice?.shortName ?: stringResource(R.string.automatic), maxLines = 1) },
            )
        }
    }
}
