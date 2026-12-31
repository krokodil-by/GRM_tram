package fr.tramreims.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Mouvements de l'application : durées, courbes et ressorts, puis les quelques gestes d'animation que les
 * écrans réutilisent. Rien n'est animé ailleurs avec d'autres valeurs.
 *
 * Règles communes :
 * - ce qui bouge répond à un geste ou à un changement de ce qui est affiché, jamais à une simple actualisation ;
 * - ce qui entre ralentit, ce qui sort accélère et s'efface plus vite : l'information nouvelle est lisible aussitôt ;
 * - Compose applique le réglage d'Android qui réduit les animations : à zéro, tout passe directement à l'état final.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object Motion {
    /** Réponse à un appui, disparition d'un texte remplacé. */
    const val MICRO = 120

    /** Changement d'une valeur : chiffre, texte, couleur. */
    const val VALUE = 220

    /** Carte qui se déplie, plaque qui se remplit, élément qui arrive ou s'en va. */
    const val COMPONENT = 300

    /** Passage d'un écran à l'autre, changement de thème. */
    const val SCREEN = 380

    /** Décalage entre deux cartes qui arrivent ensemble, et nombre de cartes décalées. */
    const val STEP = 55
    const val STEPS = 5

    /** Arrivée : vive puis longuement ralentie. */
    val enter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Même arrivée, moins pressée : pour une carte qui monte de quelques millimètres. */
    val arrive: Easing = CubicBezierEasing(0.15f, 0.45f, 0.2f, 1f)

    /** Déplacement ou transformation d'un élément qui reste à l'écran. */
    val move: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> micro(): FiniteAnimationSpec<T> = tween(MICRO, easing = move)
    fun <T> value(): FiniteAnimationSpec<T> = tween(VALUE, easing = move)
    fun <T> component(): FiniteAnimationSpec<T> = tween(COMPONENT, easing = move)
    fun <T> screen(): FiniteAnimationSpec<T> = tween(SCREEN, easing = enter)

    /** Ressort léger d'un élément qui change de place : il se pose sans rebondir vraiment. */
    fun <T> glide(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = 520f, visibilityThreshold = visibilityThreshold)

    /** Ressort plus vif : l'étoile d'un favori et le relâchement d'un appui. */
    fun <T> pop(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.55f, stiffness = 700f)

    /** Les mêmes mouvements pour les panneaux, menus, interrupteurs et cases de Material. */
    val scheme = object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.88f, stiffness = 480f)
        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.75f, stiffness = 900f)
        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.9f, stiffness = 300f)
        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = tween(VALUE, easing = move)
        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(MICRO, easing = move)
        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = tween(COMPONENT, easing = move)
    }

    /** Un contenu en remplace un autre à la même place, et la place s'ajuste sans à-coup. */
    fun swap() = ContentTransform(
        targetContentEnter = fadeIn(tween(VALUE, delayMillis = MICRO / 3, easing = move)),
        initialContentExit = fadeOut(micro()),
        sizeTransform = SizeTransform(clip = false) { _, _ -> component() },
    )

    /** Un élément d'une colonne s'ouvre à sa place, ou s'y referme. */
    val open: EnterTransition =
        expandVertically(component(), Alignment.Top) + fadeIn(tween(VALUE, delayMillis = MICRO / 2, easing = move))
    val close: ExitTransition = shrinkVertically(component(), Alignment.Top) + fadeOut(micro())
}

/** Réponse haptique, toujours légère. Android ne la joue pas si l'utilisateur a coupé le retour tactile. */
fun HapticFeedback.toggled(on: Boolean) =
    performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

fun HapticFeedback.picked() = performHapticFeedback(HapticFeedbackType.SegmentTick)

fun HapticFeedback.tapped() = performHapticFeedback(HapticFeedbackType.ContextClick)

/** Enfoncement d'un élément sous le doigt : discret pour une carte, plus net pour un petit bouton. */
enum class Press(val scale: Float) { CARD(0.98f), BUTTON(0.96f), ICON(0.88f) }

/**
 * Fait céder l'élément sous le doigt puis revenir sur un ressort. Un appui bref va jusqu'au bout de son
 * enfoncement : il se voit toujours. Seul le dessin change, rien n'est recomposé ni remesuré.
 */
@Composable
fun Modifier.pressed(source: InteractionSource, press: Press): Modifier {
    val depth = remember { Animatable(0f) }
    LaunchedEffect(source) {
        coroutineScope {
            var sinking: Job? = null
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> sinking = launch { depth.animateTo(1f, Motion.micro()) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val before = sinking
                        launch {
                            before?.join()
                            if (sinking === before) depth.animateTo(0f, Motion.pop())
                        }
                    }
                }
            }
        }
    }
    return graphicsLayer {
        val scale = 1f - (1f - press.scale) * depth.value
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun rememberInteractions(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * Vrai une seule fois : à la première apparition d'un contenu, mais ni à son retour ni à ses actualisations.
 * Jamais quand le téléphone supprime les animations : le contenu est alors là dès la première image.
 */
@Composable
fun rememberFirstAppearance(): Boolean {
    var appeared by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { !appeared && scope.coroutineContext[MotionDurationScale]?.scaleFactor != 0f }
    LaunchedEffect(Unit) { appeared = true }
    return first
}

/**
 * Laisse passer l'image où l'écran se recompose. C'est la plus longue à calculer : une animation qui partirait
 * avec elle perdrait son début, et la perdrait en entier sur un téléphone lent.
 */
suspend fun awaitComposition() = withFrameNanos {}

/** Élément de rang [index] d'un contenu qui apparaît : il monte à sa place, un peu après le précédent. */
@Composable
fun Modifier.arriving(index: Int, play: Boolean): Modifier {
    val progress = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(Motion.COMPONENT, index.coerceAtMost(Motion.STEPS) * Motion.STEP, Motion.arrive))
    }
    return graphicsLayer {
        // Lisible dès le début de sa course.
        alpha = (progress.value * 2f).coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 28.dp.toPx()
    }
}

