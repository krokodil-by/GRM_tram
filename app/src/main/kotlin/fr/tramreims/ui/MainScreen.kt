package fr.tramreims.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import fr.tramreims.data.TramState
import java.io.Serializable

private sealed interface Screen : Serializable {
    data object Home : Screen
    data object Search : Screen
    data object Settings : Screen
    data class Stop(val stationId: String) : Screen
}

/** Enchaînement des écrans de l'application : « Retour » revient au précédent. */
@Composable
fun MainScreen(state: TramState, access: Access, live: Boolean, actions: MainActions) {
    var stack by rememberSaveable { mutableStateOf(listOf<Screen>(Screen.Home)) }
    val saved = rememberSaveableStateHolder()

    fun open(screen: Screen) {
        stack = stack + screen
    }

    /** Ferme [count] écrans ; rouverts plus tard, ils repartiront de zéro. */
    fun back(count: Int = 1) {
        stack.takeLast(count).forEach(saved::removeState)
        stack = stack.dropLast(count)
    }

    BackHandler(enabled = stack.size > 1) { back() }
    Crossfade(stack.last(), label = "écran") { screen ->
        saved.SaveableStateProvider(screen) {
            when (screen) {
                Screen.Home -> HomeScreen(
                    state = state,
                    access = access,
                    actions = actions,
                    onSettings = { open(Screen.Settings) },
                    onAdd = { open(Screen.Search) },
                    onEdit = { open(Screen.Stop(it.stationId)) },
                )
                Screen.Search -> SearchScreen(
                    state = state,
                    onBack = ::back,
                    onSelect = { open(Screen.Stop(it.id)) },
                )
                Screen.Settings -> SettingsScreen(
                    state = state,
                    access = access,
                    live = live,
                    actions = actions,
                    onBack = ::back,
                    onAdd = { open(Screen.Search) },
                    onEdit = { open(Screen.Stop(it.stationId)) },
                )
                is Screen.Stop -> FavoriteScreen(
                    stationId = screen.stationId,
                    state = state,
                    actions = actions,
                    onBack = ::back,
                    // Un arrêt ajouté depuis la recherche ferme aussi celle-ci.
                    onAdded = { back(stack.size - stack.indexOf(Screen.Search)) },
                )
            }
        }
    }
}
