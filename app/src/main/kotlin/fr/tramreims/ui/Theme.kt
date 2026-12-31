package fr.tramreims.ui

import androidx.annotation.ColorRes
import androidx.annotation.DimenRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.tramreims.R

/**
 * Couleurs et formes de l'application. Elles sont définies dans res/values/colors.xml et dimens.xml, où le
 * widget et la notification les lisent aussi : une valeur changée là-bas change partout.
 */
object Brand {
    val page @Composable get() = color(R.color.page)
    val card @Composable get() = color(R.color.card)
    val header @Composable get() = color(R.color.header)
    val onHeader @Composable get() = color(R.color.on_header)
    val onHeaderAccent @Composable get() = color(R.color.on_header_accent)
    val headerButton @Composable get() = color(R.color.header_button)
    val onHeaderButton @Composable get() = color(R.color.on_header_button)
    val field @Composable get() = color(R.color.field)
    val live @Composable get() = color(R.color.live)
    val onLive @Composable get() = color(R.color.on_live)
    val scheduled @Composable get() = color(R.color.scheduled)
    val text @Composable get() = color(R.color.text)
    val textSecondary @Composable get() = color(R.color.text_secondary)
    val soft @Composable get() = color(R.color.soft)
    val onSoft @Composable get() = color(R.color.on_soft)
    val accent @Composable get() = color(R.color.accent)
    val line @Composable get() = color(R.color.line)
    val error @Composable get() = color(R.color.error)

    val cardRadius @Composable get() = radius(R.dimen.card_radius)
    val cardShape: Shape @Composable get() = RoundedCornerShape(cardRadius)

    /** Plaques d'attente, boutons et champs. */
    val plateShape: Shape @Composable get() = RoundedCornerShape(radius(R.dimen.plate_radius))

    /** Pastilles de ligne et symboles. */
    val tileShape: Shape @Composable get() = RoundedCornerShape(radius(R.dimen.tile_radius))

    @Composable
    private fun color(@ColorRes id: Int): Color = colorResource(id)

    @Composable
    private fun radius(@DimenRes id: Int): Dp = dimensionResource(id)
}

/** Identité de l'application, en clair ou en sombre : la même sur tous les téléphones. */
@Composable
fun TramTheme(content: @Composable () -> Unit) =
    MaterialExpressiveTheme(colorScheme = scheme(), typography = typography, content = content)

/** Les composants de Compose reçoivent les mêmes couleurs que les nôtres. */
@Composable
private fun scheme(): ColorScheme = (if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()).copy(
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