/** Texte dont une nouvelle version remplace l'ancienne en fondu. */
@Composable
fun FadingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = AnimatedContent(text, modifier, transitionSpec = { Motion.swap() }, label = "texte") { Text(it, style = style, color = color) }

/**
 * Colonne dont les éléments s'ouvrent et se referment à leur place quand la liste change. Ceux qui y sont
 * dès le départ, ou qui y restent, ne bougent que pour suivre les autres. Un élément est identifié par sa [key].
 */
@Composable
fun <T> LivingColumn(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    item: @Composable (item: T, index: Int, count: Int) -> Unit,
) {
    val living = remember { Living<T>() }
    Column(modifier) {
        living.update(items, key).forEach { entry ->
            key(entry.key) {
                AnimatedVisibility(entry.visible, enter = Motion.open, exit = Motion.close, label = "élément") {
                    item(entry.value, entry.index, items.size)
                }
            }
        }
    }
}

private class Living<T> {
    class Entry<T>(val key: Any, var value: T, var index: Int, val visible: MutableTransitionState<Boolean>)

    private var entries: List<Entry<T>>? = null

    /** Éléments à montrer : les nouveaux, les présents, et ceux qui finissent de sortir, encore à leur place. */
    fun update(items: List<T>, key: (T) -> Any): List<Entry<T>> {
        val before = entries
        val known = before.orEmpty().associateBy { it.key }
        val next = items.mapIndexedTo(ArrayList()) { index, value ->
            val id = key(value)
            val entry = known[id] ?: Entry(id, value, index, MutableTransitionState(before == null))
            entry.value = value
            entry.index = index
            entry.visible.targetState = true
            entry
        }
        val kept = next.mapTo(HashSet()) { it.key }
        before.orEmpty().forEachIndexed { index, entry ->
            if (entry.key in kept) return@forEachIndexed
            entry.visible.targetState = false
            val gone = entry.visible.isIdle && !entry.visible.currentState
            if (!gone) next.add(next.indexOf(before!!.getOrNull(index - 1)) + 1, entry)
        }
        entries = next
        return next
    }
}

/**
 * Repère de sélection partagé par plusieurs choix : au lieu de s'éteindre sous l'un et de s'allumer sous
 * l'autre, il glisse du premier au second. Voir [slidingMark] et [markTarget].
 */
@Stable
class SlidingMark {
    private val bounds = mutableStateMapOf<Any, Rect>()
    private val place = Animatable(Rect.Zero, Rect.VectorConverter)
    private var shown: Any? = null

    fun place(key: Any, at: Rect) {
        bounds[key] = at
    }

    /** Suit le choix [selected] ; un simple changement de taille de l'écran ne l'anime pas. */
    suspend fun follow(selected: Any?) {
        val target = bounds[selected] ?: return
        val moved = shown != null && shown != selected
        if (moved) awaitComposition()
        shown = selected
        if (moved || place.isRunning) place.animateTo(target, Motion.glide()) else place.snapTo(target)
    }

    fun target(selected: Any?): Rect? = bounds[selected]

    /** Emplacement actuel, ou celui du choix lui-même tant que le repère ne l'a pas encore rejoint. */
    fun current(selected: Any?): Rect? = if (place.value == Rect.Zero) bounds[selected] else place.value
}

/** Dessine sous le contenu un repère de [color] et de forme [shape], posé sur le choix [selected]. */
@Composable
fun Modifier.slidingMark(mark: SlidingMark, selected: Any?, color: Color, shape: Shape): Modifier {
    LaunchedEffect(selected, mark.target(selected)) { mark.follow(selected) }
    return drawBehind {
        val at = mark.current(selected) ?: return@drawBehind
        translate(at.left, at.top) { drawOutline(shape.createOutline(at.size, layoutDirection, this), color) }
    }
}

/**
 * Texte du choix [key], qui passe à [color] exactement là où le repère le recouvre : il reste lisible pendant
 * que le repère glisse dessous.
 */
fun Modifier.markInk(mark: SlidingMark, selected: Any?, key: Any, color: Color): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val at = mark.current(selected) ?: return@drawWithContent
        val own = mark.target(key) ?: return@drawWithContent
        // Le texte est centré dans son choix.
        val left = own.center.x - size.width / 2
        clipRect { drawRect(color, Offset(at.left - left, 0f), Size(at.width, size.height), blendMode = BlendMode.SrcAtop) }
    }

/** Place que prend le repère quand [key] est choisi. Le repère est dessiné par le parent direct. */
fun Modifier.markTarget(mark: SlidingMark, key: Any): Modifier = onPlaced { mark.place(key, it.boundsInParent()) }
