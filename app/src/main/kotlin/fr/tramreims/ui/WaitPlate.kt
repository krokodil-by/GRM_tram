package fr.tramreims.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import fr.tramreims.R
import fr.tramreims.engine.WaitTime
import kotlin.math.roundToInt

/** Tailles d'une plaque : arrêt courant, pôle d'échanges aux nombreuses lignes, et résumé d'un autre favori. */
enum class PlateSize(val wait: TextUnit, val clock: TextUnit, val unit: TextUnit, val mark: Dp, val width: Dp, val height: Dp) {
    LARGE(wait = 50.sp, clock = 30.sp, unit = 17.sp, mark = 14.dp, width = 118.dp, height = 80.dp),
    MEDIUM(wait = 38.sp, clock = 25.sp, unit = 15.sp, mark = 13.dp, width = 102.dp, height = 60.dp),
    SMALL(wait = 20.sp, clock = 17.sp, unit = 13.sp, mark = 10.dp, width = 78.dp, height = 34.dp),
    ;

    /** Largeur commune des plaques, pour deux chiffres ou une heure, selon la taille des caractères du téléphone. */
    fun textWidth(density: Density): Dp = with(density) { maxOf(width, wait.toDp() * 1.2f + unit.toDp() * 1.9f + 23.dp) }
}

/**
 * Attente avant un passage, l'information principale de l'application. Pleine et marquée d'ondes, la plaque
 * annonce un temps réel ; réduite à son contour et marquée d'une horloge, un horaire théorique. La forme, le
 * symbole et la graisse suffisent à les distinguer, sans les couleurs.
 *
 * Elle s'anime seulement quand ce qu'elle montre change : les chiffres défilent, et le contour s'épaissit
 * jusqu'à remplir la plaque quand un temps réel remplace un horaire théorique. [trip] identifie le passage :
 * quand il change, l'attente entière laisse la place à la suivante.
 */
