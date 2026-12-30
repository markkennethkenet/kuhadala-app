package ph.kuhadala.app.ui.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import ph.kuhadala.app.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RoomService
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import ph.kuhadala.app.data.local.CartItem
import ph.kuhadala.app.ui.components.ProductImage
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatTimestamp
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.AppConfigDto
import ph.kuhadala.app.data.remote.CustomerProfileDto
import ph.kuhadala.app.data.remote.CustomerProfileUpdate
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.ServiceAreaDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.BottomActionBar
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.DangerButton
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.OrderSummaryCard
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.RiderInfoCard
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.components.StoreInfoCard
import ph.kuhadala.app.ui.theme.Canvas
import ph.kuhadala.app.ui.theme.Dahon
import ph.kuhadala.app.ui.theme.DahonDeep
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.DeliveredGreen
import ph.kuhadala.app.ui.theme.ForestGreen
import ph.kuhadala.app.ui.theme.Ink
import ph.kuhadala.app.ui.theme.InkMuted
import ph.kuhadala.app.ui.theme.Line
import ph.kuhadala.app.ui.theme.ManggaDeep
import ph.kuhadala.app.ui.theme.ManggaTint
import ph.kuhadala.app.ui.theme.Paper
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette
import ph.kuhadala.app.ui.theme.SuccessInk
import ph.kuhadala.app.ui.theme.SuccessTint

// ---------------------------------------------------------------------------
// Order list
// ---------------------------------------------------------------------------

class CustomerOrdersViewModel(repo: CustomerRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.orders("all") })

@Composable
fun CustomerOrdersScreen(onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { CustomerOrdersViewModel(it.customerRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { orders ->
        val active = orders.filter { OrderStatus.from(it.status)?.isFinal == false }
        val past = orders.filter { OrderStatus.from(it.status)?.isFinal != false }
        val shown = if (tab == 0) active else past

        Column(Modifier.fillMaxSize().background(Canvas)) {
            // Soft-orange tinted header with large "My orders", circular bell, and pill tabs (Matches Figma)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DahonTint)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "My orders",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        color = Ink,
                    )
                    Surface(
                        shape = CircleShape,
                        color = Paper,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(44.dp),
                    ) {
                        IconButton(onClick = onNotifications) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = "Notifications",
                                tint = Ink,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Segmented Pill Tab Bar with count pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0xFFF6E2D3))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OrdersTabPill(
                        label = "Active",
                        count = active.size,
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        modifier = Modifier.weight(1f),
                    )
                    OrdersTabPill(
                        label = "Past",
                        count = past.size,
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Order List Body
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "orders-heading") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (tab == 0) "Active orders" else "Order history",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                        )
                        Text(
                            "Newest first",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkMuted,
                        )
                    }
                }

                if (shown.isEmpty()) {
                    item(key = "orders-empty") {
                        EmptyState(
                            Icons.AutoMirrored.Filled.ReceiptLong,
                            if (tab == 0) "No active orders" else "No past orders",
                            if (tab == 0) "Orders you place will be tracked here." else "Delivered and cancelled orders appear here.",
                        )
                    }
                }

                items(shown, key = { it.id }) { order ->
                    CustomerOrderCard(order = order, onClick = { onOpenOrder(order.id) })
                }
            }
        }
    }
}

