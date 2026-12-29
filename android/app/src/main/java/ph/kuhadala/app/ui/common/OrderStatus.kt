package ph.kuhadala.app.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.ui.graphics.vector.ImageVector
import ph.kuhadala.app.ui.theme.StatusColors
import ph.kuhadala.app.ui.theme.StatusPalette

/** UI metadata for the backend's order statuses. */
enum class OrderStatus(val label: String, val customerLabel: String, val colors: StatusColors, val icon: ImageVector) {
    PENDING_STORE_CONFIRMATION("Pending confirmation", "Waiting for the store", StatusPalette.pending, Icons.Filled.HourglassTop),
    PREPARING("Preparing", "Being prepared", StatusPalette.preparing, Icons.Filled.Restaurant),
    READY_FOR_PICKUP("Ready for pickup", "Ready, finding a rider", StatusPalette.ready, Icons.Filled.Inventory2),
    RIDER_ASSIGNED("Rider assigned", "Rider assigned", StatusPalette.assigned, Icons.Filled.TwoWheeler),
    ON_THE_WAY("On the way", "On the way to you", StatusPalette.onTheWay, Icons.Filled.DeliveryDining),
    DELIVERED("Delivered", "Delivered", StatusPalette.delivered, Icons.Filled.CheckCircle),
    DECLINED_BY_STORE("Declined by store", "Declined by the store", StatusPalette.declined, Icons.Filled.DoNotDisturbOn),
    CANCELLED("Cancelled", "Cancelled", StatusPalette.neutral, Icons.Filled.Cancel),
    FAILED_DELIVERY("Delivery failed", "Delivery failed", StatusPalette.declined, Icons.Filled.ErrorOutline);

    val isFinal: Boolean get() = this == DELIVERED || this == DECLINED_BY_STORE || this == CANCELLED || this == FAILED_DELIVERY

    companion object {
        fun from(value: String): OrderStatus? = entries.firstOrNull { it.name == value }

        /** The main path shown as a progress tracker. */
        val progressSteps = listOf(PENDING_STORE_CONFIRMATION, PREPARING, READY_FOR_PICKUP, RIDER_ASSIGNED, ON_THE_WAY, DELIVERED)
    }
}

fun paymentColors(status: String): StatusColors = when (status) {
    "COLLECTED" -> StatusPalette.delivered
    "PENDING" -> StatusPalette.pending
    else -> StatusPalette.neutral
}

fun paymentLabel(status: String): String = when (status) {
    "COLLECTED" -> "Cash collected"
    "PENDING" -> "Cash due on delivery"
    "VOIDED" -> "Voided"
    else -> status
}