@Composable
fun WaitPlate(wait: WaitTime, live: Boolean, trip: String, size: PlateSize, modifier: Modifier = Modifier) {
    val spoken = "$wait, ${stringResource(if (live) R.string.realtime else R.string.theoretical_long)}"
    val small = size == PlateSize.SMALL
    val outline = dimensionResource(R.dimen.plate_outline)
    val radius = if (small) 10.dp else dimensionResource(R.dimen.plate_radius)
    val filled = animateFloatAsState(if (live) 1f else 0f, Motion.component(), label = "plaque")
    val (contour, full) = Brand.scheduled to Brand.live
    val (onCard, onPlate) = Brand.text to Brand.onLive
    // Le texte change de couleur au moment où le remplissage l'atteint.
    val ink = { lerp(onCard, onPlate, ((filled.value - 0.25f) / 0.3f).coerceIn(0f, 1f)) }
    val path = remember { Path() }
    Row(
        modifier = modifier
            .defaultMinSize(size.textWidth(LocalDensity.current), size.height)
            .drawBehind { drawPlate(path, filled.value, outline.toPx(), radius.toPx(), contour, full) }
            .padding(horizontal = 9.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (small) PlateMark(filled::value, size.mark, ink)
        AnimatedContent(wait, transitionSpec = { Motion.swap() }, contentKey = { it.unit == null }, label = "attente") { shown ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                // Les chiffres et leur unité partagent la même ligne, au milieu de la plaque.
                Row(horizontalArrangement = Arrangement.spacedBy(if (small) 3.dp else 5.dp)) {
                    RollingText(
                        text = shown.value,
                        style = waitStyle(if (shown.unit == null) size.clock else size.wait, live),
                        color = ink,
                        trip = trip,
                        modifier = Modifier.alignBy(LastBaseline),
                    )
                    if (shown.unit != null) {
                        Column(Modifier.alignBy(LastBaseline), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (!small) PlateMark(filled::value, size.mark, ink)
                            BasicText(shown.unit, style = waitStyle(size.unit, live = true), color = ink, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (!small && shown.unit == null) PlateMark(filled::value, size.mark, ink)
            }
        }
    }
}

/** Le contour s'épaissit et sa couleur gagne l'intérieur à mesure que [filled] approche de 1, où la plaque est pleine. */
private fun DrawScope.drawPlate(path: Path, filled: Float, outline: Float, radius: Float, contour: Color, full: Color) {
    if (filled >= 1f) return drawRoundRect(full, cornerRadius = CornerRadius(radius))
    val inside = ((filled - 0.1f) / 0.6f).coerceIn(0f, 1f)
    if (inside > 0f) drawRoundRect(full, cornerRadius = CornerRadius(radius), alpha = inside)
    val thickness = outline * lerp(1f, 4f, filled)
    path.reset()
    path.fillType = PathFillType.EvenOdd
    path.addRoundRect(RoundRect(size.toRect(), CornerRadius(radius)))
    path.addRoundRect(RoundRect(size.toRect().deflate(thickness), CornerRadius((radius - thickness).coerceAtLeast(0f))))
    drawPath(path, lerp(contour, full, filled))
}

/** L'horloge s'efface pendant que les ondes grandissent à sa place, ou l'inverse. */
@Composable
private fun PlateMark(filled: () -> Float, size: Dp, color: () -> Color) {
    val waves = painterResource(R.drawable.ic_realtime)
    val clock = painterResource(R.drawable.ic_schedule)
    Spacer(
        Modifier
            .layout { measurable, _ ->
                val side = (size * lerp(CLOCK_MARGIN, 1f, filled())).roundToPx()
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(side, side) { placeable.place(0, 0) }
            }
            .drawBehind {
                drawMark(clock, 1f - filled(), color())
                drawMark(waves, filled(), color())
            },
    )
}

private fun DrawScope.drawMark(painter: Painter, presence: Float, color: Color) {
    if (presence <= 0f) return
    scale(lerp(0.6f, 1f, presence)) { with(painter) { draw(size, alpha = presence, colorFilter = ColorFilter.tint(color)) } }
}

/** Ondes d'un temps réel ou horloge d'un horaire théorique. */
@Composable
fun PassageMark(live: Boolean, size: Dp, color: Color, modifier: Modifier = Modifier) = Icon(
    painter = painterResource(if (live) R.drawable.ic_realtime else R.drawable.ic_schedule),
    contentDescription = null,
    modifier = modifier.size(if (live) size else size * CLOCK_MARGIN),
    tint = color,
)

/** L'horloge a une marge que les ondes n'ont pas. */
private const val CLOCK_MARGIN = 1.2f

/**
 * Attente dont seuls les chiffres qui changent défilent : vers le bas quand elle diminue, vers le haut quand
 * elle augmente. Le reste de la ligne ne bouge pas. Un nouveau passage ([trip]) renouvelle tous les chiffres,
 * et un simple changement de graisse se fait en fondu, sur place.
 *
 * Tout se passe au moment du dessin : pendant l'animation, rien n'est recomposé, et rien n'est remesuré sauf
 * si le nombre de chiffres change.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: () -> Color, modifier: Modifier = Modifier, trip: String = "") {
    val measurer = rememberTextMeasurer()
    val figures = style.steady(text)
    val last = remember { arrayOfNulls<Figures>(1) }
    val roll = remember(measurer, text, figures, trip) {
        val before = last[0]?.takeIf { (it.text != text || it.style.fontWeight != style.fontWeight) && it.style.fontSize == style.fontSize }
        Roll(before, Figures(text, figures, trip, measurer)).also { last[0] = it.to }
    }
    LaunchedEffect(roll) { roll.progress.animateTo(1f, if (roll.renewed) Motion.component() else Motion.value()) }
    Layout(
        modifier = modifier
            .semantics {
                this.text = AnnotatedString(text)
                getTextLayoutResult { it.add(roll.to.layout) }
            }
            .drawBehind { drawRoll(roll, color()) },
    ) { _, _ ->
        val to = roll.to
        val width = if (roll.from == null || roll.from.width == to.width) to.width else lerp(roll.from.width, to.width, roll.progress.value)
        val baselines = mapOf<AlignmentLine, Int>(
            FirstBaseline to to.layout.firstBaseline.roundToInt(),
            LastBaseline to to.layout.lastBaseline.roundToInt(),
        )
        layout(width, to.layout.size.height, baselines) {}
    }
}

/**
 * Des chiffres tous de la même largeur : en défilant, ils ne déplacent pas l'unité qui les suit. « <1 », plus
 * large, garde les siens.
 */
private fun TextStyle.steady(text: String): TextStyle =
    if ('<' in text) this else copy(fontFeatureSettings = "tnum", letterSpacing = (-0.06).em)

/** Une attente mise en forme, en entier et, si elle doit défiler, chiffre par chiffre. */
private class Figures(val text: String, val style: TextStyle, val trip: String, private val measurer: TextMeasurer) {
    val layout: TextLayoutResult = measurer.measure(text, style, softWrap = false, maxLines = 1)
    val width: Int get() = layout.size.width
    private val glyphs = arrayOfNulls<TextLayoutResult>(text.length)

    fun glyph(index: Int): TextLayoutResult =
        glyphs[index] ?: measurer.measure(text[index].toString(), style, softWrap = false, maxLines = 1).also { glyphs[index] = it }

    /** Position d'un chiffre depuis le bord droit, contre lequel l'attente reste calée. */
    fun position(index: Int): Float = layout.getHorizontalPosition(index, usePrimaryDirection = true) - width

    /** De quoi comparer deux attentes : « <1 » précède « 1 », et une heure suit toutes les minutes. */
    val rank: Int = text.filter(Char::isDigit).toIntOrNull().let { if (':' in text) (it ?: 0) + 1000 else if ('<' in text) 0 else it ?: 0 }
}

private class Roll(val from: Figures?, val to: Figures) {
    val progress = Animatable(if (from == null) 1f else 0f)

    /** Vrai si un autre passage est maintenant attendu. */
    val renewed = from != null && from.trip != to.trip

    /** Sens du défilement : 1 vers le bas, -1 vers le haut, 0 si le texte est le même. */
    val direction = when {
        from == null || from.text == to.text -> 0
        renewed || to.rank > from.rank -> -1
        else -> 1
    }
}

private fun DrawScope.drawRoll(roll: Roll, color: Color) {
    val to = roll.to
    val progress = roll.progress.value
    if (roll.from == null || progress >= 1f) return drawText(to.layout, color)
    val from = roll.from
    val travel = roll.direction * to.layout.size.height * if (roll.renewed) 0.62f else 0.5f
    val leaving = (1f - progress / 0.55f).coerceIn(0f, 1f)
    val entering = ((progress - 0.2f) / 0.6f).coerceIn(0f, 1f)
    for (rank in 0 until maxOf(from.text.length, to.text.length)) {
        val old = from.text.length - 1 - rank
        val new = to.text.length - 1 - rank
        val same = old >= 0 && new >= 0 && from.text[old] == to.text[new] && from.style.fontWeight == to.style.fontWeight && !roll.renewed
        if (same) {
            drawGlyph(to, new, lerp(from.position(old), to.position(new), progress), 0f, 1f, color)
            continue
        }
        if (old >= 0) drawGlyph(from, old, from.position(old), travel * progress, leaving, color)
        if (new >= 0) drawGlyph(to, new, to.position(new), travel * (progress - 1f), entering, color)
    }
}

private fun DrawScope.drawGlyph(figures: Figures, index: Int, x: Float, y: Float, alpha: Float, color: Color) {
    if (alpha > 0f) drawText(figures.glyph(index), color, Offset(size.width + x, y), alpha)
}