@Composable
private fun OrdersTabPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Paper else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Dahon else InkMuted,
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) DahonTint else Color(0xFFECD3C0),
            ) {
                Text(
                    count.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Dahon else InkMuted,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun CustomerOrderCard(
    order: OrderSummaryDto,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(17.dp),
        color = Paper,
        border = BorderStroke(1.dp, Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DahonTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.RoomService,
                        contentDescription = null,
                        tint = Dahon,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        order.storeName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val itemLabel = if (order.itemCount == 1) "1 item" else "${order.itemCount} items"
                    Text(
                        "$itemLabel · ${order.orderNumber}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        formatPeso(order.totalCentavos),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = InkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(color = Line, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val (badgeBg, badgeFg, badgeIcon) = when (order.status) {
                    "DELIVERED" -> Triple(SuccessTint, SuccessInk, Icons.Outlined.CheckCircle)
                    "DECLINED", "FAILED_DELIVERY" -> Triple(Color(0xFFFDEBED), Color(0xFF97293C), Icons.Outlined.RemoveCircleOutline)
                    "CANCELLED" -> Triple(Color(0xFFF0EDF1), Color(0xFF544957), Icons.Outlined.Cancel)
                    else -> Triple(ManggaTint, ManggaDeep, Icons.Outlined.Schedule)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = badgeBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            badgeIcon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            order.statusLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                        )
                    }
                }
                Text(
                    formatTimestamp(order.createdAt),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkMuted,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Order detail (tracking)
// ---------------------------------------------------------------------------

class CustomerOrderViewModel(private val orderId: String, private val repo: CustomerRepository) :
    LoadViewModel<OrderDetailDto>({ repo.order(orderId) }) {
    fun cancel(reason: String?) = runAction("cancel", "Order cancelled.", { repo.cancelOrder(orderId, reason) })
    fun submitReview(rating: Int, comment: String?) =
        runAction("review", "Thanks for rating this store!", { repo.reviewOrder(orderId, rating, comment) })
}

@Composable
fun CustomerOrderDetailScreen(orderId: String, onBack: () -> Unit, onOpenCart: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val vm = appViewModel(key = orderId) { CustomerOrderViewModel(orderId, it.customerRepository) }
    val orderData = (vm.state as? UiState.Success)?.data
    val isActive = orderData?.let { OrderStatus.from(it.status)?.isFinal == false } ?: true
    LiveRefresh(pollMillis = if (isActive) 10_000 else null, onRefresh = vm::refreshSilently)
    var showCancel by remember { mutableStateOf(false) }

    KScreen(
        title = "Order details",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            if (orderData?.status == "PENDING_STORE_CONFIRMATION") {
                BottomActionBar {
                    DangerButton(
                        "Cancel order",
                        onClick = { showCancel = true },
                        icon = Icons.Filled.Cancel,
                        loading = vm.busyAction == "cancel",
                    )
                }
            } else if (orderData != null && orderData.status in setOf("DELIVERED", "CANCELLED") && orderData.items.isNotEmpty()) {
                BottomActionBar {
                    PrimaryButton(
                        "Order again",
                        onClick = {
                            container.cartStore.clear()
                            orderData.items.forEach { item ->
                                container.cartStore.add(
                                    storeId = orderData.store.id,
                                    storeName = orderData.store.name,
                                    item = CartItem(
                                        productId = item.productId,
                                        name = item.productName,
                                        unitPriceCentavos = item.unitPriceCentavos,
                                        quantity = item.quantity,
                                    ),
                                    replaceOtherStore = true,
                                )
                            }
                            onOpenCart()
                        },
                        icon = Icons.Filled.Refresh,
                    )
                }
            }
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { order ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (order.status == "DELIVERED") {
                    OrderDeliveredBanner(storeName = order.store.name)
                }
                OrderHeader(order, OrderViewer.CUSTOMER)
                if (order.payment.method == "GCASH") {
                    val context = LocalContext.current
                    if (order.payment.status == "PENDING" && !order.payment.checkoutUrl.isNullOrBlank()) {
                        PrimaryButton("Pay now with GCash", onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(order.payment.checkoutUrl))) }
                        }, icon = Icons.Filled.AccountBalanceWallet)
                    } else if (order.payment.status == "PENDING") {
                        InfoBanner(
                            "GCash payment pending verification" + (order.payment.referenceNumber?.let { " (Ref: $it)" } ?: ""),
                            Icons.Filled.AccountBalanceWallet,
                        )
                    } else if (order.payment.status == "COLLECTED") {
                        InfoBanner(
                            "Paid via GCash — no cash needed on delivery.",
                            Icons.Filled.AccountBalanceWallet,
                            containerColor = StatusPalette.delivered.container,
                            contentColor = StatusPalette.delivered.content,
                        )
                    }
                }
                order.cancelReason?.let {
                    InfoBanner("Cancelled: $it", Icons.Filled.Cancel)
                }
                order.failureReason?.let {
                    InfoBanner(
                        "Delivery failed: $it",
                        Icons.Filled.ErrorOutline,
                        containerColor = StatusPalette.declined.container,
                        contentColor = StatusPalette.declined.content,
                    )
                }
                RiderInfoCard(order)
                order.quickStopNote?.takeIf { it.isNotBlank() }?.let { note ->
                    InfoBanner(
                        "Hapit / Quick Stop (+${formatPeso(order.quickStopFeeCentavos)}): $note",
                        Icons.Filled.LocalOffer,
                    )
                }
                if (order.isGift) {
                    SectionCard(title = "Padala sa Balay (Gift)") {
                        order.giftSenderName?.let { Text("From: $it", style = MaterialTheme.typography.titleSmall) }
                        order.giftMessage?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.height(4.dp))
                            Text("\"$it\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (order.status == "DELIVERED") {
                    OrderRatingCard(
                        existing = order.review,
                        submitting = vm.busyAction == "review",
                        onSubmit = { stars, note -> vm.submitReview(stars, note) },
                    )
                }
                order.deliveryProofImageUrl?.takeIf { it.isNotBlank() }?.let { proofUrl ->
                    SectionCard(title = "Delivery proof photo") {
                        ProductImage(
                            path = proofUrl,
                            contentDescription = "Delivery proof",
                            size = 200.dp,
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp)),
                        )
                    }
                }
                OrderItemsCard(order)
                StoreInfoCard(order)
                DeliveryInfoCard(order, showCustomerContact = true)
                StatusTimeline(order)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (showCancel) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text("Cancel this order?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("You can cancel before the store accepts your order.")
                    KTextField(reason, { reason = it.take(300) }, "Reason (optional)", supportingText = "e.g. Changed my mind")
                }
            },
            confirmButton = {
                TextButton(onClick = { showCancel = false; vm.cancel(reason.trim().ifEmpty { null }) }) { Text("Cancel order") }
            },
            dismissButton = { TextButton(onClick = { showCancel = false }) { Text("Keep order") } },
        )
    }
}

