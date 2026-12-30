package ph.kuhadala.app.ui.customer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.DangerButton
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.MapPinPickerDialog
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.RemoteImage
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette
import java.util.Locale

private val KuhaHeaderBg = Color(0xFFFBF8F3)
private val KuhaSurface = Color(0xFFFFFFFF)
private val KuhaRust = Color(0xFFF2651A)
private val KuhaPeachTint = Color(0xFFFFF1E6)
private val KuhaTabTrack = Color(0xFFF3EEE5)
private val KuhaBorder = Color(0xFFEDE6DA)
private val KuhaInk = Color(0xFF1A1D21)
private val KuhaMuted = Color(0xFF6B7078)
private val KuhaGuideBg = Color(0xFFFFF5DB)
private val KuhaGuideBorder = Color(0xFFF0DB9E)
private val KuhaGuideText = Color(0xFF7A4B00)

private data class KuhaRunCategory(
    val code: String,
    val label: String,
    val icon: ImageVector,
    val storeLabel: String,
    val storePlaceholder: String,
    val itemsLabel: String,
    val itemsPlaceholder: String,
)

private val KUHARUN_CATEGORIES = listOf(
    KuhaRunCategory(
        code = "PHARMACY",
        label = "Pharmacy",
        icon = Icons.Filled.LocalHospital,
        storeLabel = "Pharmacy name",
        storePlaceholder = "e.g. Mercury Drug",
        itemsLabel = "Medicines & dosage",
        itemsPlaceholder = "e.g. Biogesic 500 mg (10 tabs)",
    ),
    KuhaRunCategory(
        code = "PALENGKE",
        label = "Palengke",
        icon = Icons.Outlined.ShoppingBasket,
        storeLabel = "Market or stall name",
        storePlaceholder = "e.g. Monkayo Public Market",
        itemsLabel = "Items to buy",
        itemsPlaceholder = "e.g. 1kg bangus, 1/2kg sibuyas, kamatis",
    ),
    KuhaRunCategory(
        code = "GROCERY",
        label = "Grocery",
        icon = Icons.Outlined.ShoppingCart,
        storeLabel = "Store name",
        storePlaceholder = "e.g. Gaisano or local grocery",
        itemsLabel = "Items to buy",
        itemsPlaceholder = "e.g. 5kg rice, cooking oil, dishwashing liquid",
    ),
)

private val MONKAYO_BARANGAYS = listOf(
    "Poblacion",
    "Baylo",
    "San Jose",
    "Banlag",
)

