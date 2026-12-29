package ph.kuhadala.app.ui.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.HorizontalDivider
import ph.kuhadala.app.data.remote.GcashConfigDto
import ph.kuhadala.app.ui.components.BottomActionBar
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
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Switch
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
import ph.kuhadala.app.ui.components.MapPinPickerDialog
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.QuantityStepper
import ph.kuhadala.app.ui.components.RetryRow
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.theme.Spacing
import java.util.Locale
import java.util.UUID

// ---------------------------------------------------------------------------
// Cart
// ---------------------------------------------------------------------------

@Composable
fun CartScreen(
    onCheckout: () -> Unit,
    onBrowse: () -> Unit,
    onOpenStore: (String) -> Unit,
    onNotifications: () -> Unit,
) {
    val container = LocalAppContainer.current
    val cartStore = container.cartStore
    val cart by cartStore.cart.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var minOrderCentavos by remember { mutableStateOf<Int?>(null) }
    var deliverTo by remember { mutableStateOf("Poblacion, Monkayo") }
    var deliveryFeeCentavos by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(cart.storeId) {
        val areas = container.customerRepository.serviceAreas().getOrNull().orEmpty()
        val me = container.customerRepository.profile().getOrNull()
        val area = areas.find { it.id == me?.defaultServiceAreaId } ?: areas.singleOrNull()
        deliveryFeeCentavos = area?.deliveryFeeCentavos
        deliverTo = me?.defaultAddressLine?.takeIf { it.isNotBlank() }?.let { "$it, ${area?.barangay ?: "Poblacion"}" }
            ?: area?.let { "${it.barangay}, ${it.municipality}" } ?: "Poblacion, Monkayo"

        val sid = cart.storeId
        if (sid != null) {
            minOrderCentavos = container.customerRepository.store(sid).getOrNull()?.minOrderCentavos
                ?: container.customerRepository.appConfig().getOrNull()?.defaultMinOrderCentavos
        }
    }

    KScreen(
        title = "Cart",
        subtitle = "Deliver to: $deliverTo",
        onNotifications = onNotifications,
        containerColor = MaterialTheme.colorScheme.background,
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
            val min = minOrderCentavos ?: 0
            val shortBy = (min - cart.estimatedSubtotalCentavos).coerceAtLeast(0L)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item(key = "cart-card") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(Spacing.lg)) {
                            // Store header row with overflow menu
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProductImage(
                                    null,
                                    contentDescription = null,
                                    name = cart.storeName,
                                    size = 46.dp,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                Spacer(Modifier.width(Spacing.md))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        cart.storeName ?: "Your cart",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(
                                            Icons.Filled.DeliveryDining,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            deliveryFeeCentavos?.let { deliveryFeeLabel(it) } ?: "Cash on delivery",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            "· ${cart.itemCount} ${if (cart.itemCount == 1) "item" else "items"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Box {
                                    Surface(
                                        onClick = { menuOpen = true },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Cart options", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        cart.storeId?.let { sid ->
                                            DropdownMenuItem(
                                                text = { Text("Add more items") },
                                                onClick = { menuOpen = false; onOpenStore(sid) },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Clear cart", color = MaterialTheme.colorScheme.error) },
                                            onClick = { menuOpen = false; confirmClear = true },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(Spacing.md))

                            // Horizontal circular item thumbnails + "+" add-more button
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(cart.items, key = { "thumb-${it.productId}" }) { item ->
                                    Box {
                                        ProductImage(
                                            item.imageUrl,
                                            contentDescription = item.name,
                                            name = item.name,
                                            size = 54.dp,
                                            shape = CircleShape,
                                        )
                                        if (item.quantity > 1) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.align(Alignment.BottomEnd),
                                            ) {
                                                Text(
                                                    "${item.quantity}×",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                cart.storeId?.let { sid ->
                                    item(key = "add-more") {
                                        Surface(
                                            onClick = { onOpenStore(sid) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier.size(46.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Filled.Add, contentDescription = "Add more items", modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Clean item quantity rows
                            Spacer(Modifier.height(Spacing.md))
                            cart.items.forEach { item ->
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    Modifier.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Money(item.unitPriceCentavos * item.quantity, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.width(Spacing.sm))
                                    QuantityStepper(
                                        quantity = item.quantity,
                                        onDecrease = { cartStore.setQuantity(item.productId, item.quantity - 1) },
                                        onIncrease = { cartStore.setQuantity(item.productId, item.quantity + 1) },
                                        canIncrease = item.quantity < item.maxQuantity,
                                        name = item.name,
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(Spacing.md))

                            if (shortBy > 0L) {
                                InfoBanner(
                                    "Add ${formatPeso(shortBy)} more to reach the ${formatPeso(min)} minimum order.",
                                    Icons.Filled.ErrorOutline,
                                )
                                Spacer(Modifier.height(Spacing.md))
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Subtotal", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Money(cart.estimatedSubtotalCentavos, style = MaterialTheme.typography.titleLarge)
                            }
                            Spacer(Modifier.height(Spacing.md))
                            PrimaryButton("Go to checkout", onClick = onCheckout)
                        }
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
    var deliveryLat by mutableStateOf<Double?>(null)
    var deliveryLng by mutableStateOf<Double?>(null)
    var instructions by mutableStateOf("")
    var contactName by mutableStateOf("")
    var contactPhone by mutableStateOf("")
    var paymentMethod by mutableStateOf("COD")
    var gcashRef by mutableStateOf("")
    var quickStopEnabled by mutableStateOf(false)
    var quickStopNote by mutableStateOf("")
    var isGift by mutableStateOf(false)
    var giftSenderName by mutableStateOf("")
    var giftMessage by mutableStateOf("")
    var gcashConfig by mutableStateOf<GcashConfigDto?>(null)
        private set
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
    var placedCheckoutUrl by mutableStateOf<String?>(null)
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
            gcashConfig = repo.appConfig().getOrNull()?.gcash
            areasResult
                .onSuccess { list ->
                    areas = list
                    area = list.find { it.id == profile?.defaultServiceAreaId } ?: list.singleOrNull()
                    if (profile != null) {
                        if (addressLine.isBlank()) addressLine = profile.defaultAddressLine.orEmpty()
                        if (landmark.isBlank()) landmark = profile.defaultLandmark.orEmpty()
                        if (deliveryLat == null) deliveryLat = profile.defaultLatitude
                        if (deliveryLng == null) deliveryLng = profile.defaultLongitude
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

    fun selectPaymentMethod(method: String) {
        if (paymentMethod == method) return
        if (isGift && method != "GCASH") {
            message = UserMessage("Padala sa Balay (Gift) orders require GCash.", isError = true)
            return
        }
        paymentMethod = method
        requestQuote()
    }

    fun toggleQuickStop(enabled: Boolean) {
        quickStopEnabled = enabled
        if (!enabled) quickStopNote = ""
        requestQuote()
    }

    fun updateQuickStopNote(note: String) {
        val hadNote = quickStopNote.isNotBlank()
        quickStopNote = note.take(200)
        if (hadNote != quickStopNote.isNotBlank()) requestQuote()
    }

    fun toggleGift(enabled: Boolean) {
        isGift = enabled
        if (enabled) {
            if (giftSenderName.isBlank()) giftSenderName = contactName
            paymentMethod = "GCASH"
        }
        requestQuote()
    }

    private fun request(cart: Cart): CheckoutRequest? {
        val a = area ?: return null
        val storeId = cart.storeId ?: return null
        val cleanQuickStop = if (quickStopEnabled) quickStopNote.trim().ifEmpty { null } else null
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
                latitude = deliveryLat,
                longitude = deliveryLng,
            ),
            paymentMethod = paymentMethod,
            gcashReferenceNumber = if (paymentMethod == "GCASH") gcashRef.trim().ifEmpty { null } else null,
            quickStopNote = cleanQuickStop,
            isGift = isGift,
            giftSenderName = if (isGift) giftSenderName.trim().ifEmpty { null } else null,
            giftMessage = if (isGift) giftMessage.trim().ifEmpty { null } else null,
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
        val isDirectGcash = paymentMethod == "GCASH" && gcashConfig?.mode != "PAYMONGO"
        fieldErrors = buildMap {
            if (area == null) put("area", "Choose your barangay")
            if (addressLine.isBlank()) put("addressLine", "Enter your street, purok or house details")
            if (contactName.isBlank()) put("contactName", "Enter who will receive the order")
            if (!isValidPhMobile(contactPhone)) put("contactPhone", "Enter a mobile number like 09171234567")
            if (isDirectGcash && gcashRef.trim().length < 6) {
                put("gcashReferenceNumber", "Enter your GCash reference number (at least 6 characters)")
            }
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
                    placedCheckoutUrl = order.payment.checkoutUrl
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(vm.placedOrderId) {
        vm.placedOrderId?.let { id ->
            vm.placedCheckoutUrl?.let { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            onOrderPlaced(id)
        }
    }

    KScreen(
        title = "Checkout",
        subtitle = cart.storeName,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            BottomActionBar {
                TotalAndButton(
                    label = if (vm.paymentMethod == "GCASH") "Total, GCash" else "Total, cash on delivery",
                    centavos = vm.quote?.totalCentavos?.toLong(),
                    button = if (vm.paymentMethod == "GCASH" && vm.gcashConfig?.mode == "PAYMONGO") "Pay with GCash" else "Place order",
                    onClick = { if (vm.validate()) confirm = true },
                    loading = vm.placing,
                    enabled = !cart.isEmpty && vm.quote != null,
                )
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
                    var showMapPicker by remember { mutableStateOf(false) }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SelectField(
                            label = "Barangay",
                            options = vm.areas,
                            selected = vm.area,
                            optionLabel = { "${it.barangay}, ${it.municipality}" },
                            onSelect = vm::selectArea,
                            error = vm.fieldErrors["area"] ?: vm.fieldErrors["serviceAreaId"],
                        )
                        SecondaryButton(
                            text = if (vm.deliveryLat != null && vm.deliveryLng != null) {
                                String.format(Locale.US, "Location pinned (%.4f, %.4f) · Change pin", vm.deliveryLat, vm.deliveryLng)
                            } else {
                                "Pin exact location on map"
                            },
                            icon = Icons.Filled.LocationOn,
                            onClick = { showMapPicker = true },
                        )
                        if (showMapPicker) {
                            MapPinPickerDialog(
                                initialLat = vm.deliveryLat,
                                initialLng = vm.deliveryLng,
                                onDismiss = { showMapPicker = false },
                                onConfirm = { lat, lng, suggested ->
                                    vm.deliveryLat = lat
                                    vm.deliveryLng = lng
                                    if (!suggested.isNullOrBlank() && vm.addressLine.isBlank()) {
                                        vm.addressLine = suggested
                                    }
                                    showMapPicker = false
                                },
                            )
                        }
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

                SectionCard(title = "Hapit / Quick Stop (+₱15)") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Add a quick stop on the way", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Ask the rider to grab 1 small item (Coke, ice, bread, medicine) for +₱15. Actual item cost is paid on delivery based on receipt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = vm.quickStopEnabled, onCheckedChange = vm::toggleQuickStop)
                    }
                    if (vm.quickStopEnabled) {
                        Spacer(Modifier.height(Spacing.sm))
                        KTextField(
                            value = vm.quickStopNote,
                            onValueChange = vm::updateQuickStopNote,
                            label = "What should the rider grab & where?",
                            supportingText = "e.g. 1.5L Coke & ice at nearest sari-sari store",
                            singleLine = false,
                            minLines = 2,
                        )
                    }
                }

                SectionCard(title = "Padala sa Balay (Send to Family)") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Send as a gift to family in Monkayo", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Ordering from Davao, Tagum, or abroad? Surprise loved ones at home via GCash.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = vm.isGift, onCheckedChange = vm::toggleGift)
                    }
                    if (vm.isGift) {
                        Spacer(Modifier.height(Spacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            KTextField(
                                value = vm.giftSenderName,
                                onValueChange = { vm.giftSenderName = it.take(120) },
                                label = "From (your name)",
                                supportingText = "Shown to your family when the rider delivers",
                            )
                            KTextField(
                                value = vm.giftMessage,
                                onValueChange = { vm.giftMessage = it.take(300) },
                                label = "Greeting note (optional)",
                                supportingText = "e.g. Kaon mo Ma! Happy Birthday!",
                                singleLine = false,
                                minLines = 2,
                            )
                        }
                    }
                }

                SectionCard(title = "Order summary") {
                    val q = vm.quote
                    when {
                        q != null -> {
                            if (q.sukiFreeDelivery) {
                                InfoBanner(
                                    "Suki Card Reward applied — FREE delivery on this order!",
                                    Icons.Filled.LocalOffer,
                                    containerColor = ph.kuhadala.app.ui.theme.StatusPalette.delivered.container,
                                    contentColor = ph.kuhadala.app.ui.theme.StatusPalette.delivered.content,
                                )
                                Spacer(Modifier.height(Spacing.sm))
                            }
                            q.items.forEach { line ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${line.quantity}×", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(32.dp))
                                    Text(line.productName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Money(line.lineTotalCentavos, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
                            AmountRow("Subtotal", q.subtotalCentavos)
                            AmountRow(if (q.sukiFreeDelivery) "Delivery fee (Suki FREE!)" else "Delivery fee", q.deliveryFeeCentavos)
                            if (q.quickStopFeeCentavos > 0) {
                                AmountRow("Hapit / Quick Stop", q.quickStopFeeCentavos)
                            }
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
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PaymentOptionCard(
                            title = "Cash on delivery",
                            subtitle = "Pay the rider in cash when your order arrives. Exact change helps.",
                            icon = Icons.Filled.Payments,
                            selected = vm.paymentMethod == "COD",
                            onClick = { vm.selectPaymentMethod("COD") },
                        )
                        val gcash = vm.gcashConfig
                        if (gcash?.enabled == true) {
                            PaymentOptionCard(
                                title = "GCash",
                                subtitle = if (gcash.mode == "PAYMONGO") {
                                    "Pay instantly via GCash checkout. No cash needed on delivery."
                                } else {
                                    "Send to Kuhadala's GCash number and enter your reference number."
                                },
                                icon = Icons.Filled.AccountBalanceWallet,
                                selected = vm.paymentMethod == "GCASH",
                                onClick = { vm.selectPaymentMethod("GCASH") },
                            )
                            if (vm.paymentMethod == "GCASH" && gcash.mode != "PAYMONGO") {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Send GCash payment to:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(gcash.accountName ?: "Kuhadala Delivery", style = MaterialTheme.typography.titleSmall)
                                            Text(gcash.mobileNumber ?: "Ask Kuhadala support for GCash number", style = MaterialTheme.typography.bodyMedium)
                                        }
                                        gcash.mobileNumber?.let { num ->
                                            IconButton(onClick = {
                                                clipboard.setText(AnnotatedString(num))
                                                vm.message = UserMessage("GCash number copied")
                                            }) {
                                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy GCash number")
                                            }
                                        }
                                    }
                                }
                                KTextField(
                                    vm.gcashRef,
                                    { vm.gcashRef = it.take(80) },
                                    "GCash reference number *",
                                    supportingText = "Enter the reference number from your GCash receipt",
                                    error = vm.fieldErrors["gcashReferenceNumber"],
                                )
                            }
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
            message = if (vm.paymentMethod == "GCASH") {
                if (vm.gcashConfig?.mode == "PAYMONGO") {
                    "Total is ${total?.let { formatPeso(it) } ?: "the total"}. You'll be redirected to GCash to complete payment."
                } else {
                    "Total is ${total?.let { formatPeso(it) } ?: "the total"} via GCash (Ref: ${vm.gcashRef.trim()}). Kuhadala will verify your payment."
                }
            } else {
                "You will pay ${total?.let { formatPeso(it) } ?: "the total"} in cash on delivery. The store will confirm your order shortly."
            },
            confirmLabel = if (vm.paymentMethod == "GCASH" && vm.gcashConfig?.mode == "PAYMONGO") "Proceed to GCash" else "Place order",
            onConfirm = {
                confirm = false
                vm.placeOrder()
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun PaymentOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { this.selected = selected },
    ) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Bottom bar content: the amount on the left, the main action on the right. */
@Composable
private fun TotalAndButton(
    label: String,
    centavos: Long?,
    button: String,
    onClick: () -> Unit,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (centavos != null) {
                Money(centavos, style = MaterialTheme.typography.headlineMedium)
            } else {
                Text("Calculating…", style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.width(Spacing.md))
        PrimaryButton(button, onClick, modifier = Modifier.weight(1.1f), loading = loading, enabled = enabled)
    }
}