// ---------------------------------------------------------------------------
// Profile
// ---------------------------------------------------------------------------

data class ProfileData(val profile: CustomerProfileDto, val areas: List<ServiceAreaDto>)

class CustomerProfileViewModel(private val repo: CustomerRepository) : LoadViewModel<ProfileData>({
    repo.profile().mapCatching { ProfileData(it, repo.serviceAreas().getOrThrow()) }
}) {
    var fullName by mutableStateOf("")
    var phone by mutableStateOf("")
    var area by mutableStateOf<ServiceAreaDto?>(null)
    var addressLine by mutableStateOf("")
    var landmark by mutableStateOf("")
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var saving by mutableStateOf(false)
        private set
    private var filledFor: String? = null

    fun fillFrom(data: ProfileData) {
        if (filledFor == data.profile.id) return
        filledFor = data.profile.id
        fullName = data.profile.fullName
        phone = data.profile.phone.orEmpty()
        area = data.areas.find { it.id == data.profile.defaultServiceAreaId }
        addressLine = data.profile.defaultAddressLine.orEmpty()
        landmark = data.profile.defaultLandmark.orEmpty()
    }

    fun save(onSaved: () -> Unit) {
        errors = buildMap {
            if (fullName.isBlank()) put("fullName", "Enter your name")
            if (!isValidPhMobile(phone)) put("phone", "Enter a mobile number like 09171234567")
        }
        if (errors.isNotEmpty() || saving) return
        saving = true
        viewModelScope.launch {
            repo.updateProfile(
                CustomerProfileUpdate(fullName.trim(), phone.trim(), area?.id, addressLine.trim().ifEmpty { null }, landmark.trim().ifEmpty { null }),
            ).onSuccess {
                message = UserMessage("Profile saved")
                onSaved()
            }.onFailure { message = UserMessage(it.userMessage, isError = true) }
            saving = false
        }
    }
}

