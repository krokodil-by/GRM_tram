package fr.tramreims.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.engine.NearbyStation
import fr.tramreims.engine.StationSearch
import fr.tramreims.model.Station
import java.util.Locale

/** Tous les arrêts du réseau : par leur nom, ou autour de soi. */
@Composable
fun StopsScreen(
    state: TramState,
    phone: PhoneState,
    actions: MainActions,
    typing: Boolean,
    open: (Screen) -> Unit,
    onStar: (Station) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val stations = state.timetable?.stations.orEmpty()
    val results = remember(stations, query) { StationSearch.find(stations, query) }
    val around = phone.around
    val nearest = remember(stations, around) {
        if (around is Around.Found) StationSearch.nearest(stations, around.position) else emptyList()
    }
    val list = rememberLazyListState()

    fun LazyListScope.stationRows(found: List<NearbyStation>, group: String) {
        itemsIndexed(found, key = { _, it -> "$group ${it.station.id}" }) { index, (station, meters) ->
            StationRow(
                station = station,
                meters = meters,
                favorite = state.favorite(station.id) != null,
                index = index,
                count = found.size,
                onClick = { open(Screen.Stop(station.id)) },
                onStar = { onStar(station) },
            )
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Header {
            HeaderTitle(stringResource(R.string.tab_stops))
            SearchField(query, typing) {
                query = it
                list.requestScrollToItem(0)
            }
        }
        Column(Modifier.pageWidth().imePadding()) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp),
            ) {
                when {
                    stations.isEmpty() -> item { FirstDownload(state, actions) }
                    query.isNotBlank() -> {
                        if (results.isEmpty()) item { Hint(stringResource(R.string.search_empty)) }
                        stationRows(results.map { NearbyStation(it, null) }, "nom")
                    }
                    else -> {
                        item { AroundHeader(nearest, phone, actions) }
                        stationRows(nearest, "proche")
                        item { GroupTitle(pluralStringResource(R.plurals.stops_all, stations.size, stations.size)) }
                        stationRows(results.map { NearbyStation(it, null) }, "tous")
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, typing: Boolean, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    var opened by rememberSaveable { mutableStateOf(false) }
    // Le clavier s'ouvre si l'on vient pour chercher un nom, mais pas au retour d'un arrêt consulté.
    LaunchedEffect(Unit) {
        if (typing && !opened) focus.requestFocus()
        opened = true
    }
    TextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).focusRequester(focus),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 8.dp)) },
        trailingIcon = {
            AnimatedVisibility(query.isNotEmpty(), enter = fadeIn(Motion.value()) + scaleIn(Motion.glide()), exit = fadeOut(Motion.micro())) {
                IconAction(R.drawable.ic_close, stringResource(R.string.search_clear)) { onChange("") }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
        shape = Brand.plateShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Brand.field,
            unfocusedContainerColor = Brand.field,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** Invitation à chercher autour de soi, puis résultat de cette recherche. */
@Composable
private fun AroundHeader(nearest: List<NearbyStation>, phone: PhoneState, actions: MainActions) {
    val around = phone.around
    val found = (around as? Around.Found)?.takeIf { nearest.isNotEmpty() }
    AnimatedContent(found, transitionSpec = { Motion.swap() }, contentKey = { it != null }, label = "autour") {
        if (it != null) AroundTitle(it, phone, actions) else AroundInvitation(around, phone, actions)
    }
}

@Composable
private fun AroundTitle(around: Around.Found, phone: PhoneState, actions: MainActions) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            GroupTitle(stringResource(R.string.around), Modifier.weight(1f))
            IconAction(R.drawable.ic_locate, stringResource(R.string.around_again), actions::lookAround)
        }
        // À deux kilomètres près, l'ordre des arrêts n'est qu'indicatif.
        if (around.position.accuracy > ROUGH_ACCURACY && !phone.access.preciseLocation) {
            Column(Modifier.padding(bottom = 12.dp)) {
                Group {
                    item {
                        Item(
                            title = stringResource(R.string.location_rough),
                            text = stringResource(R.string.around_rough),
                            onClick = actions::allowPreciseLocation,
                            trailing = { Chevron() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AroundInvitation(around: Around?, phone: PhoneState, actions: MainActions) {
    val searching = around == Around.Searching
    Group {
        item {
            Item(
                title = stringResource(R.string.around),
                text = stringResource(
                    when {
                        searching -> R.string.around_searching
                        around is Around.Found -> R.string.around_far
                        around == Around.NotFound && !phone.access.locationEnabled -> R.string.around_disabled
                        around == Around.NotFound -> R.string.around_failed
                        else -> R.string.around_text
                    },
                ),
                icon = R.drawable.ic_locate,
                onClick = when {
                    searching -> null
                    around == Around.NotFound && !phone.access.locationEnabled -> actions::openLocationSettings
                    else -> actions::lookAround
                },
                trailing = { BusyMark(searching) { Chevron() } },
            )
        }
    }
}

@Composable
private fun LazyItemScope.StationRow(
    station: Station,
    meters: Double?,
    favorite: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onStar: () -> Unit,
) {
    CardPart(index, count, Modifier.animateItem(Motion.value(), Motion.glide(), Motion.micro())) {
        Row(
            modifier = Modifier.touchable(onClick = onClick).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(station.name, style = MaterialTheme.typography.titleMedium)
                    if (meters != null) {
                        Text(
                            text = distance(meters),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Brand.textSecondary,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
                LineBadges(station.lines)
            }
            Star(favorite, onChange = onStar)
        }
    }
}

/** « 350 m », « 1,2 km » : à vol d'oiseau, une précision plus fine serait trompeuse. */
@Composable
private fun distance(meters: Double): String {
    val locale: Locale = LocalConfiguration.current.locales[0]
    val rounded = (meters / 10).toInt() * 10
    return if (rounded < 1000) "%d m".format(locale, maxOf(rounded, 10)) else "%.1f km".format(locale, meters / 1000)
}

private const val ROUGH_ACCURACY = 500.0
