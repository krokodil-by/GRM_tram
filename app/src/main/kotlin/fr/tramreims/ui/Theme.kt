package fr.tramreims.ui

import androidx.annotation.DimenRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.tramreims.R
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Couleurs et formes de l'application. Elles sont définies dans res/values/colors.xml et dimens.xml, où le
 * widget et la notification les lisent aussi : une valeur changée là-bas change partout.
 */
object Brand {
    val dark @Composable @ReadOnlyComposable get() = LocalPalette.current.dark
    val page @Composable @ReadOnlyComposable get() = LocalPalette.current.page
    val card @Composable @ReadOnlyComposable get() = LocalPalette.current.card
    val header @Composable @ReadOnlyComposable get() = LocalPalette.current.header
    val onHeader @Composable @ReadOnlyComposable get() = LocalPalette.current.onHeader
    val onHeaderAccent @Composable @ReadOnlyComposable get() = LocalPalette.current.onHeaderAccent
    val headerButton @Composable @ReadOnlyComposable get() = LocalPalette.current.headerButton
    val onHeaderButton @Composable @ReadOnlyComposable get() = LocalPalette.current.onHeaderButton
    val field @Composable @ReadOnlyComposable get() = LocalPalette.current.field
    val live @Composable @ReadOnlyComposable get() = LocalPalette.current.live
    val onLive @Composable @ReadOnlyComposable get() = LocalPalette.current.onLive
    val scheduled @Composable @ReadOnlyComposable get() = LocalPalette.current.scheduled
    val text @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val textSecondary @Composable @ReadOnlyComposable get() = LocalPalette.current.textSecondary
    val soft @Composable @ReadOnlyComposable get() = LocalPalette.current.soft
    val onSoft @Composable @ReadOnlyComposable get() = LocalPalette.current.onSoft
    val accent @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val line @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val error @Composable @ReadOnlyComposable get() = LocalPalette.current.error

    val cardRadius @Composable get() = radius(R.dimen.card_radius)
    val cardShape: Shape @Composable get() = RoundedCornerShape(cardRadius)

    /** Plaques d'attente, boutons et champs. */
    val plateShape: Shape @Composable get() = RoundedCornerShape(radius(R.dimen.plate_radius))

    /** Pastilles de ligne et symboles. */
    val tileShape: Shape @Composable get() = RoundedCornerShape(radius(R.dimen.tile_radius))

    /** Passe d'une couleur à l'autre quand un état change, mais pas quand c'est le thème : il a sa propre transition. */
    @Composable
    fun shade(color: Color): State<Color> = key(LocalPalette.current) { animateColorAsState(color, Motion.value(), label = "couleur") }

    @Composable
    private fun radius(@DimenRes id: Int): Dp = dimensionResource(id)
}

/** Couleurs d'un thème, clair ou sombre, telles que les donnent les ressources. */
@Immutable
data class Palette(
    val dark: Boolean,
    val page: Color,
    val card: Color,
    val header: Color,
    val onHeader: Color,
    val onHeaderAccent: Color,
    val headerButton: Color,
    val onHeaderButton: Color,
    val field: Color,
    val live: Color,
    val onLive: Color,
    val scheduled: Color,
    val text: Color,
    val textSecondary: Color,
    val soft: Color,
    val onSoft: Color,
    val accent: Color,
    val line: Color,
    val error: Color,
)

private val LocalPalette = staticCompositionLocalOf<Palette> { error("TramTheme absent") }

/** Palette demandée par le téléphone ou par le réglage de l'application. */
@Composable
private fun palette() = Palette(
    dark = isSystemInDarkTheme(),
    page = colorResource(R.color.page),
    card = colorResource(R.color.card),
    header = colorResource(R.color.header),
    onHeader = colorResource(R.color.on_header),
    onHeaderAccent = colorResource(R.color.on_header_accent),
    headerButton = colorResource(R.color.header_button),
    onHeaderButton = colorResource(R.color.on_header_button),
    field = colorResource(R.color.field),
    live = colorResource(R.color.live),
    onLive = colorResource(R.color.on_live),
    scheduled = colorResource(R.color.scheduled),
    text = colorResource(R.color.text),
    textSecondary = colorResource(R.color.text_secondary),
    soft = colorResource(R.color.soft),
    onSoft = colorResource(R.color.on_soft),
    accent = colorResource(R.color.accent),
    line = colorResource(R.color.line),
    error = colorResource(R.color.error),
)

/** Identité de l'application, en clair ou en sombre : la même sur tous les téléphones. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TramTheme(content: @Composable () -> Unit) = ThemeReveal(palette()) { palette ->
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialExpressiveTheme(scheme(palette.dark), Motion.scheme, typography = typography, content = content)
    }
}

/**
 * Fait passer d'une palette à l'autre sans que l'écran clignote : une image de l'ancien reste posée dessus, et
 * le nouveau la découvre en cercle depuis le dernier endroit touché. Seule cette image est animée ; l'écran
 * n'est recomposé qu'une fois. Animations réduites, le changement est immédiat.
 */
