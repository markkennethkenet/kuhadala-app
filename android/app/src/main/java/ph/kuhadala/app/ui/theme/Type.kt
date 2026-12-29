package ph.kuhadala.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ph.kuhadala.app.R

// One variable family, Roboto Flex (SIL OFL 1.1, bundled in res/font).
// Modern, calm hierarchy: SemiBold for headings and titles, Medium for labels
// and buttons, Normal for body copy — avoiding heavy ultra-bold text everywhere.

@OptIn(ExperimentalTextApi::class)
private fun flex(weight: Int, opticalSize: Float) = Font(
    R.font.roboto_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("opsz", opticalSize),
    ),
)

/** Clean display cut: screen titles, totals. */
val DisplayFamily = FontFamily(flex(600, 32f), flex(700, 48f))

/** Text cut: everything else. */
val TextFamily = FontFamily(flex(400, 14f), flex(500, 14f), flex(600, 16f), flex(700, 18f))

private fun display(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold, tracking: Double = -0.015) = TextStyle(
    fontFamily = DisplayFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

private fun text(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = TextFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val KuhadalaTypography = Typography(
    displayLarge = display(36, 42, FontWeight.Bold),
    displayMedium = display(30, 36, FontWeight.Bold),
    displaySmall = display(26, 32, FontWeight.SemiBold),
    headlineLarge = display(24, 30, FontWeight.SemiBold),
    headlineMedium = display(21, 27, FontWeight.SemiBold),
    headlineSmall = display(18, 24, FontWeight.SemiBold, -0.01),
    titleLarge = text(17, 23, FontWeight.SemiBold, -0.005),
    titleMedium = text(15, 21, FontWeight.SemiBold),
    titleSmall = text(14, 19, FontWeight.Medium),
    bodyLarge = text(15, 22, FontWeight.Normal),
    bodyMedium = text(14, 20, FontWeight.Normal),
    bodySmall = text(12, 17, FontWeight.Normal, 0.005),
    labelLarge = text(14, 19, FontWeight.Medium, 0.005),
    labelMedium = text(12, 16, FontWeight.Medium, 0.01),
    labelSmall = text(11, 14, FontWeight.Medium, 0.015),
)

/** Tabular figures keep money columns aligned. */
val MoneyStyle = TextStyle(fontFeatureSettings = "tnum")
