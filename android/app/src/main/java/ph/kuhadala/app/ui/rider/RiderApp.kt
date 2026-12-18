package ph.kuhadala.app.ui.rider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatTimestamp
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.RiderProfileDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.RiderRepository
import ph.kuhadala.app.ui.account.AccountSection
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.BottomActionBar
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.InfoRow
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.ListCard
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.PaymentChip
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.StatTile
import ph.kuhadala.app.ui.components.StatusChip
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.components.StoreInfoCard
import ph.kuhadala.app.ui.navigation.NotificationsRoute
import ph.kuhadala.app.ui.navigation.RiderActiveRoute
import ph.kuhadala.app.ui.navigation.RiderDeliveryRoute
import ph.kuhadala.app.ui.navigation.RiderHistoryRoute
import ph.kuhadala.app.ui.navigation.RiderProfileRoute
import ph.kuhadala.app.ui.navigation.RoleShell
import ph.kuhadala.app.ui.navigation.ShellTab
import ph.kuhadala.app.ui.notifications.NotificationsScreen
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette

@Composable
fun RiderApp(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val nav = rememberNavController()
    val toNotifications = { nav.navigate(NotificationsRoute) }
    val openDelivery = { id: String -> nav.navigate(RiderDeliveryRoute(id)) }

    RoleShell(
        navController = nav,
        tabs = listOf(
            ShellTab(RiderActiveRoute, "Deliveries", Icons.Filled.TwoWheeler),
            ShellTab(RiderHistoryRoute, "History", Icons.Filled.History),
            ShellTab(RiderProfileRoute, "Profile", Icons.Filled.Person),
        ),
        startDestination = RiderActiveRoute,
        openNotifications = openNotifications,
        onNotificationsOpened = onNotificationsOpened,
    ) {
        composable<RiderActiveRoute> { RiderActiveScreen(onOpen = openDelivery, onNotifications = toNotifications) }
        composable<RiderHistoryRoute> { RiderHistoryScreen(onOpen = openDelivery, onNotifications = toNotifications) }
        composable<RiderDeliveryRoute> { entry ->
            RiderDeliveryScreen(entry.toRoute<RiderDeliveryRoute>().orderId, onBack = { nav.popBackStack() })
        }
        composable<RiderProfileRoute> { RiderProfileScreen(onNotifications = toNotifications) }
        composable<NotificationsRoute> { NotificationsScreen(onBack = { nav.popBackStack() }, onOpenOrder = openDelivery) }
    }
}

// ---------------------------------------------------------------------------
// Active deliveries
// ---------------------------------------------------------------------------

data class RiderHome(val profile: RiderProfileDto, val deliveries: List<OrderSummaryDto>)

class RiderActiveViewModel(private val repo: RiderRepository) : LoadViewModel<RiderHome>({
    repo.profile().mapCatching { RiderHome(it, repo.deliveries("active").getOrThrow()) }
}) {
    var togglingDuty by mutableStateOf(false)
        private set

    fun setAvailable(available: Boolean) {
        val current = (state as? UiState.Success)?.data ?: return
        togglingDuty = true
        viewModelScope.launch {
            repo.setAvailable(available)
                .onSuccess {
                    setData(current.copy(profile = it))
                    message = UserMessage(if (available) "You're on duty. Dispatch can assign you deliveries." else "You're off duty.")
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            togglingDuty = false
        }
    }
}

@Composable
fun RiderActiveScreen(onOpen: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { RiderActiveViewModel(it.riderRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)

    KScreen(title = "Deliveries", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { home ->
            val onDuty = home.profile.availability == "AVAILABLE"
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                item {
                    Surface(
                        color = if (onDuty) StatusPalette.delivered.container else StatusPalette.neutral.container,
                        contentColor = if (onDuty) StatusPalette.delivered.content else StatusPalette.neutral.content,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (onDuty) "On duty" else "Off duty", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    if (onDuty) "You can receive new deliveries." else "Turn on to receive deliveries.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Switch(checked = onDuty, onCheckedChange = vm::setAvailable, enabled = !vm.togglingDuty)
                        }
                    }
                }
                if (home.deliveries.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.Filled.TwoWheeler,
                            "No deliveries assigned",
                            if (onDuty) "When dispatch assigns you an order it will show up here and you'll get a notification." else "Go on duty to start receiving deliveries.",
                        )
                    }
                }
                items(home.deliveries, key = { it.id }) { DeliveryCard(it, onClick = { onOpen(it.id) }) }
            }
        }
    }
}

