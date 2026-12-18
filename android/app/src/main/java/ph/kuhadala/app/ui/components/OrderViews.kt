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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (viewer == OrderViewer.CUSTOMER) order.storeName else order.orderNumber,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Money(order.totalCentavos, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(2.dp))
        val subtitle = when (viewer) {
            OrderViewer.CUSTOMER -> "${order.orderNumber} · ${order.itemCount} item${if (order.itemCount == 1) "" else "s"}"
            OrderViewer.STORE -> "${order.customerName} · ${order.itemCount} item${if (order.itemCount == 1) "" else "s"}"
            OrderViewer.RIDER -> "${order.storeName} → ${order.customerName}, ${order.barangay}"
            OrderViewer.DISPATCHER -> "${order.storeName} → ${order.barangay}"
        }
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                val ack = if (order.assignmentStatus == "ASSIGNED") " · not yet acknowledged" else ""
                Text("${order.riderName}$ack", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Horizontal progress through the main lifecycle. */
@Composable
fun OrderProgress(status: String, modifier: Modifier = Modifier) {
    val current = OrderStatus.from(status) ?: return
    if (current == OrderStatus.DECLINED_BY_STORE) return
    val steps = OrderStatus.progressSteps
    val index = steps.indexOf(current)
    Column(modifier.semantics { contentDescription = "Step ${index + 1} of ${steps.size}: ${current.label}" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            steps.forEachIndexed { i, _ ->
                val done = i <= index
                Box(
                    Modifier.size(if (i == index) 14.dp else 10.dp).background(
                        if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
                )
                if (i < steps.lastIndex) {
                    Box(
                        Modifier.weight(1f).height(3.dp).background(
                            if (i < index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Step ${index + 1} of ${steps.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun OrderHeader(order: OrderDetailDto, viewer: OrderViewer) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(order.orderNumber, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Placed ${formatTimestamp(order.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusChip(order.status, customerFacing = viewer == OrderViewer.CUSTOMER)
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
                Text("${item.quantity}×", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(36.dp))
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
            InfoRow(Icons.Filled.Person, "Contact", "${d.contactName} · ${d.contactPhone}") {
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
        val vehicle = listOfNotNull(rider.vehicleType, rider.plateNumber).joinToString(" · ")
        InfoRow(Icons.AutoMirrored.Filled.DirectionsBike, rider.fullName ?: "Rider", vehicle.ifBlank { "Rider" }) {
            CallButton(rider.phone, rider.fullName ?: "rider")
        }
        val ack = when {
            rider.assignmentStatus == "ASSIGNED" -> "Assigned ${formatTimestamp(rider.assignedAt)} · not yet acknowledged"
            rider.acknowledgedAt != null -> "Acknowledged ${formatTimestamp(rider.acknowledgedAt)}"
            else -> "Assigned ${formatTimestamp(rider.assignedAt)}"
        }
        Text(ack, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Status history with who made each change and when. */
@Composable
fun StatusTimeline(order: OrderDetailDto) {
    if (order.statusHistory.isEmpty()) return
    SectionCard(title = "Order history") {
        order.statusHistory.reversed().forEachIndexed { i, h ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Box(
                    Modifier.padding(top = 3.dp).size(18.dp).background(
                        if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (i == 0) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                }
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(OrderStatus.from(h.toStatus)?.label ?: h.toStatusLabel, style = MaterialTheme.typography.bodyLarge)
                    val who = "${h.changedByName} (${h.changedByRole.lowercase().replaceFirstChar { it.uppercase() }})"
                    Text("$who · ${formatFullTimestamp(h.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    h.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}
