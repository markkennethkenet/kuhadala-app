package ph.kuhadala.app.ui.customer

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.local.Cart
import ph.kuhadala.app.data.local.CartStore
import ph.kuhadala.app.data.remote.ApiException
import ph.kuhadala.app.data.remote.CheckoutItem
import ph.kuhadala.app.data.remote.CheckoutRequest
import ph.kuhadala.app.data.remote.DeliveryDetailsRequest
import ph.kuhadala.app.data.remote.QuoteDto
import ph.kuhadala.app.data.remote.ServiceAreaDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AmountRow
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.QuantityStepper
import ph.kuhadala.app.ui.components.RetryRow
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.theme.Spacing
import java.util.UUID

// ---------------------------------------------------------------------------
// Cart
// ---------------------------------------------------------------------------

@Composable
fun CartScreen(onCheckout: () -> Unit, onBrowse: () -> Unit, onNotifications: () -> Unit) {
    val cartStore = LocalAppContainer.current.cartStore
    val cart by cartStore.cart.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    KScreen(
        title = "Cart",
        subtitle = cart.storeName,
        onNotifications = onNotifications,
        actions = {
            if (!cart.isEmpty) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.Delete, contentDescription = "Clear cart") }
        },
        bottomBar = {
            if (!cart.isEmpty) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                    Column(Modifier.padding(Spacing.lg)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text("Estimated subtotal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatPeso(cart.estimatedSubtotalCentavos), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Delivery fee and final total are confirmed on the next screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        PrimaryButton("Continue to checkout", onCheckout)
                    }
                }
            }
        },
    ) {
        if (cart.isEmpty) {
            Box(Modifier.fillMaxSize()) {
                EmptyState(
                    Icons.Filled.ShoppingCart,
                    "Your cart is empty",
                    "Browse stores in Poblacion and add something you like.",
                    actionLabel = "Browse stores",
                    onAction = onBrowse,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(cart.items, key = { it.productId }) { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProductImage(item.imageUrl, contentDescription = null, size = 60.dp)
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Money(item.unitPriceCentavos, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        QuantityStepper(
                            quantity = item.quantity,
                            onDecrease = { cartStore.setQuantity(item.productId, item.quantity - 1) },
                            onIncrease = { cartStore.setQuantity(item.productId, item.quantity + 1) },
                            canIncrease = item.quantity < item.maxQuantity,
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear cart?",
            message = "All items from ${cart.storeName ?: "this store"} will be removed.",
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = {
                cartStore.clear()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

// ---------------------------------------------------------------------------
// Checkout
// ---------------------------------------------------------------------------

class CheckoutViewModel(private val repo: CustomerRepository, private val cartStore: CartStore) : ViewModel() {
    var areas by mutableStateOf<List<ServiceAreaDto>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set

    var area by mutableStateOf<ServiceAreaDto?>(null)
    var addressLine by mutableStateOf("")
    var landmark by mutableStateOf("")
    var instructions by mutableStateOf("")
    var contactName by mutableStateOf("")
    var contactPhone by mutableStateOf("")
    var fieldErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var quote by mutableStateOf<QuoteDto?>(null)
        private set
    var quoteError by mutableStateOf<String?>(null)
        private set
    var quoting by mutableStateOf(false)
        private set

    var placing by mutableStateOf(false)
        private set
    var message by mutableStateOf<UserMessage?>(null)
    var placedOrderId by mutableStateOf<String?>(null)
        private set

    /**
     * Sent as the Idempotency-Key. It stays the same while the cart is
     * unchanged, so retrying after a timeout can never create a second order.
     */
    private var idempotencyKey = UUID.randomUUID().toString()
    private var quoteJob: Job? = null

    init {
        loadDefaults()
        viewModelScope.launch {
            cartStore.cart.map { it.storeId to it.items.map { i -> i.productId to i.quantity } }
                .distinctUntilChanged()
                .collect {
                    idempotencyKey = UUID.randomUUID().toString()
                    requestQuote()
                }
        }
    }

    fun loadDefaults() {
        loading = true
        loadError = null
        viewModelScope.launch {
            val areasResult = repo.serviceAreas()
            val profile = repo.profile().getOrNull()
            areasResult
                .onSuccess { list ->
                    areas = list
                    area = list.find { it.id == profile?.defaultServiceAreaId } ?: list.singleOrNull()
                    if (profile != null) {
                        if (addressLine.isBlank()) addressLine = profile.defaultAddressLine.orEmpty()
                        if (landmark.isBlank()) landmark = profile.defaultLandmark.orEmpty()
                        if (contactName.isBlank()) contactName = profile.fullName
                        if (contactPhone.isBlank()) contactPhone = profile.phone.orEmpty()
                    }
                    requestQuote()
                }
                .onFailure { loadError = it.userMessage }
            loading = false
        }
    }

    fun selectArea(a: ServiceAreaDto) {
        area = a
        requestQuote()
    }

    private fun request(cart: Cart): CheckoutRequest? {
        val a = area ?: return null
        val storeId = cart.storeId ?: return null
        return CheckoutRequest(
            storeId = storeId,
            items = cart.items.map { CheckoutItem(it.productId, it.quantity) },
            delivery = DeliveryDetailsRequest(
                serviceAreaId = a.id,
                addressLine = addressLine.trim().ifEmpty { "-" },
                landmark = landmark.trim().ifEmpty { null },
                instructions = instructions.trim().ifEmpty { null },
                contactName = contactName.trim().ifEmpty { "-" },
                contactPhone = contactPhone.trim().ifEmpty { "09000000000" },
            ),
        )
    }

    /** Server-side totals for the review section; prices never come from the app. */
    fun requestQuote() {
        val cart = cartStore.cart.value
        val req = request(cart) ?: return
        if (cart.isEmpty) return
        quoteJob?.cancel()
        quoting = true
        quoteJob = viewModelScope.launch {
            repo.preview(req)
                .onSuccess {
                    quote = it
                    quoteError = null
                }
                .onFailure {
                    quote = null
                    quoteError = it.userMessage
                }
            quoting = false
        }
    }

    fun validate(): Boolean {
        fieldErrors = buildMap {
            if (area == null) put("area", "Choose your barangay")
            if (addressLine.isBlank()) put("addressLine", "Enter your street, purok or house details")
            if (contactName.isBlank()) put("contactName", "Enter who will receive the order")
            if (!isValidPhMobile(contactPhone)) put("contactPhone", "Enter a mobile number like 09171234567")
        }
        if (quote == null) requestQuote()
        return fieldErrors.isEmpty() && quote != null
    }

    fun placeOrder() {
        val cart = cartStore.cart.value
        val req = request(cart) ?: return
        if (placing) return
        placing = true
        viewModelScope.launch {
            repo.placeOrder(idempotencyKey, req)
                .onSuccess { order ->
                    cartStore.clear()
                    placedOrderId = order.id
                }
                .onFailure { e ->
                    val api = e as? ApiException
                    fieldErrors = api?.fieldErrors.orEmpty().mapKeys { it.key.removePrefix("delivery.") }
                    message = UserMessage(e.userMessage, isError = true)
                    // Prices or stock may have changed: show fresh totals.
                    if (api?.isNetwork != true) requestQuote()
                }
            placing = false
        }
    }
}

@Composable
fun CheckoutScreen(onBack: () -> Unit, onOrderPlaced: (String) -> Unit) {
    val vm = appViewModel { CheckoutViewModel(it.customerRepository, it.cartStore) }
    val cart by LocalAppContainer.current.cartStore.cart.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(vm.placedOrderId) { vm.placedOrderId?.let(onOrderPlaced) }

    KScreen(
        title = "Checkout",
        subtitle = cart.storeName,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                Box(Modifier.navigationBarsPadding().padding(Spacing.lg)) {
                    PrimaryButton(
                        text = vm.quote?.let { "Place order · ${formatPeso(it.totalCentavos)}" } ?: "Place order",
                        onClick = { if (vm.validate()) confirm = true },
                        loading = vm.placing,
                        enabled = !cart.isEmpty && vm.quote != null,
                    )
                }
            }
        },
    ) {
        when {
            vm.loading -> LoadingState()
            vm.loadError != null -> RetryRow(vm.loadError!!, vm::loadDefaults)
            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                SectionCard(title = "Delivery details") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SelectField(
                            label = "Barangay",
                            options = vm.areas,
                            selected = vm.area,
                            optionLabel = { "${it.barangay}, ${it.municipality}" },
                            onSelect = vm::selectArea,
                            error = vm.fieldErrors["area"] ?: vm.fieldErrors["serviceAreaId"],
                        )
                        KTextField(vm.addressLine, { vm.addressLine = it }, "Street / purok / house no.", error = vm.fieldErrors["addressLine"])
                        KTextField(vm.landmark, { vm.landmark = it }, "Landmark (optional)", supportingText = "Helps the rider find you")
                        KTextField(vm.contactName, { vm.contactName = it }, "Receiver's name", error = vm.fieldErrors["contactName"])
                        KTextField(
                            vm.contactPhone, { vm.contactPhone = it }, "Receiver's mobile",
                            keyboardType = KeyboardType.Phone, error = vm.fieldErrors["contactPhone"],
                        )
                        KTextField(
                            vm.instructions, { vm.instructions = it }, "Instructions for the rider (optional)",
                            singleLine = false, minLines = 2,
                        )
                    }
                }

                SectionCard(title = "Order summary") {
                    val q = vm.quote
                    when {
                        q != null -> {
                            q.items.forEach { line ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text("${line.quantity}× ${line.productName}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Money(line.lineTotalCentavos, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Spacer(Modifier.height(Spacing.sm))
                            AmountRow("Subtotal", q.subtotalCentavos)
                            AmountRow("Delivery fee", q.deliveryFeeCentavos)
                            AmountRow("Total", q.totalCentavos, emphasized = true)
                        }
                        vm.quoteError != null -> {
                            InfoBanner(
                                vm.quoteError!!, Icons.Filled.ErrorOutline,
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            RetryRow("Totals could not be confirmed.", vm::requestQuote)
                        }
                        else -> Text("Calculating totals…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                SectionCard(title = "Payment") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(Spacing.md))
                        Column {
                            Text("Cash on Delivery", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pay the rider in cash when your order arrives. Please prepare the exact amount if you can.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (confirm) {
        val total = vm.quote?.totalCentavos
        ConfirmDialog(
            title = "Place this order?",
            message = "You will pay ${total?.let { formatPeso(it) } ?: "the total"} in cash on delivery. " +
                "The store will confirm your order shortly.",
            confirmLabel = "Place order",
            onConfirm = {
                confirm = false
                vm.placeOrder()
            },
            onDismiss = { confirm = false },
        )
    }
}
