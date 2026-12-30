package fr.tramreims.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.StationSearch
import fr.tramreims.engine.emptyMessage
import fr.tramreims.model.Station

/** Recherche d'un arrêt par son nom, avec les lignes qui le desservent. */
@Composable
fun SearchScreen(state: TramState, onBack: () -> Unit, onSelect: (Station) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val stations = state.timetable?.stations.orEmpty()
    val results = remember(stations, query) { StationSearch.find(stations, query) }
    Scaffold { insets ->
        Column(Modifier.padding(insets).consumeWindowInsets(insets).imePadding()) {
            BackHeader(stringResource(R.string.stop_add), onBack)
            SearchField(query, onChange = { query = it })
            if (results.isEmpty()) {
                Text(
                    text = stringResource(if (stations.isEmpty()) state.emptyMessage(true)!! else R.string.search_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.padding(top = 8.dp)) {
                items(results, key = { it.id }) { station ->
                    StationItem(station, state.favorites.any { it.stationId == station.id }) { onSelect(station) }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    var opened by rememberSaveable { mutableStateOf(false) }
    // Le clavier s'ouvre avec l'écran, mais pas au retour d'un arrêt consulté.
    LaunchedEffect(Unit) {
        if (!opened) focus.requestFocus()
        opened = true
    }
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).focusRequester(focus),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton({ onChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
    )
}

@Composable
private fun StationItem(station: Station, favorite: Boolean, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        supportingContent = {
            FlowRow(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                station.lines.forEach { LineBadge(it) }
            }
        },
        trailingContent = if (favorite) {
            { Icon(painterResource(R.drawable.ic_check), stringResource(R.string.search_favorite)) }
        } else {
            null
        },
    ) {
        Text(station.name)
    }
}
