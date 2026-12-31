package fr.tramreims.ui

import android.app.Application
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import fr.tramreims.FakeGtfs
import fr.tramreims.Samples
import fr.tramreims.data.TramState
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.PassageStatus.CANCELLED
import fr.tramreims.model.PassageStatus.SCHEDULED
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Écrans de l'application dans un état choisi ; les gestes le modifient comme le ferait [MainActivity]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w448dp-h2400dp-xhdpi", application = Application::class)
abstract class ScreenTest {
    /** Vitesse des animations, comme la règlent les options d'accessibilité d'Android : 0 pour les supprimer. */
    protected open val motionScale: Float get() = 1f

    @get:Rule
    val compose = createComposeRule(object : MotionDurationScale { override val scaleFactor get() = motionScale })

    protected var state by mutableStateOf(TramState())
    protected var phone by mutableStateOf(PhoneState())
    protected var night by mutableStateOf(false)
    protected val calls = ArrayList<String>()

    /** Arrêt dont l'écran demande les horaires, favori ou non. */
    protected var visited: String? = null

    private val actions = object : MainActions {
        override fun refresh() = CompletableDeferred(Unit).also { calls += "actualiser" }
        override fun visit(stationId: String?) { visited = stationId }
        override fun choose(favorite: Favorite?) { calls += "arrêt ${favorite?.name ?: "auto"}" }
        override fun save(favorite: Favorite, index: Int?) {
            calls += "enregistrer ${favorite.name}"
            val known = state.favorites.indexOfFirst { it.stationId == favorite.stationId }
            state = state.copy(
                favorites = state.favorites.toMutableList().also {
                    if (known >= 0) it[known] = favorite else it.add(index ?: it.size, favorite)
                },
            )
        }
        override fun delete(favorite: Favorite) {
            calls += "supprimer ${favorite.name}"
            state = state.copy(favorites = state.favorites.filter { it.stationId != favorite.stationId })
        }
        override fun setDisplay(display: Display) { state = state.copy(display = display) }
        override fun updateTimetable() { calls += "horaires" }
        override fun setLive(enabled: Boolean) { phone = phone.copy(live = enabled) }
        override fun addWidget(): Boolean { calls += "widget"; return false }
        override fun declineWidget() { phone = phone.copy(suggestWidget = false) }
        override fun lookAround() { calls += "autour" }
        override fun allowLocation() { calls += "position" }
        override fun allowPreciseLocation() { calls += "position exacte" }
        override fun allowBackgroundLocation() { calls += "position permanente" }
        override fun allowNotifications() { calls += "notifications" }
        override fun openLocationSettings() { calls += "réglages" }
        override fun openLockScreenSettings() { calls += "écran de verrouillage" }
        override fun openWeb(address: String) { calls += address }
    }

    protected val granted = Access(location = true, preciseLocation = true, notifications = true)

    /** Un réseau de quatre arrêts : Neufchâtel, Hôpital Debré, Danton-Rauseo et Gare Champagne TGV. */
    protected val network = FakeGtfs.timetable(
        FakeGtfs.north("N1", "14:16"),
        FakeGtfs.south("S1", "14:29"),
        FakeGtfs.debre("D1", "14:29"),
        FakeGtfs.bus("B1", "14:40"),
    )

    /** Danton-Rauseo affiché, ses passages connus et ceux de l'autre favori aussi. */
    protected val everyday = Samples.danton.copy(
        timetable = network,
        timetableCheckedAt = Samples.now,
        others = mapOf(Samples.gareFavorite.stationId to Samples.gareTgv.board!!),
    )

    /** Un retard, une suppression et un passage théorique. */
    protected val incident: TramState
        get() {
            val board = everyday.board!!
            val north: Direction = Samples.neufchatel
            val changed = DirectionPassages(
                north,
                listOf(
                    Samples.passage(north, 4),
                    Samples.passage(north, 9, CANCELLED),
                    Samples.passage(north, 17, delay = -1),
                    Samples.passage(north, 25, SCHEDULED),
                ),
            )
            return everyday.copy(board = board.copy(directions = listOf(changed, board.directions[1])))
        }

    /** Danton-Rauseo réduit à une direction. */
    protected val oneDirection: TramState
        get() {
            val station = network.station(FakeGtfs.DANTON)!!
            val chosen = everyday.board!!.directions[0]
            val favorite = Samples.dantonFavorite.choosing(station, setOf(chosen.direction))
            return everyday.copy(
                favorites = listOf(favorite, Samples.gareFavorite),
                favorite = favorite,
                board = everyday.board.copy(directions = listOf(chosen), restricted = true),
            )
        }

    protected fun show(
        state: TramState,
        phone: PhoneState = PhoneState(granted),
        fontScale: Float = 1f,
    ) {
        this.state = state
        this.phone = phone
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val context = LocalContext.current.createConfigurationContext(configuration)
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalConfiguration provides configuration,
                LocalContext provides context,
                LocalResources provides context.resources,
            ) {
                TramTheme { MainScreen(this.state, this.phone, actions) }
            }
        }
    }

    protected fun tab(name: String) = compose.onNode(hasText(name) and isSelectable()).performClick()
    protected fun field() = compose.onNode(hasSetTextAction())
    protected fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and !isSelectable())
    protected fun press(description: String) = compose.onNodeWithContentDescription(description).performClick()

    /** Case à cocher ou interrupteur portant ce texte. */
    protected fun toggle(text: String) =
        compose.onNode(isToggleable() and (hasText(text) or hasAnyDescendant(hasText(text))))
}
