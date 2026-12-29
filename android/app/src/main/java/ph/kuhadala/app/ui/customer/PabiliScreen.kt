package ph.kuhadala.app.ui.customer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.formatTimestamp
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.core.parsePesoToCentavos
import ph.kuhadala.app.data.remote.CreatePabiliRequest
import ph.kuhadala.app.data.remote.PabiliDeliveryRequest
import ph.kuhadala.app.data.remote.PabiliOrderDto
import ph.kuhadala.app.data.remote.ServiceAreaDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.DangerButton
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.MapPinPickerDialog
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.PillTabs
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.RemoteImage
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette
import java.util.Locale

private data class PabiliCategoryOption(val code: String, val label: String, val storeHint: String, val itemsHint: String)

private val PABILI_CATEGORIES = listOf(
    PabiliCategoryOption("PHARMACY", "💊 Pharmacy", "e.g. Mercury Drug, Rose Pharmacy, Generic Pharmacy", "e.g. Biogesic 500mg (10 tabs), Neozep, Vitamin C"),
    PabiliCategoryOption("PALENGKE", "🥬 Palengke", "e.g. Monkayo Public Market", "e.g. 1kg bangus, 1/2kg sibuyas, kamatis"),
    PabiliCategoryOption("GROCERY", "🛒 Grocery", "e.g. Gaisano, local grocery", "e.g. 5kg rice, cooking oil, dishwashing liquid"),
    PabiliCategoryOption("FOOD", "🍔 Food", "e.g. Any eatery or milk tea shop in Monkayo", "e.g. 2x Chicken Inasal, 1x Halo-Halo"),
    PabiliCategoryOption("OTHER", "📦 Other", "Any store in Monkayo, even if not listed yet", "Include quantities, flavors, or brand preferences"),
)

private data class SubstitutionOption(val code: String, val label: String)

private val SUBSTITUTION_OPTIONS = listOf(
    SubstitutionOption("CALL_ME", "Call me first"),
    SubstitutionOption("ALLOW_SUBSTITUTE", "Allow generic / pharmacist substitute"),
    SubstitutionOption("SKIP_ITEM", "Skip unavailable item"),
)

data class PabiliData(
    val requests: List<PabiliOrderDto>,
    val areas: List<ServiceAreaDto>,
    val serviceFeeCentavos: Int,
    val defaultAreaId: String?,
    val defaultAddress: String?,
    val defaultLandmark: String?,
    val defaultLat: Double?,
    val defaultLng: Double?,
    val defaultName: String?,
    val defaultPhone: String?,
)

