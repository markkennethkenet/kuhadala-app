package ph.kuhadala.app.ui.theme

import androidx.compose.ui.graphics.Color

// Brand: banana-leaf green (fresh, local food) with a mango accent, on warm cream.
val LeafGreen = Color(0xFF146C43)
val LeafGreenDark = Color(0xFF0D4F30)
val LeafGreenLight = Color(0xFFC9EFD8)
val Mango = Color(0xFFF5A623)
val MangoLight = Color(0xFFFFE8BF)
val MangoDark = Color(0xFF6B4300)
val Cream = Color(0xFFFBF8F3)
val Sand = Color(0xFFF1ECE4)
val Ink = Color(0xFF1D1B18)
val InkMuted = Color(0xFF5F5A52)
val Outline = Color(0xFFD9D2C7)
val ErrorRed = Color(0xFFBA1A1A)

/** Container/content color pairs for order and payment states. */
data class StatusColors(val container: Color, val content: Color)

object StatusPalette {
    val pending = StatusColors(Color(0xFFFFF1CC), Color(0xFF7A4F00))
    val preparing = StatusColors(Color(0xFFDCEBFF), Color(0xFF0B4A8F))
    val ready = StatusColors(Color(0xFFEDE4FF), Color(0xFF4B2B99))
    val assigned = StatusColors(Color(0xFFD5F2F0), Color(0xFF00585A))
    val onTheWay = StatusColors(Color(0xFFFFE3D3), Color(0xFF8A3A00))
    val delivered = StatusColors(Color(0xFFD7F3E1), Color(0xFF0F5A30))
    val declined = StatusColors(Color(0xFFFFDAD6), Color(0xFF93000A))
    val neutral = StatusColors(Color(0xFFECE7DF), Color(0xFF4A453E))
}
