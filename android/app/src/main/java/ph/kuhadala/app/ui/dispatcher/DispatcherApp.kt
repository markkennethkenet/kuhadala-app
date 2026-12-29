package ph.kuhadala.app.ui.dispatcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.remote.DispatchDashboardDto
import ph.kuhadala.app.data.remote.DispatchRiderDto
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.DispatchRepository
import ph.kuhadala.app.ui.account.AccountSection
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.BottomActionBar
import ph.kuhadala.app.ui.components.CallButton
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.DangerButton
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.OrderSummaryCard
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.RetryRow
import ph.kuhadala.app.ui.components.RiderInfoCard
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SectionHeader
import ph.kuhadala.app.ui.components.StatTile
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.components.StoreInfoCard
import ph.kuhadala.app.ui.navigation.AccountRoute
import ph.kuhadala.app.ui.navigation.DispatchDashboardRoute
import ph.kuhadala.app.ui.navigation.DispatchOrderRoute
import ph.kuhadala.app.ui.navigation.DispatchOrdersRoute
import androidx.compose.material.icons.filled.ShoppingBag
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.data.remote.PabiliOrderDto
import ph.kuhadala.app.ui.navigation.DispatchPabiliRoute
import ph.kuhadala.app.ui.navigation.DispatchRidersRoute
import ph.kuhadala.app.ui.navigation.NotificationsRoute
import ph.kuhadala.app.ui.navigation.RoleShell
import ph.kuhadala.app.ui.navigation.ShellTab
import ph.kuhadala.app.ui.notifications.NotificationsScreen
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette

/** Order queues shown to dispatchers, in the order they work through them. */
enum class DispatchFilter(val label: String, val statuses: Set<String>, val history: Boolean = false) {
    READY("Needs rider", setOf("READY_FOR_PICKUP")),
    PENDING("Waiting for store", setOf("PENDING_STORE_CONFIRMATION")),
    PREPARING("Preparing", setOf("PREPARING")),
    WITH_RIDER("With rider", setOf("RIDER_ASSIGNED", "ON_THE_WAY")),
    HISTORY("Completed & declined", setOf("DELIVERED", "DECLINED_BY_STORE"), history = true),
}

@Composable
fun DispatcherApp(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val nav = rememberNavController()
    val toNotifications = { nav.navigate(NotificationsRoute) }
    val openOrder = { id: String -> nav.navigate(DispatchOrderRoute(id)) }
    val openQueue = { filter: DispatchFilter ->
        nav.navigate(DispatchOrdersRoute(filter.name)) {
            popUpTo(DispatchDashboardRoute) { saveState = true }
            launchSingleTop = true
        }
    }

    RoleShell(
        navController = nav,
        tabs = listOf(
            ShellTab(DispatchDashboardRoute, "Dashboard", Icons.Filled.SpaceDashboard),
            ShellTab(DispatchOrdersRoute(), "Orders", Icons.AutoMirrored.Filled.ReceiptLong),
            ShellTab(DispatchPabiliRoute, "Pabili", Icons.Filled.ShoppingBag),
            ShellTab(DispatchRidersRoute, "Riders", Icons.Filled.Groups),
            ShellTab(AccountRoute, "Account", Icons.Filled.Person),
        ),
        startDestination = DispatchDashboardRoute,
        openNotifications = openNotifications,
        onNotificationsOpened = onNotificationsOpened,
    ) {
        composable<DispatchDashboardRoute> {
            DispatchDashboardScreen(
                onOpenQueue = openQueue,
                onOpenRiders = { nav.navigate(DispatchRidersRoute) { popUpTo(DispatchDashboardRoute) { saveState = true }; launchSingleTop = true } },
                onOpenOrder = openOrder,
                onNotifications = toNotifications,
            )
        }
        composable<DispatchOrdersRoute> { entry ->
            val initial = DispatchFilter.entries.find { it.name == entry.toRoute<DispatchOrdersRoute>().filter } ?: DispatchFilter.READY
            DispatchOrdersScreen(initial, onOpenOrder = openOrder, onNotifications = toNotifications)
        }
        composable<DispatchOrderRoute> { entry ->
            DispatchOrderScreen(entry.toRoute<DispatchOrderRoute>().orderId, onBack = { nav.popBackStack() })
        }
        composable<DispatchPabiliRoute> { DispatchPabiliScreen(onNotifications = toNotifications) }
        composable<DispatchRidersRoute> { DispatchRidersScreen(onOpenOrder = openOrder, onNotifications = toNotifications) }
        composable<AccountRoute> { DispatcherAccountScreen(onNotifications = toNotifications) }
        composable<NotificationsRoute> { NotificationsScreen(onBack = { nav.popBackStack() }, onOpenOrder = openOrder) }
    }
}

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

