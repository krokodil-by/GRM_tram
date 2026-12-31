package fr.tramreims.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Favorite
import java.io.Serializable
import kotlinx.coroutines.launch

sealed interface Screen : Serializable {
    data object Home : Screen

    /** @param typing vrai pour ouvrir aussitôt le clavier. */
    data class Stops(val typing: Boolean = false) : Screen
    data object Settings : Screen
    data class Stop(val stationId: String) : Screen
    data class Edit(val stationId: String) : Screen
    data object Widget : Screen
    data object About : Screen
    data object Privacy : Screen
    data object Licenses : Screen
}

/** Onglets de la barre de navigation. */
private enum class Tab(val screen: Screen, val label: Int, val icon: Int, val selectedIcon: Int) {
    HOME(Screen.Home, R.string.tab_departures, R.drawable.ic_departures, R.drawable.ic_departures_on),
    STOPS(Screen.Stops(), R.string.tab_stops, R.drawable.ic_search, R.drawable.ic_search),
    SETTINGS(Screen.Settings, R.string.settings, R.drawable.ic_settings, R.drawable.ic_settings_on),
    ;

    companion object {
        fun of(screen: Screen): Tab? = when (screen) {
            Screen.Home -> HOME
            is Screen.Stops -> STOPS
            Screen.Settings -> SETTINGS
            else -> null
        }
    }
}

/** Enchaînement des écrans de l'application : « Retour » revient au précédent, et enfin à l'accueil. */
@Composable
fun MainScreen(state: TramState, phone: PhoneState, actions: MainActions) {
    var stack by rememberSaveable { mutableStateOf(listOf<Screen>(Screen.Home)) }
    val saved = rememberSaveableStateHolder()
    /** Favori dont on choisit les directions, dans un panneau posé sur l'écran. */
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    fun open(screen: Screen) {
        stack = when {
            screen == Screen.Home -> listOf(Screen.Home)
            Tab.of(screen) != null -> listOf(Screen.Home, screen)
            else -> stack + screen
        }
    }

    /** Rouvert plus tard, un écran fermé repartira de zéro. */
    fun back() {
        if (stack.size == 1) return
        saved.removeState(stack.last())
        stack = stack.dropLast(1)
    }

    /** Ajoute l'arrêt aux favoris, puis propose d'en choisir les directions ; ou l'en retire, ce qui s'annule. */
    fun toggleFavorite(stationId: String) {
        val favorite = state.favorite(stationId)
        val station = state.timetable?.station(stationId)
        scope.launch {
            suspend fun offer(message: Int, action: Int): Boolean {
                snackbars.currentSnackbarData?.dismiss()
                val text = resources.getString(message)
                return snackbars.showSnackbar(text, resources.getString(action), duration = SnackbarDuration.Short) ==
                    SnackbarResult.ActionPerformed
            }
            if (favorite != null) {
                actions.delete(favorite)
                if (offer(R.string.favorite_deleted, R.string.undo)) actions.save(favorite, state.favorites.indexOf(favorite))
            } else if (station != null) {
                actions.save(Favorite.of(station))
                if (station.directions.size > 1) {
                    choosing = stationId
                } else if (offer(R.string.favorite_added, R.string.favorite_edit)) {
                    open(Screen.Edit(stationId))
                }
            }
        }
    }

    BackHandler(enabled = stack.size > 1) { back() }
    val visited = stack.filterIsInstance<Screen.Stop>().lastOrNull()?.stationId
    LaunchedEffect(visited) { actions.visit(visited) }

    Scaffold(
        containerColor = Brand.page,
        snackbarHost = { SnackbarHost(snackbars) { Snackbar(it, shape = Brand.plateShape) } },
        // Le bandeau de chaque écran se prolonge jusqu'en haut du téléphone.
        contentWindowInsets = WindowInsets(0),
        bottomBar = { NavigationBar(stack.last { Tab.of(it) != null }, ::open) },
    ) { insets ->
        AnimatedContent(
            targetState = stack,
            modifier = Modifier.padding(insets).consumeWindowInsets(insets),
            transitionSpec = {
                val (from, to) = initialState.depth to targetState.depth
                val side = if (to > from) 1 else -1
                if (from == to) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    (slideInHorizontally { side * it / 6 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -side * it / 6 } + fadeOut())
                }
            },
            contentKey = { it.last() },
            label = "écran",
        ) { shown ->
            val screen = shown.last()
            saved.SaveableStateProvider(screen) {
                when (screen) {
                    Screen.Home -> HomeScreen(state, phone, actions, ::open) { choosing = it }
                    is Screen.Stops -> StopsScreen(state, phone, actions, screen.typing, ::open) { toggleFavorite(it.id) }
                    Screen.Settings -> SettingsScreen(state, phone, actions, ::open)
                    is Screen.Stop -> StopScreen(
                        stationId = screen.stationId,
                        state = state,
                        actions = actions,
                        onBack = ::back,
                        onStar = { toggleFavorite(screen.stationId) },
                        onEdit = { open(Screen.Edit(screen.stationId)) },
                        onDirections = { choosing = it },
                    )
                    is Screen.Edit -> FavoriteScreen(screen.stationId, state, actions, ::back) {
                        back()
                        toggleFavorite(screen.stationId)
                    }
                    Screen.Widget -> WidgetScreen(state, phone, actions, ::back) { choosing = it }
                    Screen.About -> AboutScreen(actions, ::back, ::open)
                    Screen.Privacy -> PrivacyScreen(::back)
                    Screen.Licenses -> LicensesScreen(::back)
                }
            }
        }
    }

    choosing?.let(state::directionChoice)?.let { (favorite, station) ->
        DirectionSheet(
            favorite = favorite,
            station = station,
            onChange = { actions.save(it) },
            onEdit = {
                choosing = null
                open(Screen.Edit(station.id))
            },
            onClose = { choosing = null },
        )
    }
}

/** Nombre d'écrans ouverts par-dessus un onglet. */
private val List<Screen>.depth: Int get() = count { Tab.of(it) == null }

@Composable
private fun NavigationBar(current: Screen, onSelect: (Screen) -> Unit) {
    val selected = Tab.of(current)
    Surface(color = Brand.card) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars), Alignment.Center) {
            Row(
                modifier = Modifier.widthIn(max = 560.dp).selectableGroup().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tab.entries.forEach { tab -> TabButton(tab, tab == selected, Modifier.weight(1f)) { onSelect(tab.screen) } }
            }
        }
    }
}

@Composable
private fun TabButton(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides if (selected) Brand.onSoft else Brand.textSecondary) {
        Column(
            modifier = modifier
                .clip(Brand.plateShape)
                .background(if (selected) Brand.soft else Color.Transparent)
                .selectable(selected, role = Role.Tab, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), null, Modifier.size(24.dp))
            Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
