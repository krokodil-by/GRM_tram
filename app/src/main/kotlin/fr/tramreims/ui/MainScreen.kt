package fr.tramreims.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Favorite
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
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

    // Le geste de retour d'Android montre déjà l'écran précédent sous le doigt ; relâché, il finit sa course.
    val shift = remember { SeekableTransitionState(stack) }
    LaunchedEffect(stack) {
        // Le nouvel écran est d'abord composé, encore invisible : sa transition ne part qu'ensuite, et en entier.
        if (!shift.moving && shift.targetState != stack) shift.seekTo(0f, stack)
        if (shift.moving) shift.animateTo(stack)
    }
    PredictiveBackHandler(enabled = stack.size > 1) { gesture ->
        val previous = stack.dropLast(1)
        try {
            gesture.collect { shift.seekTo(it.progress * BACK_PREVIEW, previous) }
            back()
        } catch (cancelled: CancellationException) {
            scope.launch { shift.animateTo(stack) }
            throw cancelled
        }
    }
    val visited = stack.filterIsInstance<Screen.Stop>().lastOrNull()?.stationId
    LaunchedEffect(visited) {
        // Un arrêt quitté garde ses horaires jusqu'à ce que son écran ait fini de partir.
        if (visited == null) snapshotFlow { shift.currentState == stack }.first { it }
        actions.visit(visited)
    }

    Scaffold(
        containerColor = Brand.page,
        snackbarHost = { SnackbarHost(snackbars) { Snackbar(it, shape = Brand.plateShape) } },
        // Le bandeau de chaque écran se prolonge jusqu'en haut du téléphone.
        contentWindowInsets = WindowInsets(0),
        bottomBar = { NavigationBar(stack.last { Tab.of(it) != null }, ::open) },
    ) { insets ->
        val transition = rememberTransition(shift, label = "écran")
        val bands = remember { HashMap<Screen, Band>() }
        transition.AnimatedContent(
            modifier = Modifier.padding(insets).consumeWindowInsets(insets).joinedBands(shift, bands),
            transitionSpec = { change(initialState, targetState) },
            contentKey = { it.last() },
        ) { shown ->
            val screen = shown.last()
            val band = remember { Band().also { it.shared = { shift.moving } } }.also { bands[screen] = it }
            saved.SaveableStateProvider(screen) {
                CompositionLocalProvider(LocalBand provides band) {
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

private val List<Screen>.tab: Tab get() = Tab.of(last { Tab.of(it) != null })!!

/**
 * D'un onglet à l'autre, les écrans glissent ensemble du côté où se trouve l'onglet touché. Un écran secondaire
 * arrive par-dessus le précédent, qui recule un peu, et repart d'où il est venu.
 */
private fun change(from: List<Screen>, to: List<Screen>): ContentTransform {
    fun <T> move() = Motion.screen<T>()
    fun enter() = fadeIn(tween(Motion.VALUE, Motion.MICRO / 4, LinearOutSlowInEasing))
    fun leave() = fadeOut(tween(Motion.MICRO))
    val deeper = to.depth - from.depth
    return when {
        deeper > 0 -> slideInHorizontally(move()) { it / 4 } + enter() togetherWith
            slideOutHorizontally(move()) { -it / 12 } + leave()
        // Celui qui part reste au-dessus et visible assez longtemps pour suivre le geste de retour.
        deeper < 0 -> (slideInHorizontally(move()) { -it / 12 } + enter() togetherWith
            slideOutHorizontally(move()) { it / 4 } + fadeOut(tween(Motion.VALUE, easing = LinearEasing))).apply { targetContentZIndex = to.depth.toFloat() }
        else -> {
            val side = if (to.tab > from.tab) 1 else -1
            slideInHorizontally(move()) { side * it / 7 } + enter() togetherWith
                slideOutHorizontally(move()) { -side * it / 7 } + leave()
        }
    }.let { ContentTransform(it.targetContentEnter, it.initialContentExit, to.depth.toFloat(), sizeTransform = null) }
}

private val SeekableTransitionState<*>.moving: Boolean get() = currentState != targetState

/** Part de la transition que découvre le geste de retour avant d'être confirmé. */
private const val BACK_PREVIEW = 0.35f

/**
 * Sous les écrans qui se croisent, un seul bandeau vert pétrole passe de la hauteur du premier à celle du
 * second. Les écrans s'effacent l'un dans l'autre ; lui ne clignote pas.
 */
@Composable
private fun Modifier.joinedBands(shift: SeekableTransitionState<List<Screen>>, bands: Map<Screen, Band>): Modifier {
    val color = Brand.header
    val status = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    val joined = remember { JoinedBand() }
    return drawBehind {
        if (!shift.moving) {
            joined.target = null
            return@drawBehind
        }
        fun bottom(screens: List<Screen>) = maxOf(bands[screens.last()]?.bottom() ?: 0f, status)
        if (joined.target != shift.targetState) {
            // Interrompue, une transition repart de la hauteur où elle en était.
            joined.from = if (joined.target == null) bottom(shift.currentState) else joined.bottom
            joined.target = shift.targetState
        }
        val bottom = lerp(joined.from, bottom(shift.targetState), Motion.move.transform(shift.fraction))
        joined.bottom = bottom
        val radius = HEADER_RADIUS.toPx()
        drawRoundRect(color, Offset(0f, -radius), Size(size.width, bottom + radius), CornerRadius(radius))
    }
}

/** Hauteurs du bandeau partagé, d'une image à la suivante. */
private class JoinedBand {
    var target: List<Screen>? = null
    var from = 0f
    var bottom = 0f
}

@Composable
private fun NavigationBar(current: Screen, onSelect: (Screen) -> Unit) {
    val selected = Tab.of(current)
    val mark = remember { SlidingMark() }
    Surface(color = Brand.card) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars), Alignment.Center) {
            Row(
                modifier = Modifier.widthIn(max = 560.dp).selectableGroup().padding(horizontal = 12.dp, vertical = 8.dp)
                    .slidingMark(mark, selected, Brand.soft, Brand.plateShape),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tab.entries.forEach { tab ->
                    TabButton(tab, tab == selected, Modifier.weight(1f).markTarget(mark, tab)) { onSelect(tab.screen) }
                }
            }
        }
    }
}

/** L'icône de l'onglet choisi se remplit pendant que le repère glisse jusqu'à lui. */
@Composable
private fun TabButton(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color by Brand.shade(if (selected) Brand.onSoft else Brand.textSecondary)
    val filled = animateFloatAsState(if (selected) 1f else 0f, Motion.value(), label = "icône")
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .clip(Brand.plateShape)
            .selectable(selected, interactions, LocalIndication.current, role = Role.Tab) {
                if (!selected) haptics.picked()
                onClick()
            }
            .pressed(interactions, Press.BUTTON)
            .heightIn(min = 56.dp)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box {
            Icon(painterResource(tab.icon), null, Modifier.size(24.dp).graphicsLayer { alpha = 1f - filled.value }, color)
            Icon(painterResource(tab.selectedIcon), null, Modifier.size(24.dp).graphicsLayer { alpha = filled.value }, color)
        }
        Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}
