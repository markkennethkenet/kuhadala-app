package ph.kuhadala.app.ui.customer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.CustomerProfileDto
import ph.kuhadala.app.data.remote.CustomerProfileUpdate
import ph.kuhadala.app.data.remote.OrderDetailDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.ServiceAreaDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.account.AccountSection
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.DeliveryInfoCard
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.OrderHeader
import ph.kuhadala.app.ui.components.OrderItemsCard
import ph.kuhadala.app.ui.components.OrderSummaryCard
import ph.kuhadala.app.ui.components.OrderViewer
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.RiderInfoCard
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.components.StatusTimeline
import ph.kuhadala.app.ui.components.StoreInfoCard
import ph.kuhadala.app.ui.theme.Spacing

// ---------------------------------------------------------------------------
// Order list
// ---------------------------------------------------------------------------

class CustomerOrdersViewModel(repo: CustomerRepository) : LoadViewModel<List<OrderSummaryDto>>({ repo.orders("all") })

@Composable
fun CustomerOrdersScreen(onOpenOrder: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { CustomerOrdersViewModel(it.customerRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    KScreen(title = "My orders", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { orders ->
            val active = orders.filter { OrderStatus.from(it.status)?.isFinal == false }
            val past = orders.filter { OrderStatus.from(it.status)?.isFinal != false }
            val shown = if (tab == 0) active else past
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("Active (${active.size})", "Past (${past.size})").forEachIndexed { i, label ->
                            SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.AutoMirrored.Filled.ReceiptLong,
                            if (tab == 0) "No active orders" else "No past orders",
                            if (tab == 0) "Orders you place will be tracked here." else "Delivered and declined orders appear here.",
                        )
                    }
                }
                items(shown, key = { it.id }) { OrderSummaryCard(it, OrderViewer.CUSTOMER, onClick = { onOpenOrder(it.id) }) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Order detail (tracking)
// ---------------------------------------------------------------------------

class CustomerOrderViewModel(orderId: String, repo: CustomerRepository) : LoadViewModel<OrderDetailDto>({ repo.order(orderId) })

@Composable
fun CustomerOrderDetailScreen(orderId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = orderId) { CustomerOrderViewModel(orderId, it.customerRepository) }
    val isActive = (vm.state as? UiState.Success)?.data?.let { OrderStatus.from(it.status)?.isFinal == false } ?: true
    LiveRefresh(pollMillis = if (isActive) 10_000 else null, onRefresh = vm::refreshSilently)

    KScreen(title = "Order details", onBack = onBack, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { order ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                OrderHeader(order, OrderViewer.CUSTOMER)
                RiderInfoCard(order)
                OrderItemsCard(order)
                StoreInfoCard(order)
                DeliveryInfoCard(order, showCustomerContact = true)
                StatusTimeline(order)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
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
fun CustomerProfileScreen(onNotifications: () -> Unit) {
    val container = LocalAppContainer.current
    val vm = appViewModel { CustomerProfileViewModel(it.customerRepository) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    KScreen(title = "Profile", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            LaunchedEffect(data) { vm.fillFrom(data) }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                SectionCard(title = "Your details") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        KTextField(vm.fullName, { vm.fullName = it }, "Full name", error = vm.errors["fullName"])
                        KTextField(vm.phone, { vm.phone = it }, "Mobile number", keyboardType = KeyboardType.Phone, error = vm.errors["phone"])
                    }
                }
                SectionCard(title = "Default delivery address") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SelectField("Barangay", data.areas, vm.area, { "${it.barangay}, ${it.municipality}" }, { vm.area = it })
                        KTextField(vm.addressLine, { vm.addressLine = it }, "Street / purok / house no.")
                        KTextField(vm.landmark, { vm.landmark = it }, "Landmark")
                        Text(
                            "Used to fill in checkout. You can still change it per order.",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PrimaryButton("Save profile", { vm.save { scope.launch { container.authRepository.refreshSession() } } }, loading = vm.saving)
                AccountSection(onMessage = { vm.message = it })
                Box(Modifier.height(Spacing.xl))
            }
        }
    }
}
