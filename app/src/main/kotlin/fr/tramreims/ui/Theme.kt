package fr.tramreims.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.tramreims.R

/** Couleurs Material You du téléphone, en clair ou en sombre, et police Google Sans Flex. */
@Composable
fun TramTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialExpressiveTheme(colorScheme = colors, typography = typography, content = content)
}

/** Fond des écrans et, posés dessus, fond des cartes : les mêmes que dans le widget. */
val ColorScheme.page: Color get() = surfaceContainer
val ColorScheme.card: Color get() = surfaceBright

/** Style d'une attente : grands chiffres arrondis. */
fun waitStyle(size: TextUnit) = TextStyle(
    fontFamily = Rounded,
    fontWeight = FontWeight.Bold,
    fontSize = size,
    lineHeight = 1.1.em,
)

private val Sans = family(roundness = 0f)

/** Titres et attentes : mêmes lettres, aux extrémités arrondies. */
private val Rounded = family(roundness = 100f)

@OptIn(ExperimentalTextApi::class)
private fun family(roundness: Float) = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(
            resId = R.font.google_sans_flex,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("ROND", roundness),
            ),
        )
    },
)

private val typography = Typography().run {
    // Un nom composé trop long pour sa ligne se coupe au trait d'union, et non n'importe où.
    fun TextStyle.family(family: FontFamily, weight: Int) = copy(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        letterSpacing = 0.sp,
        lineBreak = LineBreak.Simple,
        hyphens = Hyphens.Auto,
    )
    fun TextStyle.sans(weight: Int) = family(Sans, weight)
    fun TextStyle.rounded() = family(Rounded, 600)
    Typography(
        displayLarge = displayLarge.rounded(),
        displayMedium = displayMedium.rounded(),
        displaySmall = displaySmall.rounded(),
        headlineLarge = headlineLarge.rounded(),
        headlineMedium = headlineMedium.rounded(),
        headlineSmall = headlineSmall.rounded(),
        titleLarge = titleLarge.rounded(),
        titleMedium = titleMedium.sans(600),
        titleSmall = titleSmall.sans(600),
        bodyLarge = bodyLarge.sans(400),
        bodyMedium = bodyMedium.sans(400),
        bodySmall = bodySmall.sans(400),
        labelLarge = labelLarge.sans(600),
        labelMedium = labelMedium.sans(600),
        labelSmall = labelSmall.sans(600),
    )
}