private val MONKAYO_PHARMACIES = listOf(
    "Mercury Drug - Monkayo Poblacion",
    "Watsons Monkayo",
    "Daclan Pharmacy",
    "Maxi Pharmacy",
    "Rojon Pharmacy",
    "D and D Pharmacy",
    "Monkayo Northern Drug",
    "Fourmula 1 + Botika ng Bayan (F1+BNB)",
    "TGP (The Generics Pharmacy)",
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
    var barangayInput by mutableStateOf("")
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
        area = d.areas.find { it.id == d.defaultAreaId } ?: d.areas.firstOrNull()
        if (barangayInput.isBlank()) {
            barangayInput = MONKAYO_BARANGAYS.firstOrNull { it.equals(area?.barangay, ignoreCase = true) } ?: "Poblacion"
        }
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
            if (storeName.trim().length < 2) put("storeName", "Enter the store or pharmacy name")
            if (itemsText.trim().length < 3) put("itemsText", "List the items you want bought")
            if (budget == null || budget < 1000 || budget > 200_000) put("budget", "Enter an estimated budget between ₱10 and ₱2,000")
            if (deliveryLat == null || deliveryLng == null) put("mapPin", "Pin your exact location on the map")
            if (barangayInput.trim().length < 2) put("barangay", "Enter your barangay")
            if (addressLine.isBlank()) put("addressLine", "Enter your delivery address")
            if (contactName.isBlank()) put("contactName", "Enter receiver's name")
            if (!isValidPhMobile(contactPhone)) put("contactPhone", "Enter a mobile number like 09171234567")
        }
        if (errors.isNotEmpty() || submitting) return
        submitting = true
        val cleanBarangay = barangayInput.trim()
        val cleanAddress = addressLine.trim()
        val combinedAddress = if (cleanBarangay.isNotEmpty() && !cleanAddress.contains(cleanBarangay, ignoreCase = true)) {
            "$cleanAddress, Brgy. $cleanBarangay"
        } else {
            cleanAddress
        }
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
                        addressLine = combinedAddress,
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
                    UserMessage("KuhaRun ${created.requestNumber} sent, but photo failed to upload. Rider will contact you.")
                } else {
                    UserMessage("KuhaRun request ${created.requestNumber} sent! We're finding a rider.")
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
                    message = UserMessage("KuhaRun request cancelled.")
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm.message) {
        val m = vm.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m.text)
        vm.message = null
    }

    Scaffold(
        containerColor = KuhaSurface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (tab == 0 && vm.state is ph.kuhadala.app.ui.common.UiState.Success) {
                Surface(
                    color = KuhaSurface,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        HorizontalDivider(color = KuhaTabTrack)
                        Button(
                            onClick = { vm.submit { tab = 1 } },
                            enabled = !vm.submitting,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KuhaRust,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .height(52.dp),
                        ) {
                            if (vm.submitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(
                                    "Submit request",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        AsyncContent(
            state = vm.state,
            onRetry = vm::load,
            onRefresh = vm::refresh,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
        ) { data ->
            LaunchedEffect(Unit) { vm.fillDefaults(data) }
            Column(Modifier.fillMaxSize().background(KuhaSurface)) {
                // Warm Cream Header + Segmented Pill Tabs (Matches Figma)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(KuhaHeaderBg)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = KuhaSurface,
                            border = BorderStroke(1.dp, KuhaBorder),
                            modifier = Modifier.size(44.dp),
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = KuhaInk,
                                )
                            }
                        }
                        Column {
                            Text(
                                "KuhaRun",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = KuhaInk,
                                lineHeight = 28.sp,
                            )
                            Text(
                                "Buy for me",
                                fontSize = 13.sp,
                                color = KuhaMuted,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Segmented Tab Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(KuhaTabTrack)
                            .padding(4.dp),
                    ) {
                        KuhaTabButton(
                            label = "New request",
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        KuhaTabButton(
                            label = "My requests (${data.requests.size})",
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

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
                    val selectedCategory = KUHARUN_CATEGORIES.firstOrNull { it.code == vm.category } ?: KUHARUN_CATEGORIES.first()
                    val selectedSub = SUBSTITUTION_OPTIONS.firstOrNull { it.code == vm.substitutionPolicy } ?: SUBSTITUTION_OPTIONS.first()
                    val activeFee = vm.area?.pabiliFeeCentavos ?: data.serviceFeeCentavos
                    var showMapPicker by remember { mutableStateOf(false) }

                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // 1. Choose a category
                        Text(
                            "Choose a category",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = KuhaInk,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KUHARUN_CATEGORIES.forEach { opt ->
                                KuhaCategoryCard(
                                    option = opt,
                                    selected = vm.category == opt.code,
                                    onClick = { vm.category = opt.code },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        if (vm.category == "PHARMACY") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = KuhaGuideBg,
                                border = BorderStroke(1.dp, KuhaGuideBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = KuhaGuideText,
                                        modifier = Modifier.padding(top = 1.dp).size(18.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "Pharmacy guidelines",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = KuhaGuideText,
                                        )
                                        Text(
                                            "OTC medicines and valid prescriptions only. No regulated or prohibited drugs. Attach a clear photo of your reseta if needed. The rider will bring the official pharmacy receipt.",
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                            color = KuhaGuideText,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = KuhaTabTrack, modifier = Modifier.padding(vertical = 4.dp))

                        // 2. Where should the rider buy?
                        Text(
                            "Where should the rider buy?",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = KuhaInk,
                        )
                        if (vm.category == "PHARMACY") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Available pharmacies in Monkayo",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KuhaMuted,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    MONKAYO_PHARMACIES.forEach { pharmacy ->
                                        val selected = vm.storeName.equals(pharmacy, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) KuhaPeachTint else KuhaSurface,
                                            border = BorderStroke(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) KuhaRust else KuhaBorder,
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { vm.storeName = pharmacy },
                                        ) {
                                            Text(
                                                pharmacy,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) KuhaRust else KuhaInk,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        KuhaField(
                            label = selectedCategory.storeLabel,
                            required = true,
                            value = vm.storeName,
                            onValueChange = { vm.storeName = it },
                            placeholder = selectedCategory.storePlaceholder,
                            error = vm.errors["storeName"],
                        )
                        KuhaField(
                            label = "Store location / landmark",
                            optional = true,
                            value = vm.storeLocation,
                            onValueChange = { vm.storeLocation = it },
                            placeholder = "e.g. Near the public market",
                        )

                        Spacer(Modifier.height(2.dp))

                        // 3. What should the rider get?
                        Text(
                            "What should the rider get?",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = KuhaInk,
                        )
                        KuhaField(
                            label = selectedCategory.itemsLabel,
                            required = true,
                            value = vm.itemsText,
                            onValueChange = { vm.itemsText = it },
                            placeholder = selectedCategory.itemsPlaceholder,
                            singleLine = false,
                            minLines = 3,
                            error = vm.errors["itemsText"],
                        )

                        // Attach photo row card (Matches Figma)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = KuhaSurface,
                            border = BorderStroke(
                                1.dp,
                                if (vm.attachmentBytes != null) KuhaRust else KuhaBorder,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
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
                                        .background(KuhaPeachTint),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.PhotoCamera,
                                        contentDescription = null,
                                        tint = KuhaRust,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (vm.category == "PHARMACY") "Attach reseta / box photo" else "Attach item photo",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = KuhaInk,
                                    )
                                    Text(
                                        if (vm.attachmentBytes != null) "Photo attached · Tap to change" else "Optional",
                                        fontSize = 12.sp,
                                        color = if (vm.attachmentBytes != null) KuhaRust else KuhaMuted,
                                    )
                                }
                                if (vm.attachmentBytes != null) {
                                    IconButton(
                                        onClick = { vm.attachmentBytes = null },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = KuhaMuted)
                                    }
                                } else {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = "Add photo",
                                        tint = KuhaRust,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        // Out of stock selector
                        KuhaDropdown(
                            label = "If an item is out of stock",
                            options = SUBSTITUTION_OPTIONS,
                            selected = selectedSub,
                            labelOf = { it.label },
                            onSelect = { vm.substitutionPolicy = it.code },
                        )

                        HorizontalDivider(color = KuhaTabTrack, modifier = Modifier.padding(vertical = 4.dp))

                        // 4. Budget & Delivery details
                        Text(
                            "Budget & delivery details",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = KuhaInk,
                        )
                        KuhaField(
                            label = "Estimated item budget (₱)",
                            required = true,
                            value = vm.budgetPeso,
                            onValueChange = { vm.budgetPeso = it },
                            placeholder = "e.g. 250",
                            prefix = "₱ ",
                            keyboardType = KeyboardType.Decimal,
                            supportingText = "You pay the exact receipt amount + ${formatPeso(activeFee)} KuhaRun fee in cash.",
                            error = vm.errors["budget"],
                        )

                        // Pin on map row card (Required)
                        val isPinned = vm.deliveryLat != null && vm.deliveryLng != null
                        val mapPinError = vm.errors["mapPin"]
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = KuhaSurface,
                                border = BorderStroke(
                                    width = if (mapPinError != null || isPinned) 1.5.dp else 1.dp,
                                    color = when {
                                        mapPinError != null -> MaterialTheme.colorScheme.error
                                        isPinned -> KuhaRust
                                        else -> KuhaBorder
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
                                            .background(KuhaPeachTint),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.LocationOn,
                                            contentDescription = null,
                                            tint = KuhaRust,
                                            modifier = Modifier.size(20.dp),
                                        )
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
                                                color = KuhaInk,
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isPinned) StatusPalette.delivered.container else KuhaPeachTint,
                                            ) {
                                                Text(
                                                    if (isPinned) "Pinned" else "Required",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPinned) StatusPalette.delivered.content else KuhaRust,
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
                                            color = KuhaMuted,
                                        )
                                    }
                                }
                            }
                            if (mapPinError != null) {
                                Text(mapPinError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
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

                        KuhaDropdown(
                            label = "Barangay",
                            required = true,
                            options = MONKAYO_BARANGAYS,
                            selected = vm.barangayInput.takeIf { it in MONKAYO_BARANGAYS },
                            labelOf = { "Brgy. $it, Monkayo" },
                            onSelect = { chosen ->
                                vm.barangayInput = chosen
                                data.areas.firstOrNull { it.barangay.equals(chosen, ignoreCase = true) }?.let { vm.area = it }
                            },
                            error = vm.errors["barangay"],
                        )
                        KuhaField(
                            label = "Street / purok / house no.",
                            required = true,
                            value = vm.addressLine,
                            onValueChange = { vm.addressLine = it },
                            placeholder = "e.g. Purok 5, Mabini Street",
                            error = vm.errors["addressLine"],
                        )
                        KuhaField(
                            label = "Delivery landmark",
                            optional = true,
                            value = vm.landmark,
                            onValueChange = { vm.landmark = it },
                            placeholder = "e.g. Blue gate beside sari-sari store",
                        )
                        KuhaField(
                            label = "Receiver's name",
                            required = true,
                            value = vm.contactName,
                            onValueChange = { vm.contactName = it },
                            placeholder = "Full name",
                            error = vm.errors["contactName"],
                        )
                        KuhaField(
                            label = "Receiver's mobile",
                            required = true,
                            value = vm.contactPhone,
                            onValueChange = { vm.contactPhone = it },
                            placeholder = "09171234567",
                            keyboardType = KeyboardType.Phone,
                            error = vm.errors["contactPhone"],
                        )

                        Spacer(Modifier.height(12.dp))
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().background(KuhaHeaderBg),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (data.requests.isEmpty()) {
                            item {
                                EmptyState(
                                    Icons.Filled.ShoppingBag,
                                    "No KuhaRun requests yet",
                                    "Need something from a pharmacy, palengke, or store not listed yet? Send a KuhaRun rider.",
                                )
                            }
                        }
                        items(data.requests, key = { it.id }) { p ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = KuhaSurface,
                                border = BorderStroke(1.dp, KuhaBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            p.requestNumber,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = KuhaInk,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val colors = when (p.status) {
                                            "DELIVERED" -> StatusPalette.delivered
                                            "CANCELLED", "FAILED_DELIVERY" -> StatusPalette.declined
                                            else -> StatusPalette.pending
                                        }
                                        Pill(p.statusLabel, colors)
                                    }
                                    Spacer(Modifier.height(Spacing.xs))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            p.storeName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = KuhaInk,
                                            modifier = Modifier.weight(1f),
                                        )
                                        p.categoryLabel?.takeIf { p.category != "OTHER" }?.let {
                                            Pill(it, StatusPalette.delivered)
                                        }
                                    }
                                    Text(p.itemsText, style = MaterialTheme.typography.bodyMedium, color = KuhaMuted)
                                    p.substitutionPolicyLabel?.let {
                                        Text("If out of stock: $it", style = MaterialTheme.typography.bodySmall, color = KuhaMuted)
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
                                    Text(priceText, style = MaterialTheme.typography.labelLarge, color = KuhaRust, fontWeight = FontWeight.Bold)
                                    p.rider?.fullName?.let {
                                        Text(
                                            "Rider: $it${p.rider.phone?.let { ph -> " ($ph)" } ?: ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = KuhaInk,
                                        )
                                    }
                                    Text(formatTimestamp(p.createdAt), style = MaterialTheme.typography.bodySmall, color = KuhaMuted)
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
}

@Composable
private fun KuhaTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (selected) KuhaSurface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) KuhaRust else KuhaMuted,
            )
        }
    }
}

@Composable
private fun KuhaCategoryCard(
    option: KuhaRunCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) KuhaPeachTint else KuhaSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) KuhaRust else KuhaBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(KuhaRust),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                option.icon,
                contentDescription = option.label,
                tint = if (selected) KuhaRust else Color(0xFF6B625B),
                modifier = Modifier.size(22.dp),
            )
            Text(
                option.label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) KuhaRust else KuhaInk,
            )
        }
    }
}