@Composable
private fun DeliveryCard(order: OrderSummaryDto, onClick: () -> Unit) {
    ListCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(order.orderNumber, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StatusChip(order.status)
        }
        Spacer(Modifier.height(Spacing.sm))
        Text("Pick up: ${order.storeName}", style = MaterialTheme.typography.bodyMedium)
        Text("Deliver to: ${order.customerName} · ${order.deliveryAddressLine}, ${order.barangay}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Collect (COD)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Money(order.totalCentavos, style = MaterialTheme.typography.titleMedium)
            }
            when {
                order.status == "DELIVERED" && order.paymentStatus == "PENDING" -> Pill("Confirm cash", StatusPalette.pending, icon = Icons.Filled.Payments)
                order.assignmentStatus == "ASSIGNED" -> Pill("New", StatusPalette.ready)
                else -> PaymentChip(order.paymentStatus)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------

class RiderHistoryViewModel(private val repo: RiderRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.deliveries("history") })

@Composable
fun RiderHistoryScreen(onOpen: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { RiderHistoryViewModel(it.riderRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    KScreen(title = "Delivery history", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { list ->
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize()) { EmptyState(Icons.Filled.History, "No completed deliveries yet", "Deliveries you complete will be listed here.") }
            } else {
                val collected = list.filter { it.paymentStatus == "COLLECTED" }.sumOf { it.totalCentavos }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            StatTile("Deliveries shown", list.size.toString(), StatusPalette.delivered, Modifier.weight(1f))
                            StatTile("Cash collected", formatPeso(collected), StatusPalette.assigned, Modifier.weight(1f))
                        }
                    }
                    items(list, key = { it.id }) { o ->
                        ListCard(onClick = { onOpen(o.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(o.orderNumber, style = MaterialTheme.typography.titleSmall)
                                    Text("${o.storeName} → ${o.barangay}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatTimestamp(o.updatedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Money(o.totalCentavos)
                                    PaymentChip(o.paymentStatus)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Delivery detail and the rider's step-by-step actions
// ---------------------------------------------------------------------------

private enum class RiderStep { ACKNOWLEDGE, PICK_UP, DELIVER, COLLECT, DONE, NONE }

private fun OrderDetailDto.riderStep(): RiderStep = when {
    status == "RIDER_ASSIGNED" && rider?.assignmentStatus == "ASSIGNED" -> RiderStep.ACKNOWLEDGE
    status == "RIDER_ASSIGNED" -> RiderStep.PICK_UP
    status == "ON_THE_WAY" -> RiderStep.DELIVER
    status == "DELIVERED" && payment.status == "PENDING" -> RiderStep.COLLECT
    status == "DELIVERED" -> RiderStep.DONE
    else -> RiderStep.NONE
}

class RiderDeliveryViewModel(private val orderId: String, private val repo: RiderRepository) :
    LoadViewModel<OrderDetailDto>({ repo.delivery(orderId) }) {
    fun acknowledge() = runAction("ack", "Delivery accepted. Head to the store.", { repo.acknowledge(orderId) })
    fun pickUp() = runAction("pickup", "On the way! The customer was notified.", { repo.pickUp(orderId) })
    fun deliver(note: String?) = runAction("deliver", "Marked as delivered. Now confirm the cash.", { repo.deliver(orderId, note) })
    fun collect(amount: Int) = runAction("collect", "Cash collection recorded. Delivery complete!", { repo.collectPayment(orderId, amount) })
}

@Composable
fun RiderDeliveryScreen(orderId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = orderId) { RiderDeliveryViewModel(orderId, it.riderRepository) }
    val finished = (vm.state as? UiState.Success)?.data?.let { it.status == "DELIVERED" && it.payment.status != "PENDING" || it.status == "DECLINED_BY_STORE" } ?: false
    LiveRefresh(pollMillis = if (finished) null else 15_000, onRefresh = vm::refreshSilently)
    val order = (vm.state as? UiState.Success)?.data
    var confirmPickup by remember { mutableStateOf(false) }
    var showDeliver by remember { mutableStateOf(false) }
    var confirmCollect by remember { mutableStateOf(false) }

    KScreen(
        title = order?.orderNumber ?: "Delivery",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            val busy = vm.busyAction != null
            when (order?.riderStep()) {
                RiderStep.ACKNOWLEDGE -> BottomActionBar { PrimaryButton("Accept delivery", vm::acknowledge, icon = Icons.Filled.ThumbUp, loading = vm.busyAction == "ack") }
                RiderStep.PICK_UP -> BottomActionBar { PrimaryButton("Picked up – start delivery", { confirmPickup = true }, icon = Icons.Filled.Inventory2, loading = vm.busyAction == "pickup", enabled = !busy) }
                RiderStep.DELIVER -> BottomActionBar { PrimaryButton("Mark as delivered", { showDeliver = true }, icon = Icons.Filled.TaskAlt, loading = vm.busyAction == "deliver", enabled = !busy) }
                RiderStep.COLLECT -> BottomActionBar {
                    PrimaryButton("Confirm cash received · ${formatPeso(order.totalCentavos)}", { confirmCollect = true }, icon = Icons.Filled.Payments, loading = vm.busyAction == "collect", enabled = !busy)
                }
                else -> Unit
            }
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { o ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OrderHeader(o, OrderViewer.RIDER)
                when (o.riderStep()) {
                    RiderStep.ACKNOWLEDGE -> InfoBanner("New delivery from dispatch. Accept it to let them know you're on it.", Icons.AutoMirrored.Filled.DirectionsBike)
                    RiderStep.PICK_UP -> InfoBanner("Go to ${o.store.name} and collect the order. Tap \"Picked up\" once you have it.", Icons.Filled.Inventory2)
                    RiderStep.DELIVER -> InfoBanner("Deliver to ${o.delivery.contactName}. Collect ${formatPeso(o.totalCentavos)} in cash.", Icons.Filled.TwoWheeler)
                    RiderStep.COLLECT -> InfoBanner("Confirm that you received ${formatPeso(o.totalCentavos)} from the customer.", Icons.Filled.Payments)
                    RiderStep.DONE -> InfoBanner(
                        "Delivered and cash confirmed${o.payment.collectedAt?.let { " · " + formatTimestamp(it) } ?: ""}.",
                        Icons.Filled.CheckCircle,
                        containerColor = StatusPalette.delivered.container,
                        contentColor = StatusPalette.delivered.content,
                    )
                    RiderStep.NONE -> Unit
                }
                SectionCard(title = "Cash on delivery") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Amount to collect", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Money(o.totalCentavos, style = MaterialTheme.typography.headlineSmall)
                        }
                        PaymentChip(o.payment.status)
                    }
                }
                StoreInfoCard(o, title = "Pick up from")
                DeliveryInfoCard(o, showCustomerContact = true)
                OrderItemsCard(o)
                StatusTimeline(o)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (confirmPickup && order != null) {
        ConfirmDialog(
            title = "Picked up the order?",
            message = "Confirm you have all ${order.items.sumOf { it.quantity }} item(s) from ${order.store.name}. The customer will be told you're on the way.",
            confirmLabel = "Start delivery",
            onConfirm = { confirmPickup = false; vm.pickUp() },
            onDismiss = { confirmPickup = false },
        )
    }
    if (showDeliver) {
        DeliverDialog(onDismiss = { showDeliver = false }, onConfirm = { note -> showDeliver = false; vm.deliver(note) })
    }
    if (confirmCollect && order != null) {
        ConfirmDialog(
            title = "Cash received?",
            message = "Confirm you collected exactly ${formatPeso(order.totalCentavos)} for ${order.orderNumber}. This can't be undone.",
            confirmLabel = "Confirm ${formatPeso(order.totalCentavos)}",
            onConfirm = { confirmCollect = false; vm.collect(order.totalCentavos) },
            onDismiss = { confirmCollect = false },
        )
    }
}

@Composable
private fun DeliverDialog(onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Order delivered?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("Only mark it delivered once the customer has the order.", style = MaterialTheme.typography.bodyMedium)
                KTextField(note, { note = it.take(300) }, "Note (optional)", supportingText = "e.g. Left with the guard", singleLine = false)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(note.trim().ifEmpty { null }) }) { Text("Mark delivered") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------------
// Profile
// ---------------------------------------------------------------------------

class RiderProfileViewModel(private val repo: RiderRepository) : LoadViewModel<RiderProfileDto>({ repo.profile() }) {
    fun setAvailable(available: Boolean) =
        runAction("duty", if (available) "You're on duty" else "You're off duty", { repo.setAvailable(available) })
}

@Composable
fun RiderProfileScreen(onNotifications: () -> Unit) {
    val vm = appViewModel { RiderProfileViewModel(it.riderRepository) }
    KScreen(title = "Profile", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { p ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SectionCard {
                    Text(p.fullName, style = MaterialTheme.typography.titleLarge)
                    InfoRow(Icons.Filled.TwoWheeler, "Vehicle", listOfNotNull(p.vehicleType, p.plateNumber).joinToString(" · "))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Available for deliveries", style = MaterialTheme.typography.bodyLarge)
                            Text(if (p.availability == "AVAILABLE") "On duty" else "Off duty", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = p.availability == "AVAILABLE", onCheckedChange = vm::setAvailable, enabled = vm.busyAction == null)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Active", p.activeDeliveryCount.toString(), StatusPalette.onTheWay, Modifier.weight(1f))
                    StatTile("Completed", p.completedDeliveryCount.toString(), StatusPalette.delivered, Modifier.weight(1f))
                }
                AccountSection(onMessage = { vm.message = it })
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}