data class DispatchHome(val dashboard: DispatchDashboardDto, val ready: List<OrderSummaryDto>)

class DispatchDashboardViewModel(private val repo: DispatchRepository) : LoadViewModel<DispatchHome>({
    repo.dashboard().mapCatching { DispatchHome(it, repo.orders(status = "READY_FOR_PICKUP").getOrThrow()) }
})

@Composable
fun DispatchDashboardScreen(
    onOpenQueue: (DispatchFilter) -> Unit,
    onOpenRiders: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onNotifications: () -> Unit,
) {
    val vm = appViewModel { DispatchDashboardViewModel(it.dispatchRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)

    KScreen(title = "Dispatch", subtitle = "Today in Poblacion", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { home ->
            val d = home.dashboard
            val a = d.activeByStatus
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Needs rider", (a["READY_FOR_PICKUP"] ?: 0).toString(), StatusPalette.ready, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.READY) }
                    StatTile("Waiting for store", (a["PENDING_STORE_CONFIRMATION"] ?: 0).toString(), StatusPalette.pending, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.PENDING) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Preparing", (a["PREPARING"] ?: 0).toString(), StatusPalette.preparing, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.PREPARING) }
                    StatTile("With rider", ((a["RIDER_ASSIGNED"] ?: 0) + (a["ON_THE_WAY"] ?: 0)).toString(), StatusPalette.onTheWay, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.WITH_RIDER) }
                }

                SectionHeader("Riders")
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Free", d.riders.available.toString(), StatusPalette.delivered, Modifier.weight(1f), onOpenRiders)
                    StatTile("On delivery", d.riders.busy.toString(), StatusPalette.assigned, Modifier.weight(1f), onOpenRiders)
                    StatTile("Off duty", d.riders.offDuty.toString(), StatusPalette.neutral, Modifier.weight(1f), onOpenRiders)
                }

                if (home.ready.isNotEmpty()) {
                    SectionHeader("Ready for pickup – assign a rider")
                    home.ready.take(5).forEach { OrderSummaryCard(it, OrderViewer.DISPATCHER, onClick = { onOpenOrder(it.id) }) }
                }

                SectionHeader("Today")
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatTile("Delivered", d.today.deliveredCount.toString(), StatusPalette.delivered, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.HISTORY) }
                    StatTile("Declined", d.today.declinedCount.toString(), StatusPalette.declined, Modifier.weight(1f)) { onOpenQueue(DispatchFilter.HISTORY) }
                    StatTile("Cash pending", d.today.codPendingCount.toString(), StatusPalette.pending, Modifier.weight(1f))
                }
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Order queues
// ---------------------------------------------------------------------------

class DispatchActiveOrdersViewModel(private val repo: DispatchRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.orders(scope = "active") })
class DispatchHistoryOrdersViewModel(private val repo: DispatchRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.orders(scope = "history") })

