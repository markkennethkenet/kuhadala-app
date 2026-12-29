package ph.kuhadala.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Dahon,
    onPrimary = Color.White,
    primaryContainer = DahonTint,
    onPrimaryContainer = DahonOnTint,
    inversePrimary = Color(0xFFFFB59B),
    secondary = ManggaDeep,
    onSecondary = Color.White,
    secondaryContainer = ManggaTint,
    onSecondaryContainer = Color(0xFF2B1B00),
    tertiary = Mangga,
    onTertiary = Ink,
    tertiaryContainer = ManggaTint,
    onTertiaryContainer = Color(0xFF2B1B00),
    background = Canvas,
    onBackground = Ink,
    surface = Canvas,
    onSurface = Ink,
    surfaceVariant = SurfaceSunk,
    onSurfaceVariant = InkMuted,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Paper,
    surfaceContainer = Paper,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = SurfaceSunk,
    inverseSurface = Ink,
    inverseOnSurface = Color.White,
    outline = Color(0xFF8C96A6),
    outlineVariant = Line,
    error = Sili,
    onError = Color.White,
    errorContainer = Color(0xFFFFE0DD),
    onErrorContainer = Color(0xFF5C0A06),
    scrim = Color.Black,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7A4D),
    onPrimary = Color(0xFF3E1000),
    primaryContainer = DahonDeep,
    onPrimaryContainer = DahonTint,
    secondary = Color(0xFFFFC85C),
    onSecondary = Color(0xFF452B00),
    secondaryContainer = Color(0xFF5E3E00),
    onSecondaryContainer = ManggaTint,
    tertiary = Mangga,
    onTertiary = Ink,
    background = Color(0xFF0E131B),
    onBackground = Color(0xFFE5EAF2),
    surface = Color(0xFF0E131B),
    onSurface = Color(0xFFE5EAF2),
    surfaceVariant = Color(0xFF222B38),
    onSurfaceVariant = Color(0xFFB8C2D1),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF141B25),
    surfaceContainerLow = Color(0xFF141B25),
    surfaceContainer = Color(0xFF18212D),
    surfaceContainerHigh = Color(0xFF1D2735),
    surfaceContainerHighest = Color(0xFF253142),
    outlineVariant = Color(0xFF2E3B4E),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF7A1A14),
    onErrorContainer = Color(0xFFFFDAD6),
)

/**
 * Radius follows hierarchy: chips and thumbnails are tight, cards are
 * rounder, sheets are roundest; buttons and search fields are full pills.
 */
val KuhadalaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Spacing scale used across all screens. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

@Composable
fun KuhadalaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = KuhadalaTypography,
        shapes = KuhadalaShapes,
        content = content,
    )
}
