package ph.kuhadala.app.ui.rider

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatTimestamp
import ph.kuhadala.app.core.parsePesoToCentavos
import ph.kuhadala.app.data.remote.AppConfigDto
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.PabiliOrderDto
import ph.kuhadala.app.data.remote.RiderEarningsDto
import ph.kuhadala.app.data.remote.RiderProfileDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.RiderRepository
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.ui.account.ChangePasswordDialog
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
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
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Map
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.RemoteImage
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.StatTile
import ph.kuhadala.app.ui.components.StatusChip
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.components.StoreInfoCard
import ph.kuhadala.app.ui.navigation.NotificationsRoute
import ph.kuhadala.app.ui.navigation.RiderActiveRoute
import ph.kuhadala.app.ui.navigation.RiderDeliveryRoute
import ph.kuhadala.app.ui.navigation.RiderEarningsRoute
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
            ShellTab(RiderEarningsRoute, "Earnings", Icons.Filled.AccountBalanceWallet),
            ShellTab(RiderHistoryRoute, "History", Icons.Filled.History),
            ShellTab(RiderProfileRoute, "Profile", Icons.Filled.Person),
        ),
        startDestination = RiderActiveRoute,
        openNotifications = openNotifications,
        onNotificationsOpened = onNotificationsOpened,
    ) {
        composable<RiderActiveRoute> { RiderActiveScreen(onOpen = openDelivery, onNotifications = toNotifications) }
        composable<RiderEarningsRoute> { RiderEarningsScreen(onNotifications = toNotifications) }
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

data class RiderHome(
    val profile: RiderProfileDto,
    val deliveries: List<OrderSummaryDto>,
    val pabili: List<PabiliOrderDto> = emptyList(),
    val openJobs: List<OrderSummaryDto> = emptyList(),
    val openPabili: List<PabiliOrderDto> = emptyList(),
)

class RiderActiveViewModel(private val repo: RiderRepository) : LoadViewModel<RiderHome>({
    repo.profile().mapCatching {
        RiderHome(
            profile = it,
            deliveries = repo.deliveries("active").getOrThrow(),
            pabili = repo.pabili("active").getOrNull().orEmpty(),
            openJobs = repo.openJobs().getOrNull().orEmpty(),
            openPabili = repo.openPabili().getOrNull().orEmpty(),
        )
    }
}) {
    var togglingDuty by mutableStateOf(false)
        private set
    var claimingId by mutableStateOf<String?>(null)
        private set
    var skippedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun skipJob(id: String) {
        skippedIds = skippedIds + id
    }

    fun claimOrder(id: String, onClaimed: (String) -> Unit) {
        claimingId = id
        viewModelScope.launch {
            repo.claimDelivery(id)
                .onSuccess {
                    message = UserMessage("Delivery accepted! Head to ${it.store.name}.")
                    refreshSilently()
                    onClaimed(id)
                }
                .onFailure {
                    message = UserMessage(it.userMessage, isError = true)
                    refreshSilently()
                }
            claimingId = null
        }
    }

    fun claimPabili(id: String) {
        claimingId = id
        viewModelScope.launch {
            repo.claimPabili(id)
                .onSuccess {
                    message = UserMessage("Pabili ${it.requestNumber} accepted! Head to ${it.storeName}.")
                    refreshSilently()
                }
                .onFailure {
                    message = UserMessage(it.userMessage, isError = true)
                    refreshSilently()
                }
            claimingId = null
        }
    }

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

    fun startBuyingPabili(id: String) {
        viewModelScope.launch {
            repo.startBuyingPabili(id)
                .onSuccess { message = UserMessage("Marked buying at store."); refreshSilently() }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }

    fun releasePabili(id: String, reason: String?) {
        viewModelScope.launch {
            repo.releasePabili(id, reason)
                .onSuccess { message = UserMessage("Pabili passed back to other riders."); refreshSilently() }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }

    fun boughtPabili(id: String, actualCentavos: Int, note: String?) {
        viewModelScope.launch {
            repo.boughtPabili(id, actualCentavos, note)
                .onSuccess { message = UserMessage("Customer notified of receipt total. Head to drop-off!"); refreshSilently() }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }

    fun deliverPabili(id: String) {
        viewModelScope.launch {
            repo.deliverPabili(id)
                .onSuccess { message = UserMessage("Pabili delivered!"); refreshSilently() }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }
}

@Composable
fun RiderActiveScreen(onOpen: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { RiderActiveViewModel(it.riderRepository) }
    LiveRefresh(pollMillis = 10_000, onRefresh = vm::refreshSilently)

    KScreen(
        title = "Deliveries",
        header = { RiderScreenHeader(title = "Deliveries", onNotifications = onNotifications) },
        containerColor = RiderColors.Canvas,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { home ->
            val onDuty = home.profile.availability == "AVAILABLE"
            val openOrders = if (onDuty) home.openJobs.filterNot { it.id in vm.skippedIds } else emptyList()
            val openPabilis = if (onDuty) home.openPabili.filterNot { it.id in vm.skippedIds } else emptyList()
            val totalOpen = openOrders.size + openPabilis.size

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    RiderCard(
                        padding = 14.dp,
                        containerColor = if (onDuty) RiderColors.DutyGreenBg else RiderColors.OffDutyBg,
                        borderColor = if (onDuty) RiderColors.DutyGreenBorder else RiderColors.Border,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(33.dp)
                                    .clip(CircleShape)
                                    .background(if (onDuty) RiderColors.DutyGreenHalo else RiderColors.OffDutyHalo),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (onDuty) RiderColors.DutyGreenDot else RiderColors.InkMuted),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = if (onDuty) "On duty" else "Off duty",
                                    color = if (onDuty) RiderColors.DutyGreenText else RiderColors.Ink,
                                    fontSize = 15.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (onDuty) "You can accept open jobs." else "Turn on to accept open jobs.",
                                    color = if (onDuty) RiderColors.DutyGreenText else RiderColors.InkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            RiderDutySwitch(
                                checked = onDuty,
                                enabled = !vm.togglingDuty,
                                onCheckedChange = vm::setAvailable,
                            )
                        }
                    }
                }

                if (totalOpen > 0) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Open jobs",
                                color = RiderColors.Ink,
                                fontSize = 19.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            RiderPill(text = totalOpen.toString())
                        }
                    }
                    items(openOrders, key = { "open-${it.id}" }) { job ->
                        OpenDeliveryJobCard(
                            job = job,
                            claiming = vm.claimingId == job.id,
                            onDecline = { vm.skipJob(job.id) },
                            onAccept = { vm.claimOrder(job.id, onOpen) },
                        )
                    }
                    items(openPabilis, key = { "open-pabili-${it.id}" }) { p ->
                        OpenPabiliJobCard(
                            pabili = p,
                            claiming = vm.claimingId == p.id,
                            onDecline = { vm.skipJob(p.id) },
                            onAccept = { vm.claimPabili(p.id) },
                        )
                    }
                }

                if (home.deliveries.isNotEmpty() || home.pabili.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Active deliveries",
                                color = RiderColors.Ink,
                                fontSize = 19.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            RiderPill(
                                text = (home.deliveries.size + home.pabili.size).toString(),
                                containerColor = RiderColors.DutyGreenBg,
                                contentColor = RiderColors.DutyGreenText,
                            )
                        }
                    }
                    items(home.pabili, key = { "pabili-${it.id}" }) { p ->
                        RiderPabiliCard(
                            pabili = p,
                            onStartBuying = { vm.startBuyingPabili(p.id) },
                            onBought = { centavos, note -> vm.boughtPabili(p.id, centavos, note) },
                            onDeliver = { vm.deliverPabili(p.id) },
                            onRelease = { reason -> vm.releasePabili(p.id, reason) },
                        )
                    }
                    items(home.deliveries, key = { it.id }) { DeliveryCard(it, onClick = { onOpen(it.id) }) }
                }

                if (home.deliveries.isEmpty() && home.pabili.isEmpty() && totalOpen == 0) {
                    item {
                        EmptyState(
                            Icons.Filled.TwoWheeler,
                            "No deliveries yet",
                            if (onDuty) "When a store marks an order ready or a Pabili comes in, it will appear here for you to accept." else "Go on duty to see and accept open deliveries.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenDeliveryJobCard(
    job: OrderSummaryDto,
    claiming: Boolean,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    val isGcash = job.paymentMethod.equals("GCASH", ignoreCase = true)
    RiderCard(padding = 16.dp, contentSpacing = 15.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "ORDER ${job.orderNumber}",
                    color = RiderColors.InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                )
                Text(
                    text = job.storeName,
                    color = RiderColors.Ink,
                    fontSize = 23.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RiderPill(
                text = if (isGcash) "GCash" else "Cash on delivery",
                containerColor = if (isGcash) RiderColors.DutyGreenBg else RiderColors.BrandTint,
                contentColor = if (isGcash) RiderColors.DutyGreenText else RiderColors.BrandAccent,
            )
        }

        HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.Top,
            ) {
                RiderIconBadge(icon = Icons.Outlined.ShoppingBag)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "PICK UP",
                        color = RiderColors.InkMuted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        text = job.storeName,
                        color = RiderColors.Ink,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.Top,
            ) {
                RiderIconBadge(icon = Icons.Outlined.LocationOn)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "DROP OFF",
                        color = RiderColors.InkMuted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                    )
                    Text(
                        text = job.barangay,
                        color = RiderColors.Ink,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (job.deliveryAddressLine.isNotBlank()) {
                        Text(
                            text = job.deliveryAddressLine,
                            color = RiderColors.InkMuted,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (isGcash) "Prepaid via GCash" else "Cash to collect",
                    color = RiderColors.Ink,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Order total",
                    color = RiderColors.InkMuted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Normal,
                )
            }
            Text(
                text = formatPeso(job.totalCentavos),
                color = RiderColors.Ink,
                fontSize = 25.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp,
                maxLines = 1,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .width(98.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(enabled = !claiming, onClick = onDecline),
                shape = RoundedCornerShape(13.dp),
                color = RiderColors.Card,
                border = BorderStroke(1.dp, RiderColors.Border),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Decline",
                        color = RiderColors.BrandAccent,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(enabled = !claiming, onClick = onAccept),
                shape = RoundedCornerShape(13.dp),
                color = RiderColors.BrandButton,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (claiming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Text(
                        text = "Accept delivery",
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

@Composable
private fun OpenPabiliJobCard(
    pabili: PabiliOrderDto,
    claiming: Boolean,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    RiderCard(padding = 16.dp, contentSpacing = 13.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "PABILI ${pabili.requestNumber}",
                    color = RiderColors.InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
                Text(
                    text = pabili.storeName,
                    color = RiderColors.Ink,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RiderPill(text = pabili.categoryLabel?.takeIf { pabili.category != "OTHER" } ?: "KuhaRun")
        }

        HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)

        Text(
            text = pabili.itemsText,
            color = RiderColors.Ink,
            fontSize = 14.sp,
            lineHeight = 19.sp,
        )
        pabili.substitutionPolicyLabel?.let {
            Text(
                text = "If out of stock: $it",
                color = RiderColors.InkMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        pabili.attachmentImageUrl?.let { imgUrl ->
            RemoteImage(
                path = imgUrl,
                contentDescription = "Customer prescription or item photo",
                modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)),
            ) {}
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.Top,
        ) {
            RiderIconBadge(icon = Icons.Outlined.LocationOn)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "DROP OFF",
                    color = RiderColors.InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
                Text(
                    text = pabili.delivery.barangay,
                    color = RiderColors.Ink,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Budget ${formatPeso(pabili.estimatedBudgetCentavos)} · Fee ${formatPeso(pabili.serviceFeeCentavos)}",
                    color = RiderColors.InkMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .width(98.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(enabled = !claiming, onClick = onDecline),
                shape = RoundedCornerShape(13.dp),
                color = RiderColors.Card,
                border = BorderStroke(1.dp, RiderColors.Border),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Decline",
                        color = RiderColors.BrandAccent,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(enabled = !claiming, onClick = onAccept),
                shape = RoundedCornerShape(13.dp),
                color = RiderColors.BrandButton,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (claiming) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Text(
                        text = "Accept Pabili",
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

@Composable
private fun RiderPabiliCard(
    pabili: PabiliOrderDto,
    onStartBuying: () -> Unit,
    onBought: (Int, String?) -> Unit,
    onDeliver: () -> Unit,
    onRelease: (String?) -> Unit,
) {
    var showBought by remember { mutableStateOf(false) }
    var showPass by remember { mutableStateOf(false) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pabili · ${pabili.requestNumber}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Pill(pabili.statusLabel, StatusPalette.pending)
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "Buy at: ${pabili.storeName}${pabili.storeLocation?.let { " ($it)" } ?: ""}${pabili.categoryLabel?.takeIf { pabili.category != "OTHER" }?.let { " · $it" } ?: ""}",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(pabili.itemsText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        pabili.substitutionPolicyLabel?.let {
            Text("If out of stock: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        pabili.attachmentImageUrl?.let { imgUrl ->
            Spacer(Modifier.height(Spacing.sm))
            Text("Prescription / item photo (show at counter):", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(Spacing.xs))
            RemoteImage(
                path = imgUrl,
                contentDescription = "Prescription or item photo",
                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
            ) {}
        }
        Spacer(Modifier.height(Spacing.xs))
        val context = LocalContext.current
        Text("Deliver to: ${pabili.delivery.contactName} (${pabili.delivery.contactPhone}), ${pabili.delivery.addressLine}, ${pabili.delivery.barangay}", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(Spacing.xs))
        SecondaryButton(
            text = if (pabili.delivery.latitude != null && pabili.delivery.longitude != null) "Navigate to pinned drop-off" else "Open drop-off in Google Maps",
            icon = Icons.Filled.Map,
            onClick = {
                val q = "${pabili.delivery.addressLine}, ${pabili.delivery.barangay}, Monkayo, Davao de Oro"
                openInGoogleMaps(context, q, pabili.delivery.latitude, pabili.delivery.longitude)
            },
        )
        Spacer(Modifier.height(Spacing.sm))
        val amtText = if (pabili.actualItemsCentavos != null) {
            "Collect ${formatPeso(pabili.totalCentavos)} (Receipt ${formatPeso(pabili.actualItemsCentavos)} + ${formatPeso(pabili.serviceFeeCentavos)} fee)"
        } else {
            "Est. budget ${formatPeso(pabili.estimatedBudgetCentavos)} · Fee ${formatPeso(pabili.serviceFeeCentavos)}"
        }
        Text(amtText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Spacing.sm))
        when (pabili.status) {
            "RIDER_ASSIGNED" -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PrimaryButton("At store – start buying", onStartBuying)
                SecondaryButton("Pass to another rider", { showPass = true })
            }
            "BUYING" -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PrimaryButton("Items bought – enter receipt total", { showBought = true })
                SecondaryButton("Pass to another rider", { showPass = true })
            }
            "ON_THE_WAY" -> PrimaryButton("Mark Pabili delivered", onDeliver)
        }
    }
    if (showPass) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPass = false },
            title = { Text("Pass Pabili to another rider?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("This will put ${pabili.requestNumber} back in the open queue so another rider can take it.")
                    KTextField(reason, { reason = it.take(200) }, "Reason (optional)", supportingText = "e.g. Long pharmacy line, motorcycle issue")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPass = false
                    onRelease(reason.trim().ifEmpty { null })
                }) { Text("Pass job") }
            },
            dismissButton = { TextButton(onClick = { showPass = false }) { Text("Keep waiting") } },
        )
    }
    if (showBought) {
        var pesoText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        val centavos = parsePesoToCentavos(pesoText)
        AlertDialog(
            onDismissRequest = { showBought = false },
            title = { Text("Enter receipt amount") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Enter the exact total you paid at ${pabili.storeName}. The customer will be notified of the final cash total.")
                    KTextField(pesoText, { pesoText = it }, "Receipt total (₱) *", prefix = "₱ ", keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    KTextField(note, { note = it.take(300) }, "Note (optional)")
                }
            },
            confirmButton = {
                TextButton(enabled = centavos != null && centavos >= 100, onClick = {
                    showBought = false
                    onBought(centavos!!, note.trim().ifEmpty { null })
                }) { Text("Confirm & on the way") }
            },
            dismissButton = { TextButton(onClick = { showBought = false }) { Text("Cancel") } },
        )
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
        Text("Deliver to ${order.customerName}, ${order.deliveryAddressLine}, ${order.barangay}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    KScreen(
        title = "Delivery history",
        header = { RiderScreenHeader(title = "Delivery history", onNotifications = onNotifications) },
        containerColor = RiderColors.Canvas,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { list ->
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Filled.History, "No completed deliveries yet", "Deliveries you complete will be listed here.")
                }
            } else {
                val collected = list.filter { it.paymentStatus == "COLLECTED" }.sumOf { it.totalCentavos }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RiderStatCard(
                                value = list.size.toString(),
                                label = "Deliveries shown",
                                modifier = Modifier.weight(1f),
                            )
                            RiderStatCard(
                                value = formatPeso(collected),
                                label = "Cash collected",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Completed deliveries",
                                color = RiderColors.Ink,
                                fontSize = 19.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            RiderCard(padding = 0.dp) {
                                list.forEachIndexed { idx, o ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpen(o.id) }
                                            .padding(horizontal = 13.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    ) {
                                        RiderIconBadge(
                                            icon = Icons.Outlined.ShoppingBag,
                                            size = 32.dp,
                                            iconSize = 17.dp,
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = o.orderNumber,
                                                color = RiderColors.Ink,
                                                fontSize = 14.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "${o.storeName} → ${o.barangay}",
                                                color = RiderColors.Ink,
                                                fontSize = 12.sp,
                                                lineHeight = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = formatTimestamp(o.updatedAt),
                                                color = RiderColors.InkMuted,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 1,
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = formatPeso(o.totalCentavos),
                                                color = RiderColors.Ink,
                                                fontSize = 15.sp,
                                                lineHeight = 19.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            val (pillLabel, pillBg, pillFg) = when (o.paymentStatus) {
                                                "COLLECTED" -> Triple("Cash collected", RiderColors.DutyGreenBg, RiderColors.DutyGreenText)
                                                "PENDING" -> Triple("Cash pending", RiderColors.BrandTint, RiderColors.BrandAccent)
                                                else -> Triple("Voided", RiderColors.OffDutyBg, RiderColors.InkMuted)
                                            }
                                            RiderPill(text = pillLabel, containerColor = pillBg, contentColor = pillFg)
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
}

// ---------------------------------------------------------------------------
// Delivery detail and the rider's step-by-step actions
// ---------------------------------------------------------------------------

private enum class RiderStep { ACKNOWLEDGE, PICK_UP, DELIVER, COLLECT, DONE, NONE }

private fun OrderDetailDto.riderStep(): RiderStep = when {
    status == "RIDER_ASSIGNED" && rider?.assignmentStatus == "ASSIGNED" -> RiderStep.ACKNOWLEDGE
    status == "RIDER_ASSIGNED" -> RiderStep.PICK_UP
    status == "ON_THE_WAY" -> RiderStep.DELIVER
    status == "DELIVERED" && payment.method == "COD" && payment.status == "PENDING" -> RiderStep.COLLECT
    status == "DELIVERED" -> RiderStep.DONE
    else -> RiderStep.NONE
}

class RiderDeliveryViewModel(private val orderId: String, private val repo: RiderRepository) :
    LoadViewModel<OrderDetailDto>({ repo.delivery(orderId) }) {
    fun acknowledge() = runAction("ack", "Delivery accepted. Head to the store.", { repo.acknowledge(orderId) })
    fun pickUp() = runAction("pickup", "On the way! The customer was notified.", { repo.pickUp(orderId) })
    fun deliver(note: String?) = runAction("deliver", "Marked as delivered. Now confirm the cash.", { repo.deliver(orderId, note) })
    fun fail(reason: String, calls: Int) = runAction("fail", "Marked as failed delivery. Dispatch was notified.", { repo.failDelivery(orderId, reason, calls) })
    fun collect(amount: Int) = runAction("collect", "Cash collection recorded. Delivery complete!", { repo.collectPayment(orderId, amount) })
    fun uploadProof(jpeg: ByteArray) = runAction("proof", "Delivery proof photo uploaded.", { repo.uploadProofPhoto(orderId, jpeg) })
    var releasing by mutableStateOf(false)
        private set

    fun release(reason: String?, onReleased: () -> Unit) {
        if (busyAction != null || releasing) return
        releasing = true
        viewModelScope.launch {
            repo.releaseDelivery(orderId, reason)
                .onSuccess {
                    message = UserMessage("Order passed back to other riders.")
                    onReleased()
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            releasing = false
        }
    }
}

@Composable
fun RiderDeliveryScreen(orderId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = orderId) { RiderDeliveryViewModel(orderId, it.riderRepository) }
    val finished = (vm.state as? UiState.Success)?.data?.let {
        it.status == "DELIVERED" && it.payment.status != "PENDING" ||
            it.status == "DECLINED_BY_STORE" || it.status == "CANCELLED" || it.status == "FAILED_DELIVERY"
    } ?: false
    LiveRefresh(pollMillis = if (finished) null else 15_000, onRefresh = vm::refreshSilently)
    val order = (vm.state as? UiState.Success)?.data
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val proofPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { ImageCompressor.compress(context, uri) }
                    .onSuccess { bytes -> vm.uploadProof(bytes) }
                    .onFailure { vm.message = UserMessage("Could not read that photo.", isError = true) }
            }
        }
    }
    var confirmPickup by remember { mutableStateOf(false) }
    var showRelease by remember { mutableStateOf(false) }
    var showDeliver by remember { mutableStateOf(false) }
    var showFail by remember { mutableStateOf(false) }
    var confirmCollect by remember { mutableStateOf(false) }

    KScreen(
        title = order?.orderNumber ?: "Delivery",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            val busy = vm.busyAction != null || vm.releasing
            when (order?.riderStep()) {
                RiderStep.ACKNOWLEDGE -> BottomActionBar {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PrimaryButton("Accept delivery", vm::acknowledge, icon = Icons.Filled.ThumbUp, loading = vm.busyAction == "ack", enabled = !busy)
                        SecondaryButton("Pass to another rider", { showRelease = true }, loading = vm.releasing, enabled = !busy)
                    }
                }
                RiderStep.PICK_UP -> BottomActionBar {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PrimaryButton("Picked up – start delivery", { confirmPickup = true }, icon = Icons.Filled.Inventory2, loading = vm.busyAction == "pickup", enabled = !busy)
                        SecondaryButton("Pass to another rider", { showRelease = true }, loading = vm.releasing, enabled = !busy)
                    }
                }
                RiderStep.DELIVER -> BottomActionBar {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PrimaryButton("Mark as delivered", { showDeliver = true }, icon = Icons.Filled.TaskAlt, loading = vm.busyAction == "deliver", enabled = !busy)
                        DangerButton("Delivery failed (no-show / refused)", { showFail = true }, icon = Icons.Filled.ReportProblem, loading = vm.busyAction == "fail", enabled = !busy)
                    }
                }
                RiderStep.COLLECT -> BottomActionBar {
                    PrimaryButton("Confirm ${formatPeso(order.totalCentavos)} received", { confirmCollect = true }, icon = Icons.Filled.Payments, loading = vm.busyAction == "collect", enabled = !busy)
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
                    RiderStep.DELIVER -> InfoBanner(
                        if (o.payment.method == "GCASH") "Deliver to ${o.delivery.contactName}. Paid via GCash — do not collect cash."
                        else "Deliver to ${o.delivery.contactName}. Collect ${formatPeso(o.totalCentavos)} in cash.",
                        Icons.Filled.TwoWheeler,
                    )
                    RiderStep.COLLECT -> InfoBanner("Confirm that you received ${formatPeso(o.totalCentavos)} from the customer.", Icons.Filled.Payments)
                    RiderStep.DONE -> InfoBanner(
                        "Delivered and cash confirmed${o.payment.collectedAt?.let { " at " + formatTimestamp(it) } ?: ""}.",
                        Icons.Filled.CheckCircle,
                        containerColor = StatusPalette.delivered.container,
                        contentColor = StatusPalette.delivered.content,
                    )
                    RiderStep.NONE -> {
                        o.failureReason?.let {
                            InfoBanner(
                                "Delivery failed: $it" + if (o.settlement?.failureCompensated == true) " (Your delivery earning is still covered by Kuhadala.)" else "",
                                Icons.Filled.ErrorOutline,
                                containerColor = StatusPalette.declined.container,
                                contentColor = StatusPalette.declined.content,
                            )
                        }
                    }
                }
                SectionCard(title = if (o.payment.method == "GCASH") "Payment (GCash)" else "Cash on delivery") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (o.payment.method == "GCASH") "Prepaid via GCash — collect ₱0.00" else "Amount to collect",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Money(if (o.payment.method == "GCASH") 0 else o.totalCentavos, style = MaterialTheme.typography.headlineSmall)
                        }
                        PaymentChip(o.payment.status)
                    }
                    o.settlement?.let { s ->
                        Spacer(Modifier.height(Spacing.sm))
                        s.storePayoutCentavos?.let {
                            Text("Pay store at pickup: ${formatPeso(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        s.riderEarningCentavos?.let {
                            Text("Your delivery earning: ${formatPeso(it)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                o.quickStopNote?.takeIf { it.isNotBlank() }?.let { note ->
                    InfoBanner(
                        "Hapit / Quick Stop (+₱10 extra earning!): $note — collect actual item receipt cost from customer on delivery.",
                        Icons.Filled.LocalOffer,
                    )
                }
                if (o.isGift) {
                    SectionCard(title = "Padala sa Balay (Gift order)") {
                        Text(
                            "From ${o.giftSenderName ?: "family"} — prepaid via GCash. Please pass along their message:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        o.giftMessage?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.height(4.dp))
                            Text("\"$it\"", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                StoreInfoCard(o, title = "Pick up from")
                DeliveryInfoCard(o, showCustomerContact = true)
                SecondaryButton(
                    text = if (o.delivery.latitude != null && o.delivery.longitude != null) "Navigate to pinned drop-off" else "Open drop-off in Google Maps",
                    onClick = {
                        val area = o.delivery.serviceArea
                        val query = listOfNotNull(
                            o.delivery.addressLine,
                            o.delivery.landmark?.takeIf { it.isNotBlank() },
                            area.barangay,
                            area.municipality,
                            area.province,
                        ).joinToString(", ")
                        openInGoogleMaps(context, query, o.delivery.latitude, o.delivery.longitude)
                    },
                    icon = Icons.Filled.Map,
                )
                if (o.status in setOf("ON_THE_WAY", "DELIVERED")) {
                    SectionCard(title = "Delivery proof photo") {
                        o.deliveryProofImageUrl?.takeIf { it.isNotBlank() }?.let { proofUrl ->
                            ProductImage(
                                path = proofUrl,
                                contentDescription = "Delivery proof",
                                size = 190.dp,
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)),
                            )
                            Spacer(Modifier.height(Spacing.sm))
                        } ?: Text(
                            "Optional: attach a quick photo of the handover or drop-off to protect against disputes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        SecondaryButton(
                            text = if (o.deliveryProofImageUrl.isNullOrBlank()) "Upload delivery proof photo" else "Replace proof photo",
                            onClick = { proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            icon = Icons.Filled.CameraAlt,
                            loading = vm.busyAction == "proof",
                        )
                    }
                }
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
    if (showRelease && order != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRelease = false },
            title = { Text("Pass delivery to another rider?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("This will return ${order.orderNumber} to Ready for Pickup so another available rider can claim it.")
                    KTextField(reason, { reason = it.take(200) }, "Reason (optional)", supportingText = "e.g. Long wait at store, flat tire")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRelease = false
                    vm.release(reason.trim().ifEmpty { null }, onBack)
                }) { Text("Pass job") }
            },
            dismissButton = { TextButton(onClick = { showRelease = false }) { Text("Keep waiting") } },
        )
    }
    if (showDeliver) {
        DeliverDialog(onDismiss = { showDeliver = false }, onConfirm = { note -> showDeliver = false; vm.deliver(note) })
    }
    if (showFail) {
        FailDeliveryDialog(onDismiss = { showFail = false }, onConfirm = { reason, calls -> showFail = false; vm.fail(reason, calls) })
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

private fun openInGoogleMaps(context: Context, query: String, lat: Double? = null, lng: Double? = null) {
    val geoUri = if (lat != null && lng != null) {
        Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(query)})")
    } else {
        Uri.parse("geo:0,0?q=${Uri.encode(query)}")
    }
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
    if (geoIntent.resolveActivity(context.packageManager) != null) {
        runCatching { context.startActivity(geoIntent) }
    } else {
        val webQuery = if (lat != null && lng != null) "$lat,$lng" else Uri.encode(query)
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$webQuery"))
        runCatching { context.startActivity(webIntent) }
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

@Composable
private fun FailDeliveryDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var reason by remember { mutableStateOf("") }
    var callsText by remember { mutableStateOf("2") }
    val valid = reason.trim().length >= 3
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark delivery failed?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("Call the customer at least twice and wait 10 minutes before marking a delivery failed.", style = MaterialTheme.typography.bodyMedium)
                KTextField(reason, { reason = it.take(300) }, "Reason *", supportingText = "e.g. Customer unreachable / refused COD", singleLine = false)
                KTextField(callsText, { callsText = it.filter(Char::isDigit).take(2) }, "Call attempts", keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(reason.trim(), callsText.toIntOrNull()?.coerceIn(0, 20) ?: 0) }) {
                Text("Mark failed")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------------
// Earnings & cash remittance
// ---------------------------------------------------------------------------

class RiderEarningsViewModel(private val repo: RiderRepository) : LoadViewModel<RiderEarningsDto>({ repo.earnings() })

@Composable
fun RiderEarningsScreen(onNotifications: () -> Unit) {
    val vm = appViewModel { RiderEarningsViewModel(it.riderRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)

    KScreen(
        title = "Earnings & cash",
        header = { RiderScreenHeader(title = "Earnings & cash", onNotifications = onNotifications) },
        containerColor = RiderColors.Canvas,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            val bal = data.balance.balanceCentavos
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(19.dp),
                        color = RiderColors.EspressoCard,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "TODAY",
                                    color = RiderColors.EspressoMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.1.sp,
                                )
                                RiderIconBadge(
                                    icon = Icons.Filled.AccountBalanceWallet,
                                    size = 40.dp,
                                    iconSize = 21.dp,
                                    containerColor = RiderColors.EspressoBadge,
                                    tint = RiderColors.EspressoMuted,
                                )
                            }
                            Text(
                                text = formatPeso(data.summary.earningsCentavos),
                                color = Color.White,
                                fontSize = 44.sp,
                                lineHeight = 55.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.9).sp,
                                maxLines = 1,
                            )
                            Text(
                                text = "Earned today",
                                color = RiderColors.EspressoMuted,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            HorizontalDivider(color = RiderColors.EspressoDivider, thickness = 1.dp)
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Delivered today",
                                    color = RiderColors.EspressoMuted,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = data.summary.deliveredCount.toString(),
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                item {
                    RiderCard(padding = 16.dp, contentSpacing = 9.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RiderIconBadge(icon = Icons.Outlined.Payments)
                            Text(
                                text = "Cash remittance balance",
                                color = RiderColors.Ink,
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = formatPeso(kotlin.math.abs(bal)),
                                color = when {
                                    bal > 0 -> RiderColors.BrandAccent
                                    bal < 0 -> RiderColors.DutyGreenText
                                    else -> RiderColors.Ink
                                },
                                fontSize = 34.sp,
                                lineHeight = 43.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.9).sp,
                            )
                            val (statusText, statusBg, statusFg) = when {
                                bal > 0 -> Triple("To remit", RiderColors.BrandTint, RiderColors.BrandAccent)
                                bal < 0 -> Triple("Owed to you", RiderColors.DutyGreenBg, RiderColors.DutyGreenText)
                                else -> Triple("Settled", RiderColors.DutyGreenBg, RiderColors.DutyGreenText)
                            }
                            RiderPill(text = statusText, containerColor = statusBg, contentColor = statusFg)
                        }

                        Text(
                            text = when {
                                bal > 0 -> "Amount to remit to Kuhadala: commission and platform fee from collected COD orders."
                                bal < 0 -> "Kuhadala owes you this amount (e.g. failed delivery compensation)."
                                else -> "All settled — no pending remittance."
                            },
                            color = RiderColors.InkMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )

                        HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Total remitted",
                                color = RiderColors.InkMuted,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = formatPeso(data.balance.remittedCentavos),
                                color = RiderColors.Ink,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        if (data.balance.compensationCentavos > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Failed delivery compensation",
                                    color = RiderColors.InkMuted,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = formatPeso(data.balance.compensationCentavos),
                                    color = RiderColors.DutyGreenText,
                                    fontSize = 15.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                if (data.movements.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent remittances & payouts",
                            color = RiderColors.Ink,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(data.movements, key = { it.id }) { m ->
                        RiderCard(padding = 14.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (m.kind == "REMITTANCE") "Remittance received" else "Payout from Kuhadala",
                                        color = RiderColors.Ink,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    m.note?.let {
                                        Text(it, color = RiderColors.InkMuted, fontSize = 12.sp, lineHeight = 16.sp)
                                    }
                                    Text(
                                        text = "${formatTimestamp(m.createdAt)} · ${m.recordedByName}",
                                        color = RiderColors.InkMuted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                                Text(
                                    text = formatPeso(m.amountCentavos),
                                    color = RiderColors.Ink,
                                    fontSize = 15.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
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
    val container = LocalAppContainer.current
    val auth = container.authRepository
    val authState by auth.state.collectAsStateWithLifecycle()
    val user = (authState as? SessionState.LoggedIn)?.session?.user
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf<AppConfigDto?>(null) }

    LaunchedEffect(Unit) {
        auth.appConfig().onSuccess { config = it }
    }

    KScreen(
        title = "Profile",
        header = { RiderScreenHeader(title = "Profile", onNotifications = onNotifications) },
        containerColor = RiderColors.Canvas,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { p ->
            val onDuty = p.availability == "AVAILABLE"
            val vehicleSummary = listOfNotNull(
                p.vehicleType?.takeIf { it.isNotBlank() },
                p.plateNumber?.takeIf { it.isNotBlank() },
            ).joinToString(", ")

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RiderCard(padding = 14.dp, contentSpacing = 11.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        RiderIconBadge(
                            icon = Icons.Filled.TwoWheeler,
                            size = 42.dp,
                            iconSize = 23.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = p.fullName,
                                color = RiderColors.Ink,
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (vehicleSummary.isNotBlank()) {
                                Text(
                                    text = vehicleSummary,
                                    color = RiderColors.InkMuted,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = RiderColors.Border, thickness = 1.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Available for deliveries",
                                color = if (onDuty) RiderColors.DutyGreenText else RiderColors.Ink,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (onDuty) "On duty" else "Off duty",
                                color = if (onDuty) RiderColors.DutyGreenText else RiderColors.InkMuted,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        RiderDutySwitch(
                            checked = onDuty,
                            enabled = vm.busyAction == null,
                            onCheckedChange = vm::setAvailable,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RiderStatCard(
                        value = p.activeDeliveryCount.toString(),
                        label = "Active",
                        modifier = Modifier.weight(1f),
                    )
                    RiderStatCard(
                        value = p.completedDeliveryCount.toString(),
                        label = "Completed",
                        modifier = Modifier.weight(1f),
                    )
                }

                RiderCard(padding = 14.dp, contentSpacing = 8.dp) {
                    Text(
                        text = "Account",
                        color = RiderColors.Ink,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    user?.let { u ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            RiderIconBadge(
                                icon = Icons.Outlined.Email,
                                size = 30.dp,
                                iconSize = 16.dp,
                                containerColor = RiderColors.NeutralIconBg,
                                tint = RiderColors.InkMuted,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "Email",
                                    color = RiderColors.InkMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = u.email,
                                    color = RiderColors.Ink,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        u.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                RiderIconBadge(
                                    icon = Icons.Outlined.Phone,
                                    size = 30.dp,
                                    iconSize = 16.dp,
                                    containerColor = RiderColors.NeutralIconBg,
                                    tint = RiderColors.InkMuted,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "Mobile",
                                        color = RiderColors.InkMuted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = phone,
                                        color = RiderColors.Ink,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { showChangePassword = true },
                        shape = RoundedCornerShape(13.dp),
                        color = RiderColors.Card,
                        border = BorderStroke(1.dp, RiderColors.Border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = RiderColors.BrandAccent,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = "Change password",
                                color = RiderColors.BrandAccent,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                val supportPhone = config?.supportPhone?.takeIf { it.isNotBlank() }
                val supportFb = config?.supportFacebookUrl?.takeIf { it.isNotBlank() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(19.dp))
                        .then(
                            when {
                                supportPhone != null -> Modifier.clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$supportPhone"))) }
                                }
                                supportFb != null -> Modifier.clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(supportFb))) }
                                }
                                else -> Modifier
                            },
                        ),
                    shape = RoundedCornerShape(19.dp),
                    color = RiderColors.BrandTint,
                ) {
                    Row(
                        modifier = Modifier.padding(13.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RiderIconBadge(
                            icon = Icons.Outlined.HelpOutline,
                            size = 32.dp,
                            iconSize = 18.dp,
                            containerColor = RiderColors.SupportIconBg,
                            tint = RiderColors.BrandAccent,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "Kuhadala support",
                                color = RiderColors.Ink,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Order, cancellation, or account help in Poblacion, Monkayo.",
                                color = RiderColors.InkMuted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { confirmLogout = true }
                        .padding(horizontal = 8.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = RiderColors.DangerText,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "Log out",
                        color = RiderColors.DangerText,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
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

    if (showChangePassword) {
        ChangePasswordDialog(
            onDismiss = { showChangePassword = false },
            onSubmit = { current, new, setError, setBusy ->
                scope.launch {
                    setBusy(true)
                    auth.changePassword(current, new)
                        .onSuccess {
                            showChangePassword = false
                            vm.message = UserMessage("Password changed")
                        }
                        .onFailure { setError(it.userMessage) }
                    setBusy(false)
                }
            },
        )
    }
}
