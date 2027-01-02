package ph.kuhadala.app.ui.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
import ph.kuhadala.app.data.remote.GcashConfigDto
import ph.kuhadala.app.data.remote.QuoteDto
import ph.kuhadala.app.data.remote.ServiceAreaDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.components.MapPinPickerDialog
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.RemoteImage
import ph.kuhadala.app.ui.components.RetryRow
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.theme.Canvas
import ph.kuhadala.app.ui.theme.Dahon
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.Ink
import ph.kuhadala.app.ui.theme.InkMuted
import ph.kuhadala.app.ui.theme.Line
import ph.kuhadala.app.ui.theme.ManggaDeep
import ph.kuhadala.app.ui.theme.ManggaTint
import ph.kuhadala.app.ui.theme.Paper
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.SuccessInk
import ph.kuhadala.app.ui.theme.SuccessTint
import java.util.Locale
import java.util.UUID

private val CHECKOUT_BARANGAYS = listOf(
    "Poblacion",
    "Baylo",
    "San Jose",
    "Banlag",
)

// ---------------------------------------------------------------------------
// Cart (Figma UX with consistent Kuhadala Orange)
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

    val fee = deliveryFeeCentavos ?: 3500
    val estimatedTotal = cart.estimatedSubtotalCentavos + fee
    val min = minOrderCentavos ?: 0
    val shortBy = (min - cart.estimatedSubtotalCentavos).coerceAtLeast(0L)

    Scaffold(
        containerColor = Canvas,
        bottomBar = {
            if (!cart.isEmpty) {
                Surface(
                    color = Paper,
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = Line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Order total", fontSize = 12.sp, color = InkMuted)
                                Money(
                                    estimatedTotal,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Ink,
                                    ),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Button(
                                onClick = onCheckout,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Dahon,
                                    contentColor = Color.White,
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                modifier = Modifier.height(50.dp),
                            ) {
                                Text("Checkout", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .background(Canvas)
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            // Top Deliver-To Header Bar (Matches Figma Cart)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(DahonTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = Dahon,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "DELIVER TO",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkMuted,
                        letterSpacing = 0.6.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            deliverTo,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Dahon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = Paper,
                    border = BorderStroke(1.dp, Line),
                    modifier = Modifier.size(42.dp),
                ) {
                    IconButton(onClick = onNotifications) {
                        Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = Ink, modifier = Modifier.size(20.dp))
                    }
                }
            }
            HorizontalDivider(color = Line)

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
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header: YOUR ORDER / Your cart / X items from 1 store
                    item(key = "cart-heading") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "YOUR ORDER",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Dahon,
                                letterSpacing = 0.8.sp,
                            )
                            Text(
                                "Your cart",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Ink,
                            )
                            Text(
                                "${cart.itemCount} ${if (cart.itemCount == 1) "item" else "items"} from 1 store",
                                fontSize = 13.sp,
                                color = InkMuted,
                            )
                        }
                    }

                    // Store + Item List Card
                    item(key = "cart-items-card") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Paper,
                            border = BorderStroke(1.dp, Line),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                // Store Header Row
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(DahonTint),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.Storefront,
                                            contentDescription = null,
                                            tint = Dahon,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            cart.storeName ?: "Your store",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val minText = if (min > 0) " · Min. ${formatPeso(min)}" else ""
                                        Text(
                                            "${formatPeso(fee)} delivery$minText",
                                            fontSize = 12.5.sp,
                                            color = InkMuted,
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Cart options", tint = InkMuted, modifier = Modifier.size(18.dp))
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

                                Spacer(Modifier.height(12.dp))

                                // Item rows matching Figma layout
                                cart.items.forEach { item ->
                                    HorizontalDivider(color = Line)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ProductImage(
                                            item.imageUrl,
                                            contentDescription = item.name,
                                            name = item.name,
                                            size = 48.dp,
                                            shape = RoundedCornerShape(13.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                item.name,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${formatPeso(item.unitPriceCentavos)} each",
                                                fontSize = 12.sp,
                                                color = InkMuted,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        CartPillStepper(
                                            quantity = item.quantity,
                                            onDecrease = { cartStore.setQuantity(item.productId, item.quantity - 1) },
                                            onIncrease = { cartStore.setQuantity(item.productId, item.quantity + 1) },
                                            canIncrease = item.quantity < item.maxQuantity,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Money(
                                            item.unitPriceCentavos * item.quantity,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = Ink,
                                            ),
                                        )
                                    }
                                }

                                // Order minimum status pill inside card
                                if (min > 0) {
                                    Spacer(Modifier.height(6.dp))
                                    val met = shortBy == 0L
                                    Surface(
                                        shape = RoundedCornerShape(11.dp),
                                        color = if (met) SuccessTint else ManggaTint,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                if (met) Icons.Filled.Check else Icons.Filled.ErrorOutline,
                                                contentDescription = null,
                                                tint = if (met) SuccessInk else ManggaDeep,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                if (met) "${formatPeso(min)} order minimum met" else "Add ${formatPeso(shortBy)} more to reach ${formatPeso(min)} minimum",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (met) SuccessInk else ManggaDeep,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Order Summary Card (Matches Figma Cart bottom card)
                    item(key = "cart-summary-card") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Paper,
                            border = BorderStroke(1.dp, Line),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("Order summary", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Items subtotal", fontSize = 13.5.sp, color = InkMuted, modifier = Modifier.weight(1f))
                                    Money(cart.estimatedSubtotalCentavos, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Ink))
                                }
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Delivery fee", fontSize = 13.5.sp, color = InkMuted, modifier = Modifier.weight(1f))
                                    Money(fee.toLong(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Ink))
                                }
                                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = null, tint = SuccessInk, modifier = Modifier.size(17.dp))
                                    Text("Cash on delivery", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SuccessInk)
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(16.dp)) }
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