@Composable
private fun ThemeReveal(wanted: Palette, content: @Composable (Palette) -> Unit) {
    var shown by remember { mutableStateOf(wanted) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val progress = remember { Animatable(1f) }
    val picture = rememberGraphicsLayer()
    var touched by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(wanted) {
        if (wanted == shown) return@LaunchedEffect
        val animated = coroutineContext[MotionDurationScale]?.scaleFactor != 0f && picture.size != IntSize.Zero
        before = if (animated) withTimeoutOrNull(PICTURE_LIMIT) { picture.toImageBitmap() } else null
        progress.snapTo(0f)
        shown = wanted
        try {
            if (before != null) {
                awaitComposition()
                progress.animateTo(1f, tween(Motion.SCREEN + Motion.MICRO, easing = Motion.move))
            }
        } finally {
            before = null
        }
    }
    Box(
        Modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { touched = it.position }
                }
            }
            .drawWithContent {
                picture.record { this@drawWithContent.drawContent() }
                drawLayer(picture)
                before?.let { image ->
                    val center = if (touched.isSpecified) touched else Offset(size.width / 2, 0f)
                    val reach = hypot(maxOf(center.x, size.width - center.x), maxOf(center.y, size.height - center.y))
                    val hole = Path().apply { addOval(Rect(center, reach * progress.value)) }
                    clipPath(hole, ClipOp.Difference) { drawImage(image) }
                }
            },
    ) { content(shown) }
}

/** Délai au-delà duquel on renonce à l'image de l'ancien thème plutôt que de faire attendre le nouveau. */
private const val PICTURE_LIMIT = 250L

/** Les composants de Compose reçoivent les mêmes couleurs que les nôtres. */
@Composable
private fun scheme(dark: Boolean): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Brand.live,
    onPrimary = Brand.onLive,
    primaryContainer = Brand.soft,
    onPrimaryContainer = Brand.onSoft,
    inversePrimary = Brand.onHeaderAccent,
    secondary = Brand.live,
    onSecondary = Brand.onLive,
    secondaryContainer = Brand.soft,
    onSecondaryContainer = Brand.onSoft,
    tertiary = Brand.live,
    onTertiary = Brand.onLive,
    tertiaryContainer = Brand.soft,
    onTertiaryContainer = Brand.onSoft,
    background = Brand.page,
    onBackground = Brand.text,
    surface = Brand.page,
    onSurface = Brand.text,
    surfaceVariant = Brand.soft,
    onSurfaceVariant = Brand.textSecondary,
    surfaceTint = Color.Transparent,
    inverseSurface = Brand.header,
    inverseOnSurface = Brand.onHeader,
    error = Brand.error,
    onError = Brand.card,
    outline = Brand.textSecondary,
    outlineVariant = Brand.line,
    surfaceBright = Brand.card,
    surfaceDim = Brand.page,
    surfaceContainerLowest = Brand.card,
    surfaceContainerLow = Brand.card,
    surfaceContainer = Brand.card,
    surfaceContainerHigh = Brand.card,
    surfaceContainerHighest = Brand.page,
)

/** Style d'une attente : de grands chiffres, gras en temps réel et plus légers pour un horaire théorique. */
fun waitStyle(size: TextUnit, live: Boolean) = TextStyle(
    fontFamily = Sans,
    fontWeight = if (live) FontWeight.Bold else FontWeight.Medium,
    fontSize = size,
    lineHeight = 1.05.em,
    letterSpacing = (-0.03).em,
)

/** Google Sans Flex, police du système sur les Pixel : c'est donc aussi celle du widget. */
@OptIn(ExperimentalTextApi::class)
private val Sans = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(
            resId = R.font.google_sans_flex,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private val typography = Typography().run {
    // Un nom composé trop long pour sa ligne se coupe au trait d'union, et non n'importe où.
    fun TextStyle.sans(weight: Int, size: Int = 0, line: Int = 0, spacing: TextUnit = 0.sp) = copy(
        fontFamily = Sans,
        fontWeight = FontWeight(weight),
        fontSize = if (size > 0) size.sp else fontSize,
        lineHeight = if (line > 0) line.sp else lineHeight,
        letterSpacing = spacing,
        lineBreak = LineBreak.Simple,
        hyphens = Hyphens.Auto,
    )
    fun TextStyle.heading(size: Int, line: Int) = sans(700, size, line, (-0.02).em)
    Typography(
        displayLarge = displayLarge.sans(700, spacing = (-0.02).em),
        displayMedium = displayMedium.sans(700, spacing = (-0.02).em),
        displaySmall = displaySmall.heading(38, 42),
        headlineLarge = headlineLarge.heading(34, 38),
        headlineMedium = headlineMedium.heading(28, 33),
        headlineSmall = headlineSmall.heading(25, 30),
        titleLarge = titleLarge.heading(21, 26),
        titleMedium = titleMedium.sans(600, 17, 22, (-0.01).em),
        titleSmall = titleSmall.sans(600),
        bodyLarge = bodyLarge.sans(400, 16, 23),
        bodyMedium = bodyMedium.sans(400, 14, 19),
        bodySmall = bodySmall.sans(400),
        labelLarge = labelLarge.sans(600, 15, 20),
        labelMedium = labelMedium.sans(600),
        labelSmall = labelSmall.sans(600),
    )
}
