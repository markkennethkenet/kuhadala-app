package ph.kuhadala.app.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.StoreDashboardDto
import ph.kuhadala.app.data.remote.StoreSalesDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.StoreOwnerRepository
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.BottomActionBar
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.OrderSummaryCard
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.RiderInfoCard
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.SectionHeader
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.StatTile
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

data class StoreHome(
    val dashboard: StoreDashboardDto,
    val pending: List<OrderSummaryDto>,
    val sales: StoreSalesDto? = null,
)

class StoreDashboardViewModel(private val repo: StoreOwnerRepository) : LoadViewModel<StoreHome>({
    repo.dashboard().mapCatching { d ->
        StoreHome(
            dashboard = d,
            pending = repo.orders("active").getOrThrow().filter { it.status == "PENDING_STORE_CONFIRMATION" },
            sales = repo.sales().getOrNull(),
        )
    }
}) {
    var togglingOpen by mutableStateOf(false)
        private set

    fun setOpen(open: Boolean) {
        val current = (state as? UiState.Success)?.data ?: return
        togglingOpen = true
        viewModelScope.launch {
            repo.setOpen(open)
                .onSuccess { store ->
                    setData(current.copy(dashboard = current.dashboard.copy(store = store)))
                    message = UserMessage(if (store.isOpen) "Your store is open for orders" else "Your store is closed. Customers can't order.")
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            togglingOpen = false
        }
    }
}

@Composable
fun StoreDashboardScreen(onOpenOrders: () -> Unit, onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { StoreDashboardViewModel(it.storeOwnerRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    val storeName = (vm.state as? UiState.Success)?.data?.dashboard?.store?.name

    KScreen(title = storeName ?: "Dashboard", subtitle = "Store dashboard", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { home ->
            val d = home.dashboard
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // Operating status is the most important control for a store.
                Surface(
                    color = if (d.store.isOpen) StatusPalette.delivered.container else StatusPalette.neutral.container,
                    contentColor = if (d.store.isOpen) StatusPalette.delivered.content else StatusPalette.neutral.content,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(Modifier.fillMaxWidth().padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (d.store.isOpen) "Open for orders" else "Closed", style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (d.store.isOpen) "Customers can order from you now." else "Turn on when you're ready to take orders.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Switch(checked = d.store.isOpen, onCheckedChange = vm::setOpen, enabled = !vm.togglingOpen)
                    }
                }
                if (!d.store.isParticipating) {
                    InfoBanner("Your store is currently not listed in Kuhadala. Contact the Kuhadala team.", Icons.Filled.Info)
                }

                SectionHeader("Active orders")
                val a = d.activeByStatus
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("New, waiting for you", (a["PENDING_STORE_CONFIRMATION"] ?: 0).toString(), StatusPalette.pending, Modifier.weight(1f), onOpenOrders)
                    StatTile("Preparing", (a["PREPARING"] ?: 0).toString(), StatusPalette.preparing, Modifier.weight(1f), onOpenOrders)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Ready for pickup", (a["READY_FOR_PICKUP"] ?: 0).toString(), StatusPalette.ready, Modifier.weight(1f), onOpenOrders)
                    StatTile("With rider", ((a["RIDER_ASSIGNED"] ?: 0) + (a["ON_THE_WAY"] ?: 0)).toString(), StatusPalette.assigned, Modifier.weight(1f), onOpenOrders)
                }

                if (home.pending.isNotEmpty()) {
                    SectionHeader("Needs your confirmation")
                    home.pending.take(5).forEach { OrderSummaryCard(it, OrderViewer.STORE, onClick = { onOpenOrder(it.id) }) }
                }

                SectionHeader("Today")
                SectionCard {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(formatPeso(d.today.netSalesCentavos), style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "Net payout (${formatPeso(d.today.deliveredSalesCentavos)} gross − ${formatPeso(d.today.commissionCentavos)} commission)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(Modifier.weight(0.55f), horizontalAlignment = Alignment.End) {
                            Text("${d.today.deliveredCount} delivered", style = MaterialTheme.typography.bodyLarge)
                            Text("${d.today.declinedCount} declined", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                home.sales?.let { s ->
                    SectionHeader("Sales & payouts")
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            Column(Modifier.weight(1f)) {
                                Text("Last 7 days", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatPeso(s.week.netPayoutCentavos), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    "${s.week.orderCount} orders · ${formatPeso(s.week.grossCentavos)} gross",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text("All time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatPeso(s.allTime.netPayoutCentavos), style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "${s.allTime.orderCount} orders · ${formatPeso(s.allTime.commissionCentavos)} comm.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Orders list
// ---------------------------------------------------------------------------

class StoreOrdersViewModel(private val repo: StoreOwnerRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.orders("all") })

private enum class StoreFilter(val label: String, val statuses: Set<String>) {
    NEW("New", setOf("PENDING_STORE_CONFIRMATION")),
    PREPARING("Preparing", setOf("PREPARING")),
    READY("Ready", setOf("READY_FOR_PICKUP")),
    WITH_RIDER("With rider", setOf("RIDER_ASSIGNED", "ON_THE_WAY")),
    ALL_ACTIVE("All active", OrderStatus.entries.filter { !it.isFinal }.map { it.name }.toSet()),
}

@Composable
fun StoreOrdersScreen(onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { StoreOrdersViewModel(it.storeOwnerRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    var history by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(StoreFilter.ALL_ACTIVE) }

    KScreen(title = "Orders", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { orders ->
            val active = orders.filter { OrderStatus.from(it.status)?.isFinal == false }.sortedBy { it.createdAt }
            val past = orders.filter { OrderStatus.from(it.status)?.isFinal != false }
            val shown = if (history) past else active.filter { it.status in filter.statuses }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                item {
                    PillTabs(listOf("Active (${active.size})", "History"), selected = if (history) 1 else 0, onSelect = { history = it == 1 })
                }
                if (!history) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            items(StoreFilter.entries.toList()) { f ->
                                val count = active.count { it.status in f.statuses }
                                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("${f.label} ($count)") })
                            }
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.AutoMirrored.Filled.ReceiptLong,
                            if (history) "No past orders yet" else "Nothing here right now",
                            if (history) "Delivered and declined orders will appear here." else "New orders appear here automatically. Keep your store open to receive them.",
                        )
                    }
                }
                items(shown, key = { it.id }) { OrderSummaryCard(it, OrderViewer.STORE, onClick = { onOpenOrder(it.id) }) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Order detail with store actions
// ---------------------------------------------------------------------------

class StoreOrderViewModel(private val orderId: String, private val repo: StoreOwnerRepository) :
    LoadViewModel<OrderDetailDto>({ repo.order(orderId) }) {
    fun accept() = runAction("accept", "Order accepted. Start preparing it.", { repo.accept(orderId) })
    fun decline(reason: String) = runAction("decline", "Order declined. The customer was notified.", { repo.decline(orderId, reason) })
    fun markReady() = runAction("ready", "Marked ready. A dispatcher will assign a rider.", { repo.markReady(orderId) })
}

@Composable
fun StoreOrderDetailScreen(orderId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = orderId) { StoreOrderViewModel(orderId, it.storeOwnerRepository) }
    val finished = (vm.state as? UiState.Success)?.data?.let { it.status == "DELIVERED" && it.payment.status != "PENDING" || it.status == "DECLINED_BY_STORE" } ?: false
    LiveRefresh(pollMillis = if (finished) null else 15_000, onRefresh = vm::refreshSilently)
    var confirmAccept by remember { mutableStateOf(false) }
    var showDecline by remember { mutableStateOf(false) }
    var confirmReady by remember { mutableStateOf(false) }
    val order = (vm.state as? UiState.Success)?.data

    KScreen(
        title = order?.orderNumber ?: "Order",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            when (order?.status) {
                "PENDING_STORE_CONFIRMATION" -> BottomActionBar {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        SecondaryButton(
                            "Decline", { showDecline = true }, Modifier.weight(1f),
                            icon = Icons.Filled.Close, loading = vm.busyAction == "decline",
                            contentColor = MaterialTheme.colorScheme.error, enabled = vm.busyAction == null,
                        )
                        PrimaryButton(
                            "Accept", { confirmAccept = true }, Modifier.weight(1f),
                            icon = Icons.Filled.Check, loading = vm.busyAction == "accept", enabled = vm.busyAction == null,
                        )
                    }
                }
                "PREPARING" -> BottomActionBar {
                    PrimaryButton("Mark ready for pickup", { confirmReady = true }, icon = Icons.Filled.Inventory2, loading = vm.busyAction == "ready")
                }
                else -> Unit
            }
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { o ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                OrderHeader(o, OrderViewer.STORE)
                if (o.status == "READY_FOR_PICKUP") {
                    InfoBanner("Waiting for the dispatcher to assign a rider.", Icons.Filled.Storefront)
                }
                OrderItemsCard(o)
                RiderInfoCard(o)
                DeliveryInfoCard(o, showCustomerContact = true)
                StatusTimeline(o)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (confirmAccept && order != null) {
        ConfirmDialog(
            title = "Accept order ${order.orderNumber}?",
            message = "${order.items.sumOf { it.quantity }} item(s), ${formatPeso(order.subtotalCentavos)}. The customer will be told you're preparing it.",
            confirmLabel = "Accept",
            onConfirm = { confirmAccept = false; vm.accept() },
            onDismiss = { confirmAccept = false },
        )
    }
    if (confirmReady) {
        ConfirmDialog(
            title = "Order ready for pickup?",
            message = "Only mark it ready when it's packed. A rider will be sent to collect it.",
            confirmLabel = "Mark ready",
            onConfirm = { confirmReady = false; vm.markReady() },
            onDismiss = { confirmReady = false },
        )
    }
    if (showDecline) {
        DeclineDialog(onDismiss = { showDecline = false }, onDecline = { reason -> showDecline = false; vm.decline(reason) })
    }
}

@Composable
private fun DeclineDialog(onDismiss: () -> Unit, onDecline: (String) -> Unit) {
    val presets = listOf("Item out of stock", "Too many orders right now", "Closing soon", "Cannot deliver this order")
    var reason by remember { mutableStateOf("") }
    val valid = reason.trim().length >= 3
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Decline this order?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("Tell the customer why. They will see this message.", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    presets.forEach { p -> FilterChip(selected = reason == p, onClick = { reason = p }, label = { Text(p) }) }
                }
                KTextField(reason, { reason = it.take(300) }, "Reason", singleLine = false, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecline(reason.trim()) }, enabled = valid) {
                Text("Decline order", color = if (valid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep order") } },
    )
}

