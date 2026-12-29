package ph.kuhadala.app.ui.theme

import androidx.compose.ui.graphics.Color

// Kuhadala brand palette — Flame Orange (#F24D16 / #FD5117), Deep Navy ink (#141D2B),
// and Warm Gold (#FFAA00) inspired by the Kuhadala "Pick up & bring along" identity.
// Clean white cards on a soft neutral canvas keep food photos and prices in focus.

/** Primary brand orange: headers, main buttons, selected states. */
val Dahon = Color(0xFFF2651A)
val DahonDeep = Color(0xFFD44E0A)
val DahonTint = Color(0xFFFFF1E6)
val DahonOnTint = Color(0xFF8C2D04)

/** Fresh forest green for delivered celebration & promo highlights. */
val ForestGreen = Color(0xFF247A37)
val DeliveredGreen = Color(0xFF2EA44F)

/** Warm gold accent: live-order strip, promo badges. Text on it is always [Ink]. */
val Mangga = Color(0xFFFFAA00)
val ManggaTint = Color(0xFFFFF5DB)
val ManggaDeep = Color(0xFF7A4B00)

/** Semantic success green for delivered / paid / open states. */
val SuccessTint = Color(0xFFE7F6EC)
val SuccessInk = Color(0xFF156E3A)

/** Warm cream canvas behind crisp white cards. */
val Canvas = Color(0xFFFBF8F3)
val Paper = Color(0xFFFFFFFF)
val SurfaceSunk = Color(0xFFF3EEE5)

val Ink = Color(0xFF1A1D21)
val InkMuted = Color(0xFF6B7078)
val Line = Color(0xFFEDE6DA)

/** Chili red for errors and declined orders. */
val Sili = Color(0xFFC62828)

/** Container/content color pairs for order and payment states. */
data class StatusColors(val container: Color, val content: Color)

object StatusPalette {
    val pending = StatusColors(ManggaTint, ManggaDeep)
    val preparing = StatusColors(Color(0xFFE0ECFF), Color(0xFF14468C))
    val ready = StatusColors(Color(0xFFEDE6FF), Color(0xFF4A2D96))
    val assigned = StatusColors(Color(0xFFD9F1EF), Color(0xFF00575A))
    val onTheWay = StatusColors(DahonTint, DahonOnTint)
    val delivered = StatusColors(SuccessTint, SuccessInk)
    val declined = StatusColors(Color(0xFFFFE0DD), Color(0xFF8C1712))
    val neutral = StatusColors(SurfaceSunk, Color(0xFF47515F))
}