@Composable
fun CustomerProfileScreen(
    onOpenOrders: () -> Unit,
    onOpenPabili: () -> Unit,
    onNotifications: () -> Unit,
) {
    val container = LocalAppContainer.current
    val auth = container.authRepository
    val vm = appViewModel { CustomerProfileViewModel(it.customerRepository) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var config by remember { mutableStateOf<AppConfigDto?>(null) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        auth.appConfig().onSuccess { config = it }
    }

    KScreen(
        title = "Profile",
        onNotifications = onNotifications,
        message = vm.message,
        onMessageShown = { vm.message = null },
        containerColor = Color.White,
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            LaunchedEffect(data) { vm.fillFrom(data) }
            val firstName = data.profile.fullName.trim().split(" ").firstOrNull().orEmpty().ifEmpty { "Friend" }
            val dividerColor = Color(0xFFF3ECE6)
            val iconTileBg = DahonTint

            Column(
                Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Personal details card (Figma 2:22 — Hi, <FirstName>! + white "Edit profile" pill + email)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = iconTileBg,
                    border = BorderStroke(1.dp, Color(0xFFFAD8C2)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Hi, $firstName!",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Surface(
                                onClick = { showEditProfile = true },
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                            ) {
                                Text(
                                    "Edit profile",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        Text(
                            data.profile.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 2. Highlighted Membership / Kuhadala Suki banner (Figma 2:28)
                Surface(
                    onClick = onOpenPabili,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 13.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DahonDeep),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Kuhadala Suki",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                if (data.profile.sukiFreeDeliveryReady) {
                                    "Free delivery unlocked on your next order!"
                                } else {
                                    "${data.profile.sukiStamps}/5 stamps · Free delivery on your 6th order"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // 3. Section: Your activity (Figma 2:37)
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "Your activity",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "Orders",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = onOpenOrders,
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.ShoppingBag,
                        title = "Pabili / Pasabuy",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = onOpenPabili,
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.LocalOffer,
                        title = "Suki vouchers (${data.profile.sukiStamps}/5)",
                        tileBg = iconTileBg,
                        showDivider = false,
                        dividerColor = dividerColor,
                        onClick = {
                            vm.message = UserMessage(
                                if (data.profile.sukiFreeDeliveryReady) {
                                    "Your free Suki delivery will apply automatically at checkout!"
                                } else {
                                    "Complete ${5 - data.profile.sukiStamps} more order(s) to unlock a FREE delivery!"
                                },
                            )
                        },
                    )
                }

                // 4. Section: Account & support (Figma 2:61)
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "Account & support",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.LocationOn,
                        title = "Saved addresses",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = { showEditProfile = true },
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.AddBusiness,
                        title = "Become a partner (0% promo)",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = {
                            val url = BuildConfig.API_BASE_URL.trimEnd('/') + "/partner"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.Tune,
                        title = "Settings & password",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = { showChangePassword = true },
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = "Help centre",
                        tileBg = iconTileBg,
                        showDivider = true,
                        dividerColor = dividerColor,
                        onClick = { showHelp = true },
                    )
                    FigmaProfileMenuRow(
                        icon = Icons.Filled.Description,
                        title = "Terms & privacy",
                        tileBg = iconTileBg,
                        showDivider = false,
                        dividerColor = dividerColor,
                        onClick = { showTerms = true },
                    )
                }

                Spacer(Modifier.height(4.dp))

                // 5. Outlined brand Log Out button
                SecondaryButton(
                    "Log Out",
                    onClick = { confirmLogout = true },
                    contentColor = MaterialTheme.colorScheme.primary,
                )

                Column(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.kuhadala_logo),
                            contentDescription = "Kuhadala",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)),
                        )
                        Text(
                            "Kuhadala",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pick up & bring along · Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(Spacing.md))
            }

            // Edit profile & address dialog
            if (showEditProfile) {
                AlertDialog(
                    onDismissRequest = { if (!vm.saving) showEditProfile = false },
                    title = { Text("Profile & delivery address") },
                    text = {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            KTextField(vm.fullName, { vm.fullName = it }, "Full name", error = vm.errors["fullName"])
                            KTextField(vm.phone, { vm.phone = it }, "Mobile number", keyboardType = KeyboardType.Phone, error = vm.errors["phone"])
                            SelectField("Barangay", data.areas, vm.area, { "${it.barangay}, ${it.municipality}" }, { vm.area = it })
                            KTextField(vm.addressLine, { vm.addressLine = it }, "Street / purok / house no.")
                            KTextField(vm.landmark, { vm.landmark = it }, "Landmark")
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !vm.saving, onClick = {
                            vm.save {
                                showEditProfile = false
                                scope.launch { auth.refreshSession() }
                            }
                        }) { Text(if (vm.saving) "Saving…" else "Save") }
                    },
                    dismissButton = {
                        TextButton(enabled = !vm.saving, onClick = { showEditProfile = false }) { Text("Cancel") }
                    },
                )
            }
        }
    }

    if (showChangePassword) {
        var current by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) showChangePassword = false },
            title = { Text("Change password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    KTextField(current, { current = it }, "Current password", isPassword = true)
                    KTextField(next, { next = it }, "New password", isPassword = true, supportingText = "At least 8 characters with letters and numbers")
                    KTextField(confirm, { confirm = it }, "Confirm new password", isPassword = true)
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    err = when {
                        next.length < 8 || !next.any(Char::isLetter) || !next.any(Char::isDigit) -> "Use at least 8 characters with letters and numbers"
                        next != confirm -> "Passwords do not match"
                        else -> null
                    }
                    if (err == null) {
                        busy = true
                        scope.launch {
                            auth.changePassword(current, next)
                                .onSuccess {
                                    showChangePassword = false
                                    vm.message = UserMessage("Password changed")
                                }
                                .onFailure { err = it.userMessage }
                            busy = false
                        }
                    }
                }) { Text(if (busy) "Saving…" else "Save") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { showChangePassword = false }) { Text("Cancel") } },
        )
    }

    if (showHelp) {
        val phone = config?.supportPhone
        val fb = config?.supportFacebookUrl
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Kuhadala help & support") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Need help with an order, cancellation, GCash verification, or your account? Reach out to our local Monkayo team.")
                    if (!phone.isNullOrBlank()) {
                        SecondaryButton("Call $phone", {
                            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
                        }, icon = Icons.Filled.Phone)
                    }
                    if (!fb.isNullOrBlank()) {
                        SecondaryButton("Message on Facebook", {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fb))) }
                        }, icon = Icons.Filled.Forum)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Close") } },
        )
    }

    if (showTerms) {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text("Terms & privacy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        "• Orders can be cancelled in the app before the store accepts.\n" +
                            "• Cash on Delivery orders require being reachable at your mobile number; repeated no-shows may pause COD access.\n" +
                            "• Your name, mobile number, and delivery address are used only to fulfill your deliveries in Monkayo, Davao de Oro.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl/terms"))) }
                        }) { Text("Full Terms") }
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl/privacy"))) }
                        }) { Text("Privacy Policy") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTerms = false }) { Text("Got it") } },
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Log out?",
            message = "You will stop receiving order notifications on this phone until you log in again.",
            confirmLabel = "Log out",
            destructive = true,
            onConfirm = {
                confirmLogout = false
                scope.launch { auth.logout() }
            },
            onDismiss = { confirmLogout = false },
        )
    }
}