@Composable
private fun KuhaField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    required: Boolean = false,
    optional: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    prefix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    supportingText: String? = null,
    error: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = KuhaInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                    append(label)
                }
                if (required) {
                    withStyle(SpanStyle(color = KuhaRust, fontWeight = FontWeight.Bold, fontSize = 13.sp)) {
                        append(" *")
                    }
                } else if (optional) {
                    withStyle(SpanStyle(color = KuhaMuted, fontWeight = FontWeight.Normal, fontSize = 12.5.sp)) {
                        append("  (optional)")
                    }
                }
            },
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = KuhaMuted, fontSize = 14.sp) },
            prefix = prefix?.let { { Text(it, color = KuhaInk, fontWeight = FontWeight.SemiBold) } },
            singleLine = singleLine,
            minLines = minLines,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = KuhaSurface,
                unfocusedContainerColor = KuhaSurface,
                focusedBorderColor = KuhaRust,
                unfocusedBorderColor = KuhaBorder,
                focusedTextColor = KuhaInk,
                unfocusedTextColor = KuhaInk,
                cursorColor = KuhaRust,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        } else if (supportingText != null) {
            Text(supportingText, fontSize = 12.sp, color = KuhaMuted)
        }
    }
}

@Composable
private fun <T> KuhaDropdown(
    label: String,
    options: List<T>,
    selected: T?,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    required: Boolean = false,
    error: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = KuhaInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                    append(label)
                }
                if (required) {
                    withStyle(SpanStyle(color = KuhaRust, fontWeight = FontWeight.Bold, fontSize = 13.sp)) {
                        append(" *")
                    }
                }
            },
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selected?.let(labelOf).orEmpty(),
                onValueChange = {},
                readOnly = true,
                placeholder = { Text("Select an option", color = KuhaMuted, fontSize = 14.sp) },
                trailingIcon = {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = KuhaMuted)
                },
                isError = error != null,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = KuhaSurface,
                    unfocusedContainerColor = KuhaSurface,
                    focusedBorderColor = KuhaRust,
                    unfocusedBorderColor = KuhaBorder,
                    focusedTextColor = KuhaInk,
                    unfocusedTextColor = KuhaInk,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = KuhaSurface,
            ) {
                options.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(labelOf(item), color = KuhaInk, fontSize = 14.sp) },
                        onClick = {
                            onSelect(item)
                            expanded = false
                        },
                    )
                }
            }
        }
        if (error != null) {
            Text(error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
    }
}