@Composable
private fun CartPillStepper(
    quantity: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canIncrease: Boolean,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Paper)
            .border(1.dp, Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .clickable(onClick = onDecrease),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Remove, contentDescription = "Decrease", tint = Dahon, modifier = Modifier.size(15.dp))
        }
        Text(
            quantity.toString(),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Ink,
        )
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .clickable(enabled = canIncrease, onClick = onIncrease),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Increase",
                tint = if (canIncrease) Dahon else InkMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Checkout (Figma UX with consistent Kuhadala Orange)
// ---------------------------------------------------------------------------

class CheckoutViewModel(private val repo: CustomerRepository, private val cartStore: CartStore) : ViewModel() {
    var areas by mutableStateOf<List<ServiceAreaDto>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set

    var area by mutableStateOf<ServiceAreaDto?>(null)
    var barangayInput by mutableStateOf("")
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
                    area = list.find { it.id == profile?.defaultServiceAreaId } ?: list.firstOrNull()
                    if (barangayInput.isBlank()) {
                        barangayInput = CHECKOUT_BARANGAYS.firstOrNull { it.equals(area?.barangay, ignoreCase = true) } ?: "Poblacion"
                    }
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
        val cleanBarangay = barangayInput.trim()
        val rawAddr = addressLine.trim().ifEmpty { "-" }
        val combinedAddr = if (rawAddr != "-" && cleanBarangay.isNotEmpty() && !rawAddr.contains(cleanBarangay, ignoreCase = true)) {
            "$rawAddr, Brgy. $cleanBarangay"
        } else {
            rawAddr
        }
        return CheckoutRequest(
            storeId = storeId,
            items = cart.items.map { CheckoutItem(it.productId, it.quantity) },
            delivery = DeliveryDetailsRequest(
                serviceAreaId = a.id,
                addressLine = combinedAddr,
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
            if (deliveryLat == null || deliveryLng == null) put("mapPin", "Pin your exact location on the map")
            if (barangayInput.trim().length < 2) put("barangay", "Enter your barangay")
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
    val snackbarHostState = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf(false) }
    var editingAddress by remember { mutableStateOf(false) }
    var editingInstructions by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        val m = vm.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m.text)
        vm.message = null
    }

    LaunchedEffect(vm.placedOrderId) {
        vm.placedOrderId?.let { id ->
            vm.placedCheckoutUrl?.let { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            onOrderPlaced(id)
        }
    }

    // Auto-open address form if required delivery fields are missing or have validation errors
    val hasAddressErrors = vm.fieldErrors.keys.any { it in setOf("area", "serviceAreaId", "barangay", "mapPin", "addressLine", "contactName", "contactPhone") }
    LaunchedEffect(hasAddressErrors, vm.loading) {
        if (!vm.loading && (hasAddressErrors || vm.barangayInput.isBlank() || vm.addressLine.isBlank() || vm.contactPhone.isBlank() || vm.deliveryLat == null || vm.deliveryLng == null)) {
            editingAddress = true
        }
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                color = Paper,
                shadowElevation = 8.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    HorizontalDivider(color = Line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (vm.paymentMethod == "GCASH") "Total via GCash" else "Total due on delivery",
                                fontSize = 12.sp,
                                color = InkMuted,
                            )
                            val total = vm.quote?.totalCentavos?.toLong()
                            if (total != null) {
                                Money(
                                    total,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Ink,
                                    ),
                                )
                            } else {
                                Text("Calculating…", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkMuted)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = { if (vm.validate()) confirm = true },
                            enabled = !cart.isEmpty && vm.quote != null && !vm.placing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Dahon,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                            modifier = Modifier.height(50.dp),
                        ) {
                            if (vm.placing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (vm.paymentMethod == "GCASH" && vm.gcashConfig?.mode == "PAYMONGO") "Pay with GCash" else "Place order",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .background(Canvas)
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            // Top Bar: Rounded Back Button + "Checkout" + "FINAL STEP" badge (Matches Figma)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = Paper,
                    border = BorderStroke(1.dp, Line),
                    modifier = Modifier.size(42.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Ink)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "Checkout",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Ink,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DahonTint,
                ) {
                    Text(
                        "FINAL STEP",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Dahon,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            HorizontalDivider(color = Line)

            when {
                vm.loading -> LoadingState()
                vm.loadError != null -> RetryRow(vm.loadError!!, vm::loadDefaults)
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // 1. Delivery details (Matches Figma)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Delivery details", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Paper,
                            border = BorderStroke(1.dp, Line),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                // Address summary row
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(DahonTint),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Dahon, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Delivery address", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                        val addrSummary = listOfNotNull(
                                            vm.addressLine.takeIf { it.isNotBlank() },
                                            vm.barangayInput.takeIf { it.isNotBlank() },
                                        ).joinToString(", ").ifBlank { "Tap Change to set your address" }
                                        Text(
                                            addrSummary,
                                            fontSize = 12.5.sp,
                                            color = InkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        if (editingAddress) "Done" else "Change",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Dahon,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { editingAddress = !editingAddress }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }

                                AnimatedVisibility(visible = editingAddress) {
                                    Column(
                                        Modifier.padding(top = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val isPinned = vm.deliveryLat != null && vm.deliveryLng != null
                                        val mapPinError = vm.fieldErrors["mapPin"]
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Paper,
                                                border = BorderStroke(
                                                    width = if (mapPinError != null || isPinned) 1.5.dp else 1.dp,
                                                    color = when {
                                                        mapPinError != null -> MaterialTheme.colorScheme.error
                                                        isPinned -> Dahon
                                                        else -> Line
                                                    },
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { showMapPicker = true },
                                            ) {
                                                Row(
                                                    Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(DahonTint),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = Dahon, modifier = Modifier.size(20.dp))
                                                    }
                                                    Column(Modifier.weight(1f)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            Text(
                                                                if (isPinned) "Location pinned" else "Pin exact location on map *",
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = Ink,
                                                            )
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = if (isPinned) SuccessTint else DahonTint,
                                                            ) {
                                                                Text(
                                                                    if (isPinned) "Pinned" else "Required",
                                                                    fontSize = 10.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (isPinned) SuccessInk else Dahon,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            if (isPinned) {
                                                                String.format(Locale.US, "%.4f, %.4f · Tap to change", vm.deliveryLat, vm.deliveryLng)
                                                            } else {
                                                                "Tap to pin your exact drop-off gate on the map"
                                                            },
                                                            fontSize = 12.sp,
                                                            color = InkMuted,
                                                        )
                                                    }
                                                }
                                            }
                                            if (mapPinError != null) {
                                                Text(mapPinError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        SelectField(
                                            label = "Barangay *",
                                            options = CHECKOUT_BARANGAYS,
                                            selected = vm.barangayInput.takeIf { it in CHECKOUT_BARANGAYS },
                                            optionLabel = { "Brgy. $it, Monkayo" },
                                            onSelect = { chosen ->
                                                vm.barangayInput = chosen
                                                vm.areas.firstOrNull { it.barangay.equals(chosen, ignoreCase = true) }?.let(vm::selectArea)
                                            },
                                            error = vm.fieldErrors["barangay"],
                                        )
                                        KTextField(vm.addressLine, { vm.addressLine = it }, "Street / purok / house no.", error = vm.fieldErrors["addressLine"])
                                        KTextField(vm.landmark, { vm.landmark = it }, "Landmark (optional)")
                                        KTextField(vm.contactName, { vm.contactName = it }, "Receiver's name", error = vm.fieldErrors["contactName"])
                                        KTextField(
                                            vm.contactPhone,
                                            { vm.contactPhone = it },
                                            "Receiver's mobile",
                                            keyboardType = KeyboardType.Phone,
                                            error = vm.fieldErrors["contactPhone"],
                                        )
                                    }
                                }

                                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 12.dp))

                                // Delivery instructions row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { editingInstructions = !editingInstructions }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        vm.instructions.takeIf { it.isNotBlank() } ?: "Add delivery instructions",
                                        fontSize = 13.5.sp,
                                        color = if (vm.instructions.isNotBlank()) Ink else InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("Optional", fontSize = 12.sp, color = InkMuted)
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Dahon, modifier = Modifier.size(18.dp))
                                }

                                AnimatedVisibility(visible = editingInstructions) {
                                    Box(Modifier.padding(top = 10.dp)) {
                                        KTextField(
                                            vm.instructions,
                                            { vm.instructions = it },
                                            "Instructions for the rider",
                                            singleLine = false,
                                            minLines = 2,
                                        )
                                    }
                                }
                            }
                        }
                    }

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

                    // 2. Payment method (Matches Figma)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Payment method", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        PaymentOptionCard(
                            title = "Cash on delivery",
                            subtitle = "Pay in cash when your order arrives.",
                            icon = Icons.Filled.Payments,
                            selected = vm.paymentMethod == "COD",
                            onClick = { vm.selectPaymentMethod("COD") },
                        )
                        val gcash = vm.gcashConfig
                        if (gcash?.enabled == true) {
                            PaymentOptionCard(
                                title = "GCash",
                                subtitle = if (gcash.mode == "PAYMONGO") {
                                    "Pay instantly via GCash checkout."
                                } else {
                                    "Send to Kuhadala's GCash and enter reference."
                                },
                                icon = Icons.Filled.AccountBalanceWallet,
                                selected = vm.paymentMethod == "GCASH",
                                onClick = { vm.selectPaymentMethod("GCASH") },
                            )
                            if (vm.paymentMethod == "GCASH" && gcash.mode != "PAYMONGO") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Paper,
                                    border = BorderStroke(1.dp, Line),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Send GCash payment to:", fontSize = 12.sp, color = InkMuted)
                                                Text(gcash.accountName ?: "Kuhadala Delivery", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                                                Text(gcash.mobileNumber ?: "Ask Kuhadala support", fontSize = 13.5.sp, color = Ink)
                                            }
                                            gcash.mobileNumber?.let { num ->
                                                IconButton(onClick = {
                                                    clipboard.setText(AnnotatedString(num))
                                                    vm.message = UserMessage("GCash number copied")
                                                }) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy GCash number", tint = Dahon)
                                                }
                                            }
                                        }
                                        if (!gcash.qrUrl.isNullOrBlank()) {
                                            var showFullQr by remember { mutableStateOf(false) }
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = Color.White,
                                                    border = BorderStroke(1.dp, Line),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { showFullQr = true },
                                                ) {
                                                    RemoteImage(
                                                        path = gcash.qrUrl,
                                                        contentDescription = "GCash / QRPh QR code",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(width = 210.dp, height = 270.dp)
                                                            .padding(6.dp),
                                                    ) {
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Dahon)
                                                        }
                                                    }
                                                }
                                                Text(
                                                    "Tap QR to enlarge · Scan or screenshot to pay via GCash, Maya, or any InstaPay bank.",
                                                    fontSize = 11.5.sp,
                                                    color = InkMuted,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                            if (showFullQr) {
                                                Dialog(onDismissRequest = { showFullQr = false }) {
                                                    Surface(
                                                        shape = RoundedCornerShape(20.dp),
                                                        color = Color.White,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    ) {
                                                        Column(
                                                            Modifier.padding(16.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                                        ) {
                                                            Text(
                                                                "Scan or screenshot QR to pay",
                                                                fontSize = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Ink,
                                                            )
                                                            RemoteImage(
                                                                path = gcash.qrUrl,
                                                                contentDescription = "Full-size GCash / QRPh QR code",
                                                                contentScale = ContentScale.Fit,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(420.dp),
                                                            ) {
                                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                                    CircularProgressIndicator(color = Dahon)
                                                                }
                                                            }
                                                            SecondaryButton("Close", onClick = { showFullQr = false })
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        KTextField(
                                            vm.gcashRef,
                                            { vm.gcashRef = it.take(80) },
                                            "GCash reference number *",
                                            supportingText = "Enter the reference number from your GCash / InstaPay receipt",
                                            error = vm.fieldErrors["gcashReferenceNumber"],
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Order summary (Matches Figma with "Edit cart" + orange 1x pills)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Order summary", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text(
                                "Edit cart",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Dahon,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onBack)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Paper,
                            border = BorderStroke(1.dp, Line),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                // Store header row
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Storefront, contentDescription = null, tint = Dahon, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        cart.storeName ?: "Store",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Ink,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "${cart.itemCount} ${if (cart.itemCount == 1) "item" else "items"}",
                                        fontSize = 12.5.sp,
                                        color = InkMuted,
                                    )
                                }
                                HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 12.dp))

                                val q = vm.quote
                                when {
                                    q != null -> {
                                        q.items.forEach { line ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = DahonTint,
                                                ) {
                                                    Text(
                                                        "${line.quantity}×",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Dahon,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    line.productName,
                                                    fontSize = 13.5.sp,
                                                    color = Ink,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Money(
                                                    line.lineTotalCentavos,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = Ink,
                                                    ),
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 12.dp))
                                        SummaryRow("Items subtotal", q.subtotalCentavos)
                                        Spacer(Modifier.height(6.dp))
                                        SummaryRow(
                                            if (q.sukiFreeDelivery) "Delivery fee (Suki FREE!)" else "Delivery fee",
                                            q.deliveryFeeCentavos,
                                        )
                                        if (q.quickStopFeeCentavos > 0) {
                                            Spacer(Modifier.height(6.dp))
                                            SummaryRow("Hapit / Quick Stop", q.quickStopFeeCentavos)
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Surface(
                                            shape = RoundedCornerShape(11.dp),
                                            color = SuccessTint,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    if (q.sukiFreeDelivery) Icons.Filled.LocalOffer else Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = SuccessInk,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    if (q.sukiFreeDelivery) "Suki Card Reward applied — FREE delivery!" else "Order minimum met · Ready to place",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = SuccessInk,
                                                )
                                            }
                                        }
                                    }
                                    vm.quoteError != null -> {
                                        InfoBanner(
                                            vm.quoteError!!,
                                            Icons.Filled.ErrorOutline,
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        RetryRow("Totals could not be confirmed.", vm::requestQuote)
                                    }
                                    else -> Text("Calculating totals…", fontSize = 13.5.sp, color = InkMuted)
                                }
                            }
                        }
                    }

                    // 4. Optional Add-ons (Hapit Quick Stop + Padala sa Balay)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Paper,
                        border = BorderStroke(1.dp, Line),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Hapit / Quick Stop (+₱15)", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Text(
                                        "Grab 1 small item (Coke, ice, bread, medicine) on the way.",
                                        fontSize = 12.sp,
                                        color = InkMuted,
                                    )
                                }
                                Switch(checked = vm.quickStopEnabled, onCheckedChange = vm::toggleQuickStop)
                            }
                            if (vm.quickStopEnabled) {
                                KTextField(
                                    value = vm.quickStopNote,
                                    onValueChange = vm::updateQuickStopNote,
                                    label = "What should the rider grab & where?",
                                    supportingText = "e.g. 1.5L Coke & ice at nearest sari-sari store",
                                    singleLine = false,
                                    minLines = 2,
                                )
                            }

                            HorizontalDivider(color = Line)

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Padala sa Balay (Send as gift)", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Text(
                                        "Surprise family in Monkayo via GCash.",
                                        fontSize = 12.sp,
                                        color = InkMuted,
                                    )
                                }
                                Switch(checked = vm.isGift, onCheckedChange = vm::toggleGift)
                            }
                            if (vm.isGift) {
                                KTextField(
                                    value = vm.giftSenderName,
                                    onValueChange = { vm.giftSenderName = it.take(120) },
                                    label = "From (your name)",
                                )
                                KTextField(
                                    value = vm.giftMessage,
                                    onValueChange = { vm.giftMessage = it.take(300) },
                                    label = "Greeting note (optional)",
                                    singleLine = false,
                                    minLines = 2,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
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
private fun SummaryRow(label: String, centavos: Int) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.5.sp, color = InkMuted, modifier = Modifier.weight(1f))
        Money(centavos.toLong(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Ink))
    }
}

@Composable
private fun PaymentOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Paper,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) Dahon else Line,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { this.selected = selected },
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) SuccessTint else Canvas),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) SuccessInk else InkMuted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(subtitle, fontSize = 12.sp, color = InkMuted)
            }
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) SuccessInk else InkMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
