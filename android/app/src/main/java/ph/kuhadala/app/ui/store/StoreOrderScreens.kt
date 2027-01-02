package ph.kuhadala.app.ui.store

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatRelative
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
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.BottomActionBar
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.RiderInfoCard
import ph.kuhadala.app.ui.components.SecondaryButton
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

    KScreen(
        title = storeName ?: "Dashboard",
        header = {
            StoreScreenHeader(
                eyebrow = "KUHADALA  /  MERCHANT",
                title = storeName ?: "Dashboard",
                onNotifications = onNotifications,
            )
        },
        containerColor = StoreColors.CanvasBg,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { home ->
            val d = home.dashboard
            val a = d.activeByStatus
            val newCount = a["PENDING_STORE_CONFIRMATION"] ?: 0
            val preparingCount = a["PREPARING"] ?: 0
            val readyCount = a["READY_FOR_PICKUP"] ?: 0
            val riderCount = (a["RIDER_ASSIGNED"] ?: 0) + (a["ON_THE_WAY"] ?: 0)

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StoreStatusBanner(
                    isOpen = d.store.isOpen,
                    enabled = !vm.togglingOpen,
                    onToggle = vm::setOpen,
                )

                if (!d.store.isParticipating) {
                    InfoBanner("Your store is currently not listed in Kuhadala. Contact the Kuhadala team.", Icons.Filled.Info)
                }

                // Highlighted "Needs your confirmation" dark hero card
                val firstPending = home.pending.firstOrNull()
                if (firstPending != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = StoreColors.HeroDark,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "NEEDS YOUR CONFIRMATION",
                                    color = StoreColors.HeroMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.15.sp,
                                )
                                StorePill(
                                    text = "${home.pending.size} New",
                                    containerColor = StoreColors.BrandTint,
                                    contentColor = StoreColors.BrandOnTint,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = firstPending.orderNumber,
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val itemsLabel = if (firstPending.itemCount == 1) "1 item" else "${firstPending.itemCount} items"
                                    Text(
                                        text = "${firstPending.customerName} · $itemsLabel",
                                        color = StoreColors.HeroMuted,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = formatPeso(firstPending.totalCentavos),
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = formatRelative(firstPending.createdAt),
                                        color = StoreColors.HeroMuted,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable { onOpenOrder(firstPending.id) },
                                shape = RoundedCornerShape(13.dp),
                                color = Color.White,
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 13.dp, horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = StoreColors.Brand,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Review order",
                                        color = StoreColors.HeroDark,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Active orders 4-column segmented strip
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StoreSectionTitle("Active orders")
                    StoreCard(padding = 8.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            DashboardOrderCounter(
                                count = newCount,
                                label = "New",
                                highlighted = newCount > 0,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenOrders,
                            )
                            DashboardOrderCounter(
                                count = preparingCount,
                                label = "Preparing",
                                highlighted = false,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenOrders,
                            )
                            DashboardOrderCounter(
                                count = readyCount,
                                label = "Ready",
                                highlighted = false,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenOrders,
                            )
                            DashboardOrderCounter(
                                count = riderCount,
                                label = "With rider",
                                highlighted = false,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenOrders,
                            )
                        }
                    }
                }

                // Sales & payouts section
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StoreSectionTitle("Sales & payouts")

                    StoreCard(padding = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "TODAY · NET PAYOUT",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.0.sp,
                                )
                                Text(
                                    text = formatPeso(d.today.netSalesCentavos),
                                    color = StoreColors.InkPrimary,
                                    fontSize = 26.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.6).sp,
                                )
                                Text(
                                    text = "${formatPeso(d.today.deliveredSalesCentavos)} gross − ${formatPeso(d.today.commissionCentavos)} commission",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "${d.today.deliveredCount} delivered",
                                    color = StoreColors.InkPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${d.today.declinedCount} declined",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }

                    home.sales?.let { s ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StoreCard(modifier = Modifier.weight(1f), padding = 14.dp, contentSpacing = 3.dp) {
                                Text(
                                    text = "LAST 7 DAYS",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp,
                                )
                                Text(
                                    text = formatPeso(s.week.netPayoutCentavos),
                                    color = StoreColors.Brand,
                                    fontSize = 20.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                )
                                Text(
                                    text = "${s.week.orderCount} ${if (s.week.orderCount == 1) "order" else "orders"} · ${formatPeso(s.week.grossCentavos)} gross",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                            StoreCard(modifier = Modifier.weight(1f), padding = 14.dp, contentSpacing = 3.dp) {
                                Text(
                                    text = "ALL TIME",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp,
                                )
                                Text(
                                    text = formatPeso(s.allTime.netPayoutCentavos),
                                    color = StoreColors.InkPrimary,
                                    fontSize = 20.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                )
                                Text(
                                    text = "${s.allTime.orderCount} ${if (s.allTime.orderCount == 1) "order" else "orders"} · ${formatPeso(s.allTime.commissionCentavos)} comm.",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardOrderCounter(
    count: Int,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) StoreColors.BrandTint else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = count.toString(),
            color = if (highlighted) StoreColors.BrandOnTint else StoreColors.InkPrimary,
            fontSize = 21.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = if (highlighted) StoreColors.BrandOnTint else StoreColors.InkSecondary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

    KScreen(
        title = "Orders",
        header = {
            StoreScreenHeader(
                eyebrow = "KUHADALA  /  MERCHANT",
                title = "Orders",
                onNotifications = onNotifications,
            )
        },
        containerColor = StoreColors.CanvasBg,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { orders ->
            val active = orders.filter { OrderStatus.from(it.status)?.isFinal == false }.sortedBy { it.createdAt }
            val past = orders.filter { OrderStatus.from(it.status)?.isFinal != false }
            val shown = if (history) past else active.filter { it.status in filter.statuses }
            val sectionTitle = when {
                history -> "Order history"
                filter == StoreFilter.NEW || (filter == StoreFilter.ALL_ACTIVE && shown.all { it.status == "PENDING_STORE_CONFIRMATION" } && shown.isNotEmpty()) ->
                    "Needs confirmation"
                else -> "Active orders"
            }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    PillTabs(
                        listOf("Active (${active.size})", "History"),
                        selected = if (history) 1 else 0,
                        onSelect = { history = it == 1 },
                    )
                }
                if (!history) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StoreFilter.entries.toList()) { f ->
                                val count = active.count { it.status in f.statuses }
                                val selected = filter == f
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { filter = f },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) StoreColors.BrandTint else StoreColors.CardBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) StoreColors.Brand.copy(alpha = 0.35f) else StoreColors.Border,
                                    ),
                                ) {
                                    Text(
                                        text = "${f.label} ($count)",
                                        color = if (selected) StoreColors.BrandOnTint else StoreColors.InkSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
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
                } else {
                    item { StoreSectionTitle(sectionTitle) }
                    items(shown, key = { it.id }) { order ->
                        StoreOrderActionCard(order = order, onClick = { onOpenOrder(order.id) })
                    }
                    if (!history && shown.any { it.status == "PENDING_STORE_CONFIRMATION" }) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = StoreColors.BrandTint.copy(alpha = 0.65f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = StoreColors.BrandOnTint,
                                        modifier = Modifier.padding(top = 1.dp).size(18.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "New orders stay here until reviewed.",
                                            color = StoreColors.InkPrimary,
                                            fontSize = 13.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "Open an order to check the details before confirming.",
                                            color = StoreColors.InkSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreOrderActionCard(
    order: OrderSummaryDto,
    onClick: () -> Unit,
) {
    val status = OrderStatus.from(order.status)
    val isPending = order.status == "PENDING_STORE_CONFIRMATION"
    val statusColors = when (order.status) {
        "PENDING_STORE_CONFIRMATION" -> StoreColors.BrandTint to StoreColors.BrandOnTint
        "PREPARING" -> StatusPalette.preparing.container to StatusPalette.preparing.content
        "READY_FOR_PICKUP" -> StatusPalette.ready.container to StatusPalette.ready.content
        "RIDER_ASSIGNED", "ON_THE_WAY" -> StatusPalette.assigned.container to StatusPalette.assigned.content
        "DELIVERED" -> StoreColors.OpenBg to StoreColors.OpenInk
        else -> StatusPalette.declined.container to StatusPalette.declined.content
    }
    val itemsLabel = if (order.itemCount == 1) "1 item" else "${order.itemCount} items"

    StoreCard(padding = 16.dp, contentSpacing = 12.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = order.orderNumber,
                    color = StoreColors.InkPrimary,
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${order.customerName} · $itemsLabel",
                    color = StoreColors.InkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = formatPeso(order.totalCentavos),
                color = StoreColors.InkPrimary,
                fontSize = 18.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StorePill(
                text = status?.label ?: order.status,
                containerColor = statusColors.first,
                contentColor = statusColors.second,
                icon = if (isPending) Icons.Outlined.Schedule else null,
            )
            Text(
                text = formatRelative(order.createdAt),
                color = StoreColors.InkSecondary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            )
        }

        if (isPending || status?.isFinal == false) {
            HorizontalDivider(color = StoreColors.Border, thickness = 1.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(onClick = onClick),
                shape = RoundedCornerShape(13.dp),
                color = StoreColors.Brand,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isPending) "Review order" else "Open order",
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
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