@Composable
private fun ProfileQuickTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(82.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxSize().padding(Spacing.sm),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ProfileMenuGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (badge != null) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) {
                Text(badge, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FigmaProfileMenuRow(
    icon: ImageVector,
    title: String,
    tileBg: Color,
    showDivider: Boolean,
    dividerColor: Color,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(33.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tileBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
        }
    }
}

@Composable
private fun OrderDeliveredBanner(storeName: String) {
    SectionCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val dots = listOf(
                        Triple(0.14f, 0.18f, Color(0xFFF2651A)),
                        Triple(0.86f, 0.20f, Color(0xFF2EA44F)),
                        Triple(0.10f, 0.72f, Color(0xFFFFAA00)),
                        Triple(0.90f, 0.70f, Color(0xFF29B6F6)),
                        Triple(0.32f, 0.06f, Color(0xFFEC407A)),
                        Triple(0.74f, 0.88f, Color(0xFFFFAA00)),
                    )
                    dots.forEach { (fx, fy, c) ->
                        drawCircle(color = c, radius = 5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width * fx, size.height * fy))
                    }
                }
                Box(
                    Modifier.size(62.dp).background(DeliveredGreen, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Delivered", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text("Order Delivered!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Enjoy your meal from $storeName!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OrderRatingCard(
    existing: ph.kuhadala.app.data.remote.OrderReviewDto?,
    submitting: Boolean,
    onSubmit: (Int, String?) -> Unit,
) {
    if (existing != null) {
        SectionCard(title = "Your rating") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { i ->
                    Icon(
                        if (i <= existing.rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = null,
                        tint = Color(0xFFFFAA00),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text("${existing.rating}/5", style = MaterialTheme.typography.titleSmall)
            }
            existing.comment?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    var stars by remember { mutableStateOf(5) }
    var comment by remember { mutableStateOf("") }
    SectionCard(title = "Rate this store") {
        Text(
            "How was your order? Your rating helps local stores in Monkayo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            (1..5).forEach { i ->
                IconButton(onClick = { stars = i }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (i <= stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "$i stars",
                        tint = Color(0xFFFFAA00),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        KTextField(
            value = comment,
            onValueChange = { comment = it.take(300) },
            label = "Short comment (optional)",
            supportingText = "e.g. Fast delivery and delicious ulam!",
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton(
            text = "Submit $stars-star rating",
            onClick = { onSubmit(stars, comment.trim().ifBlank { null }) },
            loading = submitting,
            icon = Icons.Filled.Star,
        )
    }
}

@Composable
private fun SukiStampCard(stamps: Int, freeReady: Boolean) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Kuhadala Suki Card",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${stamps.coerceIn(0, 5)}/5",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                if (freeReady) "Reward unlocked! Your next delivery is FREE — applied automatically at checkout."
                else "Complete ${5 - stamps.coerceIn(0, 5)} more ${if (5 - stamps == 1) "order" else "orders"} to unlock FREE delivery!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                (1..5).forEach { i ->
                    val earned = i <= stamps
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (earned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (earned) {
                            Icon(Icons.Filled.Check, contentDescription = "Stamp $i", tint = Color.White, modifier = Modifier.size(22.dp))
                        } else {
                            Text("$i", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