@Composable
fun DispatchOrdersScreen(initialFilter: DispatchFilter, onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    // A dashboard tile can open this tab with a different queue; apply it once per request.
    var appliedInitial by rememberSaveable { mutableStateOf(initialFilter) }
    if (appliedInitial != initialFilter) {
        appliedInitial = initialFilter
        filter = initialFilter
    }
    val activeVm = appViewModel(key = "dispatch-active") { DispatchActiveOrdersViewModel(it.dispatchRepository) }
    val historyVm = appViewModel(key = "dispatch-history") { DispatchHistoryOrdersViewModel(it.dispatchRepository) }
    val vm: LoadViewModel<List<OrderSummaryDto>> = if (filter.history) historyVm else activeVm
    LiveRefresh(onRefresh = vm::refreshSilently)

    KScreen(title = "Orders", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        Column(Modifier.fillMaxSize()) {
            val active = activeVm.state as? UiState.Success
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(DispatchFilter.entries.toList()) { f ->
                    val count = if (f.history) null else active?.data?.count { it.status in f.statuses }
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(if (count != null) "${f.label} ($count)" else f.label) })
                }
            }
            AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { orders ->
                val shown = orders.filter { it.status in filter.statuses }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    if (shown.isEmpty()) {
                        item {
                            EmptyState(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                "No orders in “${filter.label}”",
                                if (filter == DispatchFilter.READY) "Orders appear here as soon as a store marks them ready." else "Pull down to refresh.",
                            )
                        }
                    }
                    items(shown, key = { it.id }) { OrderSummaryCard(it, OrderViewer.DISPATCHER, onClick = { onOpenOrder(it.id) }) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Order detail with rider assignment
// ---------------------------------------------------------------------------

class DispatchOrderViewModel(private val orderId: String, private val repo: DispatchRepository) :
    LoadViewModel<OrderDetailDto>({ repo.order(orderId) }) {
    var riders by mutableStateOf<UiState<List<DispatchRiderDto>>>(UiState.Loading)
        private set

    fun loadRiders() {
        riders = UiState.Loading
        viewModelScope.launch {
            riders = repo.riders().fold({ UiState.Success(it) }, { UiState.Error(it.userMessage) })
        }
    }

    fun assign(rider: DispatchRiderDto, reassign: Boolean, onDone: () -> Unit) = runAction(
        "assign",
        "${rider.fullName} assigned. They've been notified.",
        { repo.assign(orderId, rider.id, reassign) },
        onSuccess = { onDone() },
        // e.g. the rider just went busy or another dispatcher assigned first: show the current picture.
        onFailure = { refreshSilently(); loadRiders() },
    )

    fun cancel(reason: String) = runAction("cancel", "Order cancelled.", { repo.cancelOrder(orderId, reason) })
}

@Composable
fun DispatchOrderScreen(orderId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = orderId) { DispatchOrderViewModel(orderId, it.dispatchRepository) }
    val finished = (vm.state as? UiState.Success)?.data?.let {
        it.status == "DELIVERED" && it.payment.status != "PENDING" ||
            it.status == "DECLINED_BY_STORE" || it.status == "CANCELLED" || it.status == "FAILED_DELIVERY"
    } ?: false
    LiveRefresh(pollMillis = if (finished) null else 15_000, onRefresh = vm::refreshSilently)
    val order = (vm.state as? UiState.Success)?.data
    var showSheet by remember { mutableStateOf(false) }
    var showCancel by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<DispatchRiderDto?>(null) }
    val reassign = order?.status == "RIDER_ASSIGNED"
    val cancellable = order?.status in setOf("PENDING_STORE_CONFIRMATION", "PREPARING", "READY_FOR_PICKUP", "RIDER_ASSIGNED")

    KScreen(
        title = order?.orderNumber ?: "Order",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            if (cancellable) {
                val busy = vm.busyAction != null
                BottomActionBar {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        when (order?.status) {
                            "READY_FOR_PICKUP" -> PrimaryButton("Assign rider", { vm.loadRiders(); showSheet = true }, icon = Icons.Filled.AssignmentInd, loading = vm.busyAction == "assign", enabled = !busy)
                            "RIDER_ASSIGNED" -> SecondaryButton("Change rider", { vm.loadRiders(); showSheet = true }, icon = Icons.Filled.SwapHoriz, loading = vm.busyAction == "assign", enabled = !busy)
                            else -> Unit
                        }
                        DangerButton("Cancel order", { showCancel = true }, icon = Icons.Filled.Cancel, loading = vm.busyAction == "cancel", enabled = !busy)
                    }
                }
            }
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { o ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OrderHeader(o, OrderViewer.DISPATCHER)
                when (o.status) {
                    "PENDING_STORE_CONFIRMATION" -> InfoBanner("Waiting for ${o.store.name} to accept.", Icons.AutoMirrored.Filled.ReceiptLong)
                    "PREPARING" -> InfoBanner("${o.store.name} is preparing this order. You can assign a rider once it's ready.", Icons.AutoMirrored.Filled.ReceiptLong)
                    "READY_FOR_PICKUP" -> InfoBanner("Ready at the store. Assign an available rider.", Icons.Filled.AssignmentInd)
                    "RIDER_ASSIGNED" -> InfoBanner(
                        if (o.rider?.assignmentStatus == "ACKNOWLEDGED") "Rider accepted and is heading to the store." else "Waiting for the rider to accept.",
                        Icons.Filled.TwoWheeler,
                    )
                    else -> Unit
                }
                RiderInfoCard(o)
                StoreInfoCard(o)
                DeliveryInfoCard(o, showCustomerContact = true)
                OrderItemsCard(o)
                StatusTimeline(o)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (showSheet) {
        RiderPickerSheet(
            state = vm.riders,
            currentRiderId = order?.rider?.id,
            onRetry = vm::loadRiders,
            onDismiss = { showSheet = false },
            onPick = { pending = it },
        )
    }
    pending?.let { rider ->
        ConfirmDialog(
            title = if (reassign) "Change rider to ${rider.fullName}?" else "Assign ${rider.fullName}?",
            message = if (reassign) {
                "${order?.rider?.fullName ?: "The current rider"} will be unassigned and notified. ${rider.fullName} will pick up ${order?.orderNumber} from ${order?.store?.name}."
            } else {
                "${rider.fullName} will pick up ${order?.orderNumber} from ${order?.store?.name} and deliver to ${order?.delivery?.serviceArea?.barangay}."
            },
            confirmLabel = if (reassign) "Change rider" else "Assign",
            onConfirm = {
                pending = null
                vm.assign(rider, reassign) { showSheet = false }
            },
            onDismiss = { pending = null },
        )
    }
    if (showCancel) {
        var reason by remember { mutableStateOf("") }
        val valid = reason.trim().length >= 3
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text("Cancel this order?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Reserved stock will be restored and the customer, store, and assigned rider (if any) will be notified.")
                    KTextField(reason, { reason = it.take(300) }, "Reason *", supportingText = "e.g. Customer called to cancel")
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = { showCancel = false; vm.cancel(reason.trim()) }) { Text("Cancel order") }
            },
            dismissButton = { TextButton(onClick = { showCancel = false }) { Text("Keep order") } },
        )
    }
}