class PabiliViewModel(private val repo: CustomerRepository) : LoadViewModel<PabiliData>({
    repo.myPabili().mapCatching { list ->
        val areas = repo.serviceAreas().getOrThrow()
        val profile = repo.profile().getOrNull()
        val fee = repo.appConfig().getOrNull()?.pabiliServiceFeeCentavos ?: 4500
        PabiliData(
            requests = list,
            areas = areas,
            serviceFeeCentavos = fee,
            defaultAreaId = profile?.defaultServiceAreaId,
            defaultAddress = profile?.defaultAddressLine,
            defaultLandmark = profile?.defaultLandmark,
            defaultLat = profile?.defaultLatitude,
            defaultLng = profile?.defaultLongitude,
            defaultName = profile?.fullName,
            defaultPhone = profile?.phone,
        )
    }
}) {
    var category by mutableStateOf("PHARMACY")
    var substitutionPolicy by mutableStateOf("CALL_ME")
    var attachmentBytes by mutableStateOf<ByteArray?>(null)
    var storeName by mutableStateOf("")
    var storeLocation by mutableStateOf("")
    var itemsText by mutableStateOf("")
    var budgetPeso by mutableStateOf("")
    var area by mutableStateOf<ServiceAreaDto?>(null)
    var addressLine by mutableStateOf("")
    var landmark by mutableStateOf("")
    var deliveryLat by mutableStateOf<Double?>(null)
    var deliveryLng by mutableStateOf<Double?>(null)
    var contactName by mutableStateOf("")
    var contactPhone by mutableStateOf("")
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var submitting by mutableStateOf(false)
        private set
    private var filled = false

    fun fillDefaults(d: PabiliData) {
        if (filled) return
        filled = true
        area = d.areas.find { it.id == d.defaultAreaId } ?: d.areas.singleOrNull()
        addressLine = d.defaultAddress.orEmpty()
        landmark = d.defaultLandmark.orEmpty()
        deliveryLat = d.defaultLat
        deliveryLng = d.defaultLng
        contactName = d.defaultName.orEmpty()
        contactPhone = d.defaultPhone.orEmpty()
    }

    fun submit(onCreated: () -> Unit) {
        val budget = parsePesoToCentavos(budgetPeso)
        errors = buildMap {
            if (storeName.trim().length < 2) put("storeName", "Enter the store or market name")
            if (itemsText.trim().length < 3) put("itemsText", "List the items you want bought")
            if (budget == null || budget < 1000 || budget > 200_000) put("budget", "Enter an estimated budget between ₱10 and ₱2,000")
            if (area == null) put("area", "Choose your barangay")
            if (addressLine.isBlank()) put("addressLine", "Enter your delivery address")
            if (contactName.isBlank()) put("contactName", "Enter receiver's name")
            if (!isValidPhMobile(contactPhone)) put("contactPhone", "Enter a mobile number like 09171234567")
        }
        if (errors.isNotEmpty() || submitting) return
        submitting = true
        viewModelScope.launch {
            repo.createPabili(
                CreatePabiliRequest(
                    storeName = storeName.trim(),
                    storeLocation = storeLocation.trim().ifEmpty { null },
                    itemsText = itemsText.trim(),
                    category = category,
                    substitutionPolicy = substitutionPolicy,
                    estimatedBudgetCentavos = budget!!,
                    delivery = PabiliDeliveryRequest(
                        serviceAreaId = area!!.id,
                        addressLine = addressLine.trim(),
                        landmark = landmark.trim().ifEmpty { null },
                        contactName = contactName.trim(),
                        contactPhone = contactPhone.trim(),
                        latitude = deliveryLat,
                        longitude = deliveryLng,
                    ),
                ),
            ).onSuccess { created ->
                val photo = attachmentBytes
                var uploadWarn = false
                if (photo != null) {
                    repo.uploadPabiliAttachment(created.id, photo).onFailure { uploadWarn = true }
                }
                storeName = ""
                storeLocation = ""
                itemsText = ""
                budgetPeso = ""
                attachmentBytes = null
                message = if (uploadWarn) {
                    UserMessage("Pabili ${created.requestNumber} sent, but photo failed to upload. Rider will contact you.")
                } else {
                    UserMessage("Pabili request ${created.requestNumber} sent! We're finding a rider.")
                }
                refreshSilently()
                onCreated()
            }.onFailure {
                message = UserMessage(it.userMessage, isError = true)
            }
            submitting = false
        }
    }

    fun cancel(id: String) {
        viewModelScope.launch {
            repo.cancelPabili(id, "Cancelled by customer")
                .onSuccess {
                    message = UserMessage("Pabili request cancelled.")
                    refreshSilently()
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }
}

@Composable
fun PabiliScreen(onBack: () -> Unit) {
    val vm = appViewModel { PabiliViewModel(it.customerRepository) }
    LiveRefresh(pollMillis = 15_000, onRefresh = vm::refreshSilently)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    KScreen(title = "Pabili (Buy for me)", onBack = onBack, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            LaunchedEffect(Unit) { vm.fillDefaults(data) }
            Column(Modifier.fillMaxSize()) {
                PillTabs(
                    listOf("New request", "My requests (${data.requests.size})"),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
                if (tab == 0) {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                        if (uri != null) {
                            scope.launch {
                                runCatching { ImageCompressor.compress(context, uri) }
                                    .onSuccess { vm.attachmentBytes = it }
                                    .onFailure { vm.message = UserMessage("Could not read that photo.", isError = true) }
                            }
                        }
                    }
                    val selectedCategory = PABILI_CATEGORIES.firstOrNull { it.code == vm.category } ?: PABILI_CATEGORIES.last()
                    val selectedSub = SUBSTITUTION_OPTIONS.firstOrNull { it.code == vm.substitutionPolicy } ?: SUBSTITUTION_OPTIONS.first()

                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        SectionCard(title = "What kind of Pasabuy?") {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                    items(PABILI_CATEGORIES, key = { it.code }) { opt ->
                                        FilterChip(
                                            selected = vm.category == opt.code,
                                            onClick = { vm.category = opt.code },
                                            label = { Text(opt.label) },
                                        )
                                    }
                                }
                                if (vm.category == "PHARMACY") {
                                    InfoBanner(
                                        "OTC medicines & valid prescriptions only (no regulated/prohibited drugs). Attach a clear photo of your reseta if needed — the rider will bring the official pharmacy receipt.",
                                        Icons.Filled.Info,
                                    )
                                }
                            }
                        }
                        SectionCard(title = "Where should the rider buy?") {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                KTextField(
                                    vm.storeName, { vm.storeName = it },
                                    if (vm.category == "PHARMACY") "Pharmacy name *" else "Store or market name *",
                                    supportingText = selectedCategory.storeHint,
                                    error = vm.errors["storeName"],
                                )
                                KTextField(vm.storeLocation, { vm.storeLocation = it }, "Store location / landmark (optional)")
                                KTextField(
                                    vm.itemsText, { vm.itemsText = it },
                                    if (vm.category == "PHARMACY") "Medicines & dosage *" else "What should we buy? *",
                                    singleLine = false, minLines = 3,
                                    supportingText = selectedCategory.itemsHint,
                                    error = vm.errors["itemsText"],
                                )
                                SelectField(
                                    "If an item is out of stock",
                                    SUBSTITUTION_OPTIONS,
                                    selectedSub,
                                    { it.label },
                                    { vm.substitutionPolicy = it.code },
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SecondaryButton(
                                        text = if (vm.attachmentBytes != null) {
                                            if (vm.category == "PHARMACY") "Change reseta / photo" else "Change item photo"
                                        } else {
                                            if (vm.category == "PHARMACY") "Attach reseta / box photo (optional)" else "Attach photo (optional)"
                                        },
                                        icon = Icons.Filled.AddAPhoto,
                                        onClick = {
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (vm.attachmentBytes != null) {
                                        DangerButton(
                                            text = "Remove",
                                            icon = Icons.Filled.Delete,
                                            onClick = { vm.attachmentBytes = null },
                                        )
                                    }
                                }
                                if (vm.attachmentBytes != null) {
                                    Text(
                                        "Photo attached — will be shown to your rider at the counter.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                val activePabiliFee = vm.area?.pabiliFeeCentavos ?: data.serviceFeeCentavos
                                KTextField(
                                    vm.budgetPeso, { vm.budgetPeso = it }, "Estimated item budget (₱) *",
                                    prefix = "₱ ", keyboardType = KeyboardType.Decimal,
                                    supportingText = "You pay the exact receipt amount + ${formatPeso(activePabiliFee)} Pabili fee in cash.",
                                    error = vm.errors["budget"],
                                )
                            }
                        }
                        SectionCard(title = "Delivery details") {
                            var showMapPicker by remember { mutableStateOf(false) }
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                SelectField(
                                    "Barangay",
                                    data.areas,
                                    vm.area,
                                    { "${it.barangay}, ${it.municipality} (${formatPeso(it.pabiliFeeCentavos ?: data.serviceFeeCentavos)} fee)" },
                                    { vm.area = it },
                                    error = vm.errors["area"],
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
                                KTextField(vm.addressLine, { vm.addressLine = it }, "Street / purok / house no.", error = vm.errors["addressLine"])
                                KTextField(vm.landmark, { vm.landmark = it }, "Landmark (optional)")
                                KTextField(vm.contactName, { vm.contactName = it }, "Receiver's name", error = vm.errors["contactName"])
                                KTextField(vm.contactPhone, { vm.contactPhone = it }, "Receiver's mobile", keyboardType = KeyboardType.Phone, error = vm.errors["contactPhone"])
                            }
                        }
                        val submitPabiliFee = vm.area?.pabiliFeeCentavos ?: data.serviceFeeCentavos
                        PrimaryButton(
                            "Submit Pabili (${formatPeso(submitPabiliFee)} fee)",
                            onClick = { vm.submit { tab = 1 } },
                            loading = vm.submitting,
                        )
                        Spacer(Modifier.height(Spacing.xl))
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        if (data.requests.isEmpty()) {
                            item {
                                EmptyState(
                                    Icons.Filled.ShoppingBag,
                                    "No Pabili requests yet",
                                    "Need something from a store that isn't listed yet? Request a rider to buy it for you.",
                                )
                            }
                        }
                        items(data.requests, key = { it.id }) { p ->
                            SectionCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.requestNumber, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    val colors = when (p.status) {
                                        "DELIVERED" -> StatusPalette.delivered
                                        "CANCELLED", "FAILED_DELIVERY" -> StatusPalette.declined
                                        else -> StatusPalette.pending
                                    }
                                    Pill(p.statusLabel, colors)
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.storeName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    p.categoryLabel?.takeIf { p.category != "OTHER" }?.let {
                                        Pill(it, StatusPalette.delivered)
                                    }
                                }
                                Text(p.itemsText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                p.substitutionPolicyLabel?.let {
                                    Text("If out of stock: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                p.attachmentImageUrl?.let { imgUrl ->
                                    Spacer(Modifier.height(Spacing.sm))
                                    RemoteImage(
                                        path = imgUrl,
                                        contentDescription = "Attached prescription or item photo",
                                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)),
                                    ) {}
                                }
                                Spacer(Modifier.height(Spacing.sm))
                                val priceText = if (p.actualItemsCentavos != null) {
                                    "Receipt ${formatPeso(p.actualItemsCentavos)} + ${formatPeso(p.serviceFeeCentavos)} fee = ${formatPeso(p.totalCentavos)}"
                                } else {
                                    "Est. budget ${formatPeso(p.estimatedBudgetCentavos)} + ${formatPeso(p.serviceFeeCentavos)} fee"
                                }
                                Text(priceText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                p.rider?.fullName?.let {
                                    Text("Rider: $it${p.rider.phone?.let { ph -> " ($ph)" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(formatTimestamp(p.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (p.status == "PENDING_DISPATCH") {
                                    Spacer(Modifier.height(Spacing.sm))
                                    DangerButton("Cancel request", { vm.cancel(p.id) }, icon = Icons.Filled.Cancel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
