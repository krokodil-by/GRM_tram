package fr.tramreims.ui

import android.os.Build
import android.util.SizeF
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import fr.tramreims.R
import fr.tramreims.data.TramState
import fr.tramreims.model.Display
import fr.tramreims.widget.WidgetRenderer

/** Contenu du widget, aperçu en vraie grandeur, et façon de le poser sur le téléphone. */
@Composable
fun WidgetScreen(
    state: TramState,
    phone: PhoneState,
    actions: MainActions,
    onBack: () -> Unit,
    onDirections: (stationId: String) -> Unit,
) = SubScreen(onBack, stringResource(R.string.widget_title)) {
    Page {
        WidgetPreview(state)
        ContentGroup(state, phone, actions, onDirections)
        HomeScreenGroup(actions)
        LockScreenGroup(phone, actions)
    }
}

/** Le vrai widget, dessiné par le même code que sur l'écran d'accueil. */
@Composable
private fun WidgetPreview(state: TramState) {
    val description = stringResource(R.string.widget_preview)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(PREVIEW_HEIGHT)
            .clip(RoundedCornerShape(28.dp))
            .background(Brand.accent)
            .padding(18.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val size = SizeF(maxWidth.value, maxHeight.value)
        AndroidView(
            factory = { FrameLayout(it) },
            modifier = Modifier.fillMaxSize(),
            update = { frame ->
                val board = state.board ?: return@AndroidView
                val views = WidgetRenderer(frame.context).renderAt(size, state, board.computedAt, countdown = true)
                frame.show(views, state.preview)
            },
        )
    }
}

/** Ce qui change l'allure du widget, et non les seuls horaires. */
private val TramState.preview: Any
    get() = listOf(display, favorite?.stationId, board?.directions?.map { it.direction })

/** Met l'aperçu à jour sur place ou, si son contenu a changé, fond le nouveau par-dessus l'ancien. */
private fun FrameLayout.show(views: RemoteViews, content: Any) {
    val current = getChildAt(childCount - 1)
    if (current?.tag == content) {
        try {
            return views.reapply(context, current)
        } catch (_: RuntimeException) {
            // Un autre gabarit : la vue est à refaire.
        }
    }
    val next = views.apply(context, this)
    next.tag = content
    addView(next)
    if (current == null) return
    next.alpha = 0f
    next.animate().alpha(1f).setDuration(Motion.COMPONENT.toLong()).withEndAction {
        while (childCount > 0 && getChildAt(0) !== next) removeViewAt(0)
    }
}

@Composable
private fun ContentGroup(
    state: TramState,
    phone: PhoneState,
    actions: MainActions,
    onDirections: (stationId: String) -> Unit,
) {
    val display = state.display
    val choice = state.favorite?.let { state.directionChoice(it.stationId) }
    Group(stringResource(R.string.widget_content)) {
        if (state.favorites.size > 1 || choice != null) {
            item("arrêt") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
                    Text(state.favorite?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.favorites.size > 1) StopChooser(state, phone.access, actions)
                        choice?.let { (favorite, station) ->
                            DirectionChooser(favorite, station) { onDirections(station.id) }
                        }
                    }
                }
            }
        }
        item("lignes") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.display_rows), style = MaterialTheme.typography.titleMedium)
                Choices(
                    choices = listOf(null) + (1..Display.MAX_ROWS),
                    selected = display.rows,
                    label = { it?.toString() ?: stringResource(R.string.automatic) },
                    onSelect = { actions.setDisplay(display.copy(rows = it)) },
                )
            }
        }
        item("suivant") {
            SwitchItem(
                title = stringResource(R.string.display_second),
                text = stringResource(R.string.display_second_text),
                icon = null,
                checked = display.second,
                onChange = { actions.setDisplay(display.copy(second = it)) },
            )
        }
    }
    Hint(stringResource(R.string.display_rows_text))
}

@Composable
private fun HomeScreenGroup(actions: MainActions) {
    var unsupported by rememberSaveable { mutableStateOf(false) }
    GroupTitle(stringResource(R.string.widget_home_title))
    MainButton(stringResource(R.string.widget_add), Modifier.fillMaxWidth(), R.drawable.ic_add_home) {
        unsupported = !actions.addWidget()
    }
    AnimatedVisibility(unsupported, enter = Motion.open, exit = Motion.close, label = "indisponible") {
        Hint(stringResource(R.string.widget_add_unsupported))
    }
}

/**
 * Les Pixel acceptent tous les widgets sur l'écran de verrouillage depuis Android 16 QPR2. Chaque
 * autre marque décide pour les siens, et Android ne permet pas de le savoir : pas de marche à suivre
 * précise, mais une solution qui fonctionne partout.
 */
@Composable
private fun LockScreenGroup(phone: PhoneState, actions: MainActions) {
    val pixel = Build.MANUFACTURER.equals("Google", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
    Group(stringResource(R.string.widget_lock_title)) {
        if (pixel) {
            item {
                Step(1, stringResource(R.string.widget_lock_step_1)) {
                    SoftButton(
                        text = stringResource(R.string.widget_lock_settings),
                        modifier = Modifier.padding(top = 10.dp),
                        onClick = actions::openLockScreenSettings,
                    )
                }
            }
            item { Step(2, stringResource(R.string.widget_lock_step_2)) }
            item { Step(3, stringResource(R.string.widget_lock_step_3)) }
        } else {
            item {
                Item(
                    title = stringResource(R.string.widget_lock_other),
                    text = stringResource(R.string.widget_lock_other_text),
                    icon = R.drawable.ic_lock,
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
        }
    }
}

@Composable
private fun Step(number: Int, text: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Tile { Text("$number", style = MaterialTheme.typography.titleLarge) }
        Column(Modifier.weight(1f).heightIn(min = 42.dp), verticalArrangement = Arrangement.Center) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            action()
        }
    }
}

private val PREVIEW_HEIGHT = 226.dp