@Composable
private fun RiderPickerSheet(
    state: UiState<List<DispatchRiderDto>>,
    currentRiderId: String?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (DispatchRiderDto) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = Spacing.lg)) {
            Text("Choose a rider", style = MaterialTheme.typography.titleLarge)
            Text("Only free, on-duty riders can be assigned.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.md))
            when (state) {
                UiState.Loading -> Box(Modifier.fillMaxWidth().height(160.dp)) { LoadingState() }
                is UiState.Error -> RetryRow(state.message, onRetry)
                is UiState.Success -> {
                    val riders = state.data.filter { it.id != currentRiderId }
                        .sortedWith(compareByDescending<DispatchRiderDto> { it.isAssignable }.thenBy { it.fullName })
                    if (riders.isEmpty()) {
                        Text("No other riders are set up yet.", modifier = Modifier.padding(vertical = Spacing.lg))
                    }
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(riders, key = { it.id }) { r ->
                            RiderRow(r, enabled = r.isAssignable, onClick = { onPick(r) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

@Composable
private fun RiderRow(r: DispatchRiderDto, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    r.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    listOfNotNull(r.vehicleType, r.plateNumber, "${r.completedToday} done today").joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RiderStatePill(r)
        }
    }
}

@Composable
private fun RiderStatePill(r: DispatchRiderDto) {
    when {
        r.availability != "AVAILABLE" -> Pill("Off duty", StatusPalette.neutral)
        r.isBusy -> Pill("On delivery" + (r.activeOrder?.orderNumber?.let { ", $it" } ?: ""), StatusPalette.assigned)
        else -> Pill("Free", StatusPalette.delivered)
    }
}

// ---------------------------------------------------------------------------
// Riders
// ---------------------------------------------------------------------------

class DispatchRidersViewModel(private val repo: DispatchRepository) : LoadViewModel<List<DispatchRiderDto>>({ repo.riders() }) {
    fun setAvailability(rider: DispatchRiderDto, available: Boolean) {
        viewModelScope.launch {
            repo.setRiderAvailability(rider.id, available)
                .onSuccess { updated ->
                    val list = (state as? UiState.Success)?.data.orEmpty()
                    setData(list.map { if (it.id == updated.id) updated else it })
                    message = UserMessage("${rider.fullName} is now ${if (available) "on duty" else "off duty"}")
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }
}

@Composable
fun DispatchRidersScreen(onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { DispatchRidersViewModel(it.dispatchRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    var confirmOff by remember { mutableStateOf<DispatchRiderDto?>(null) }

    KScreen(title = "Riders", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { riders ->
            if (riders.isEmpty()) {
                Box(Modifier.fillMaxSize()) { EmptyState(Icons.Filled.TwoWheeler, "No riders yet", "Rider accounts are created by the Kuhadala admin.") }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    items(riders, key = { it.id }) { r ->
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        listOfNotNull(r.vehicleType, r.plateNumber).joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                CallButton(r.phone, r.fullName)
                            }
                            Spacer(Modifier.height(Spacing.sm))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    RiderStatePill(r)
                                    Text("${r.completedToday} delivered today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Switch(
                                        checked = r.availability == "AVAILABLE",
                                        onCheckedChange = { on -> if (on) vm.setAvailability(r, true) else confirmOff = r },
                                    )
                                    Text("On duty", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            r.activeOrder?.let { active ->
                                Spacer(Modifier.height(Spacing.sm))
                                SecondaryButton("View ${active.orderNumber ?: "active order"}", { onOpenOrder(active.id) })
                            }
                        }
                    }
                }
            }
        }
    }

    confirmOff?.let { r ->
        ConfirmDialog(
            title = "Set ${r.fullName} off duty?",
            message = if (r.isBusy) "They'll finish their current delivery but won't get new ones." else "They won't receive new deliveries until set on duty again.",
            confirmLabel = "Set off duty",
            onConfirm = { vm.setAvailability(r, false); confirmOff = null },
            onDismiss = { confirmOff = null },
        )
    }
}

// ---------------------------------------------------------------------------
// Account
// ---------------------------------------------------------------------------

@Composable
fun DispatcherAccountScreen(onNotifications: () -> Unit) {
    var message by remember { mutableStateOf<UserMessage?>(null) }
    KScreen(title = "Account", onNotifications = onNotifications, message = message, onMessageShown = { message = null }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            AccountSection(onMessage = { message = it })
        }
    }
}

// ---------------------------------------------------------------------------
// Pabili dispatch queue (assign riders to Buy-for-Me requests from phone)
// ---------------------------------------------------------------------------

data class DispatchPabiliData(val requests: List<PabiliOrderDto>, val riders: List<DispatchRiderDto>)

class DispatchPabiliViewModel(private val repo: DispatchRepository) : LoadViewModel<DispatchPabiliData>({
    repo.pabiliOrders("active").mapCatching { list ->
        DispatchPabiliData(list, repo.riders().getOrThrow())
    }
}) {
    var assigningId by mutableStateOf<String?>(null)
        private set

    fun assign(pabiliId: String, riderId: String) {
        assigningId = pabiliId
        viewModelScope.launch {
            repo.assignPabili(pabiliId, riderId)
                .onSuccess {
                    message = UserMessage("Rider assigned to ${it.requestNumber}.")
                    refreshSilently()
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            assigningId = null
        }
    }
}

@Composable
private fun DispatchPabiliScreen(onNotifications: () -> Unit) {
    val vm = appViewModel { DispatchPabiliViewModel(it.dispatchRepository) }
    LiveRefresh(pollMillis = 12_000, onRefresh = vm::refreshSilently)
    var pickingFor by remember { mutableStateOf<PabiliOrderDto?>(null) }

    KScreen(
        title = "Pabili dispatch",
        subtitle = "Buy-for-Me requests from unpartnered stores",
        onNotifications = onNotifications,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            if (data.requests.isEmpty()) {
                EmptyState(
                    Icons.Filled.ShoppingBag,
                    "No active Pabili requests",
                    "Customer Buy-for-Me requests will appear here for rider assignment.",
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    items(data.requests, key = { it.id }) { req ->
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${req.requestNumber} · ${req.storeName}", style = MaterialTheme.typography.titleMedium)
                                    req.storeLocation?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Pill(req.status.replace('_', ' '), StatusPalette.pending)
                            }
                            Spacer(Modifier.height(Spacing.xs))
                            Text(req.itemsText, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                "Budget: ${formatPeso(req.estimatedBudgetCentavos)} · Fee: ${formatPeso(req.serviceFeeCentavos)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Deliver to: ${req.delivery.addressLine} (${req.delivery.contactName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            req.rider?.fullName?.let {
                                Spacer(Modifier.height(4.dp))
                                Text("Assigned rider: $it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            if (req.status == "PENDING_DISPATCH" || req.status == "RIDER_ASSIGNED") {
                                Spacer(Modifier.height(Spacing.sm))
                                PrimaryButton(
                                    text = if (req.rider == null) "Assign rider" else "Reassign rider",
                                    onClick = { pickingFor = req },
                                    loading = vm.assigningId == req.id,
                                )
                            }
                        }
                    }
                }
            }

            pickingFor?.let { target ->
                val available = data.riders.filter { it.availability == "AVAILABLE" }
                AlertDialog(
                    onDismissRequest = { pickingFor = null },
                    title = { Text("Assign rider to ${target.requestNumber}") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            if (available.isEmpty()) {
                                Text("No riders are currently marked Available. You can still pick from all riders below.", style = MaterialTheme.typography.bodySmall)
                            }
                            (if (available.isNotEmpty()) available else data.riders).forEach { r ->
                                SecondaryButton("${r.fullName} (${r.availability})", onClick = {
                                    pickingFor = null
                                    vm.assign(target.id, r.id)
                                })
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { pickingFor = null }) { Text("Cancel") } },
                )
            }
        }
    }
}
