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
    primary = LeafGreen,
    onPrimary = Color.White,
    primaryContainer = LeafGreenLight,
    onPrimaryContainer = Color(0xFF002111),
    secondary = MangoDark,
    onSecondary = Color.White,
    secondaryContainer = MangoLight,
    onSecondaryContainer = Color(0xFF2A1800),
    tertiary = Color(0xFF00585A),
    tertiaryContainer = Color(0xFFD5F2F0),
    onTertiaryContainer = Color(0xFF002021),
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFDF9),
    surfaceContainer = Color(0xFFF6F2EB),
    surfaceContainerHigh = Sand,
    surfaceContainerHighest = Color(0xFFEAE4DA),
    outline = Color(0xFF8C857B),
    outlineVariant = Outline,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD8AE),
    onPrimary = Color(0xFF003920),
    primaryContainer = LeafGreenDark,
    onPrimaryContainer = LeafGreenLight,
    secondary = Color(0xFFFFC56B),
    onSecondary = Color(0xFF462B00),
    secondaryContainer = Color(0xFF654000),
    onSecondaryContainer = MangoLight,
    background = Color(0xFF151311),
    onBackground = Color(0xFFE9E2D8),
    surface = Color(0xFF151311),
    onSurface = Color(0xFFE9E2D8),
    surfaceVariant = Color(0xFF2B2824),
    onSurfaceVariant = Color(0xFFCFC6BA),
    surfaceContainerLowest = Color(0xFF100E0C),
    surfaceContainerLow = Color(0xFF1D1B18),
    surfaceContainer = Color(0xFF221F1C),
    surfaceContainerHigh = Color(0xFF2C2926),
    surfaceContainerHighest = Color(0xFF373431),
    outlineVariant = Color(0xFF4A453E),
)

val KuhadalaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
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
