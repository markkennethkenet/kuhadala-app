package ph.kuhadala.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ph.kuhadala.app.core.formatFullTimestamp
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatRelative
import ph.kuhadala.app.core.formatTimestamp
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.theme.Spacing

/** Which party is looking at an order list; decides what the card emphasizes. */
enum class OrderViewer { CUSTOMER, STORE, RIDER, DISPATCHER }

@Composable
fun OrderSummaryCard(order: OrderSummaryDto, viewer: OrderViewer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListCard(onClick = onClick, modifier = modifier) {
        val items = "${order.itemCount} item${if (order.itemCount == 1) "" else "s"}"
        val subtitle = when (viewer) {
            OrderViewer.CUSTOMER -> "$items, ${order.orderNumber}"
            OrderViewer.STORE -> "${order.customerName}, $items"
            OrderViewer.RIDER -> "${order.storeName} to ${order.customerName}, ${order.barangay}"
            OrderViewer.DISPATCHER -> "${order.storeName} to ${order.barangay}"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (viewer == OrderViewer.CUSTOMER) {
                ProductImage(null, contentDescription = null, name = order.storeName, size = 48.dp, shape = MaterialTheme.shapes.small)
                Spacer(Modifier.width(Spacing.md))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (viewer == OrderViewer.CUSTOMER) order.storeName else order.orderNumber,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(Spacing.sm))
            Money(order.totalCentavos, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            StatusChip(order.status, customerFacing = viewer == OrderViewer.CUSTOMER)
            if (viewer == OrderViewer.RIDER && order.status == "DELIVERED" && order.paymentStatus == "PENDING") {
                PaymentChip("PENDING")
            }
            Spacer(Modifier.weight(1f))
            Text(formatRelative(order.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (viewer == OrderViewer.DISPATCHER && order.riderName != null) {
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.DirectionsBike, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                val ack = if (order.assignmentStatus == "ASSIGNED") ", not yet acknowledged" else ""
                Text("${order.riderName}$ack", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Segmented progress through the main lifecycle, with what comes next. */
@Composable
fun OrderProgress(status: String, modifier: Modifier = Modifier) {
    val current = OrderStatus.from(status) ?: return
    if (current == OrderStatus.DECLINED_BY_STORE) return
    val steps = OrderStatus.progressSteps
    val index = steps.indexOf(current)
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "Step ${index + 1} of ${steps.size}: ${current.label}" }) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.forEachIndexed { i, _ ->
                Box(
                    Modifier.weight(1f).height(6.dp).background(
                        when {
                            i < index -> MaterialTheme.colorScheme.primary
                            i == index -> if (current == OrderStatus.DELIVERED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        CircleShape,
                    ),
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row {
            Text(
                "Step ${index + 1} of ${steps.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            steps.getOrNull(index + 1)?.let {
                Text("Next: ${it.label.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** What the current status means for the customer, in one sentence. */
private fun customerExplainer(order: OrderDetailDto): String? {
    val rider = order.rider?.fullName ?: "Your rider"
    return when (OrderStatus.from(order.status)) {
        OrderStatus.PENDING_STORE_CONFIRMATION -> "${order.store.name} has your order and will confirm it shortly."
        OrderStatus.PREPARING -> "${order.store.name} is preparing your order."
        OrderStatus.READY_FOR_PICKUP -> "Your order is packed. A rider is being assigned."
        OrderStatus.RIDER_ASSIGNED -> "$rider will pick up your order from ${order.store.name}."
        OrderStatus.ON_THE_WAY -> "$rider is bringing your order. Have ${formatPeso(order.totalCentavos)} in cash ready."
        OrderStatus.DELIVERED -> "Your order was delivered."
        else -> null
    }
}

/** Status card at the top of every order screen. */
@Composable
fun OrderHeader(order: OrderDetailDto, viewer: OrderViewer) {
    val status = OrderStatus.from(order.status)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(order.orderNumber, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                "Placed ${formatTimestamp(order.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (status != null) {
                Box(
                    Modifier.size(44.dp).background(status.colors.container, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(status.icon, contentDescription = null, tint = status.colors.content, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(Spacing.md))
            }
            Text(
                status?.let { if (viewer == OrderViewer.CUSTOMER) it.customerLabel else it.label } ?: order.status,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
        }
        if (viewer == OrderViewer.CUSTOMER) {
            customerExplainer(order)?.let {
                Spacer(Modifier.height(Spacing.sm))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (order.status != "DECLINED_BY_STORE") {
            Spacer(Modifier.height(Spacing.lg))
            OrderProgress(order.status)
        }
        if (order.declineReason != null) {
            Spacer(Modifier.height(Spacing.md))
            InfoBanner(
                "Declined: ${order.declineReason}",
                Icons.Filled.Info,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
fun OrderItemsCard(order: OrderDetailDto) {
    SectionCard(title = "Items") {
        order.items.forEach { item ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Box(
                    Modifier.padding(end = Spacing.md).size(28.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall),
                    contentAlignment = Alignment.Center,
                ) { Text("${item.quantity}×", style = MaterialTheme.typography.labelMedium) }
                Column(Modifier.weight(1f)) {
                    Text(item.productName, style = MaterialTheme.typography.bodyLarge)
                    Text(formatPeso(item.unitPriceCentavos) + " each", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Money(item.lineTotalCentavos)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
        AmountRow("Subtotal", order.subtotalCentavos)
        AmountRow("Delivery fee", order.deliveryFeeCentavos)
        AmountRow("Total", order.totalCentavos, emphasized = true)
        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Payment", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            PaymentChip(order.payment.status)
        }
        if (order.payment.collectedAt != null) {
            Text(
                "Collected ${formatTimestamp(order.payment.collectedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun DeliveryInfoCard(order: OrderDetailDto, showCustomerContact: Boolean) {
    SectionCard(title = "Delivery") {
        val d = order.delivery
        InfoRow(
            Icons.Filled.LocationOn,
            "Address",
            "${d.addressLine}, ${d.serviceArea.barangay}, ${d.serviceArea.municipality}",
        )
        d.landmark?.let { InfoRow(Icons.Filled.Place, "Landmark", it) }
        d.instructions?.let { InfoRow(Icons.AutoMirrored.Filled.Notes, "Instructions", it) }
        if (showCustomerContact) {
            InfoRow(Icons.Filled.Person, "Contact", "${d.contactName}, ${d.contactPhone}") {
                CallButton(d.contactPhone, d.contactName)
            }
        }
    }
}

@Composable
fun StoreInfoCard(order: OrderDetailDto, title: String = "Store") {
    SectionCard(title = title) {
        InfoRow(Icons.Filled.Storefront, order.store.name, order.store.addressLine ?: "Address not set") {
            CallButton(order.store.contactPhone, order.store.name)
        }
    }
}

@Composable
fun RiderInfoCard(order: OrderDetailDto) {
    val rider = order.rider ?: return
    SectionCard(title = "Rider") {
        val vehicle = listOfNotNull(rider.vehicleType, rider.plateNumber).joinToString(", ")
        InfoRow(Icons.AutoMirrored.Filled.DirectionsBike, rider.fullName ?: "Rider", vehicle.ifBlank { "Rider" }) {
            CallButton(rider.phone, rider.fullName ?: "rider")
        }
        val ack = when {
            rider.assignmentStatus == "ASSIGNED" -> "Assigned ${formatTimestamp(rider.assignedAt)}, not yet acknowledged"
            rider.acknowledgedAt != null -> "Acknowledged ${formatTimestamp(rider.acknowledgedAt)}"
            else -> "Assigned ${formatTimestamp(rider.assignedAt)}"
        }
        Text(ack, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Vertical orange stepper timeline matching modern tracking cards. */
@Composable
fun StatusTimeline(order: OrderDetailDto) {
    if (order.statusHistory.isEmpty()) return
    val steps = order.statusHistory
    SectionCard(title = "Order progress") {
        steps.forEachIndexed { i, h ->
            val isLast = i == steps.lastIndex
            val isLatest = isLast
            Row(Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(30.dp),
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (!isLast) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(34.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        )
                    }
                }
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f).padding(bottom = if (isLast) 0.dp else 14.dp)) {
                    Text(
                        OrderStatus.from(h.toStatus)?.customerLabel ?: h.toStatusLabel,
                        style = if (isLatest) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        formatFullTimestamp(h.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    h.note?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
