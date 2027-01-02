package ph.kuhadala.app.ui.store

import android.net.Uri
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.core.centavosToInput
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.core.parsePesoToCentavos
import ph.kuhadala.app.data.remote.CategoryDto
import ph.kuhadala.app.data.remote.ProductUpsertRequest
import ph.kuhadala.app.data.remote.StoreProductDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.StoreOwnerRepository
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.OnResumeEffect
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.ImageCropDialog
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.RetryRow
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.SectionHeader
import ph.kuhadala.app.ui.components.SelectField
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette

// ---------------------------------------------------------------------------
// Product list
// ---------------------------------------------------------------------------

class StoreProductsViewModel(private val repo: StoreOwnerRepository) : LoadViewModel<List<StoreProductDto>>({ repo.products() }) {
    fun setAvailable(product: StoreProductDto, available: Boolean) {
        val list = (state as? UiState.Success)?.data ?: return
        setData(list.map { if (it.id == product.id) it.copy(isAvailable = available) else it }) // optimistic
        viewModelScope.launch {
            repo.setAvailability(product.id, available)
                .onSuccess { updated ->
                    setData(((state as? UiState.Success)?.data ?: list).map { if (it.id == updated.id) updated else it })
                    message = UserMessage(if (available) "${product.name} is available" else "${product.name} marked sold out")
                }
                .onFailure {
                    setData(list)
                    message = UserMessage(it.userMessage, isError = true)
                }
        }
    }
}

@Composable
fun StoreProductsScreen(onAdd: () -> Unit, onEdit: (String) -> Unit, onCategories: () -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { StoreProductsViewModel(it.storeOwnerRepository) }
    OnResumeEffect { vm.refreshSilently() }
    var search by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }

    KScreen(
        title = "Menu",
        header = {
            StoreScreenHeader(
                eyebrow = "KUHADALA  /  MERCHANT",
                title = "Menu",
                onNotifications = onNotifications,
                extraActions = {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(StoreColors.CardBg)
                            .border(1.dp, StoreColors.Border, RoundedCornerShape(14.dp))
                            .clickable(onClick = onCategories),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = "Manage categories",
                            tint = StoreColors.InkPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
            )
        },
        containerColor = StoreColors.CanvasBg,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { products ->
            if (products.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(
                        Icons.Filled.RestaurantMenu,
                        "Your menu is empty",
                        "Add the products customers can order from you.",
                        actionLabel = "Add product",
                        onAction = onAdd,
                    )
                }
            } else {
                val categoryNames = remember(products) {
                    products.map { it.categoryName ?: "Uncategorized" }.distinct()
                }
                val filtered = remember(products, search, selectedCategory) {
                    val q = search.trim()
                    products.filter { p ->
                        val cat = p.categoryName ?: "Uncategorized"
                        (selectedCategory == null || cat == selectedCategory) &&
                            (q.isEmpty() || p.name.contains(q, ignoreCase = true))
                    }
                }
                val grouped = remember(filtered) {
                    filtered.groupBy { it.categoryName ?: "Uncategorized" }
                }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Search + Add product row
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = StoreColors.CardBg,
                                border = BorderStroke(1.dp, StoreColors.Border),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = StoreColors.InkSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (search.isEmpty()) {
                                            Text(
                                                text = "Search products",
                                                color = StoreColors.InkSecondary,
                                                fontSize = 13.5.sp,
                                            )
                                        }
                                        BasicTextField(
                                            value = search,
                                            onValueChange = { search = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = StoreColors.InkPrimary, fontSize = 13.5.sp),
                                            cursorBrush = SolidColor(StoreColors.Brand),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onAdd),
                                shape = RoundedCornerShape(14.dp),
                                color = StoreColors.Brand,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Add product",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    // Category filter pills
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                val allSelected = selectedCategory == null
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedCategory = null },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (allSelected) StoreColors.BrandTint else StoreColors.CardBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (allSelected) StoreColors.Brand.copy(alpha = 0.35f) else StoreColors.Border,
                                    ),
                                ) {
                                    Text(
                                        text = "All items",
                                        color = if (allSelected) StoreColors.BrandOnTint else StoreColors.InkSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            items(categoryNames) { cat ->
                                val selected = selectedCategory == cat
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedCategory = if (selected) null else cat },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) StoreColors.BrandTint else StoreColors.CardBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) StoreColors.Brand.copy(alpha = 0.35f) else StoreColors.Border,
                                    ),
                                ) {
                                    Text(
                                        text = cat,
                                        color = if (selected) StoreColors.BrandOnTint else StoreColors.InkSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (grouped.isEmpty()) {
                        item {
                            EmptyState(
                                Icons.Filled.RestaurantMenu,
                                "No matching products",
                                "Try a different search or category filter.",
                            )
                        }
                    } else {
                        grouped.forEach { (categoryName, itemsInCategory) ->
                            item(key = "cat-$categoryName") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    StoreSectionTitle(categoryName)
                                    StoreCard(padding = 0.dp) {
                                        itemsInCategory.forEachIndexed { idx, p ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = StoreColors.Border, thickness = 1.dp)
                                            }
                                            ProductListRow(
                                                p = p,
                                                onClick = { onEdit(p.id) },
                                                onToggle = { vm.setAvailable(p, it) },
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
}

@Composable
private fun ProductListRow(p: StoreProductDto, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProductImage(p.imageUrl, contentDescription = null, name = p.name, size = 50.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = p.name,
                color = StoreColors.InkPrimary,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val stockText = when {
                p.stockQuantity == null -> null
                p.stockQuantity == 0 -> "Out of stock"
                else -> "${p.stockQuantity} in stock"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatPeso(p.priceCentavos),
                    color = StoreColors.InkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (stockText != null) {
                    Text(
                        text = "· $stockText",
                        color = StoreColors.InkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                if (!p.isAvailable) {
                    StorePill(
                        text = "Sold out",
                        containerColor = StoreColors.ClosedBg,
                        contentColor = StoreColors.InkSecondary,
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StoreToggleSwitch(checked = p.isAvailable, onCheckedChange = onToggle)
            Text(
                text = if (p.isAvailable) "Available" else "Hidden",
                color = StoreColors.InkSecondary,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Product editor
// ---------------------------------------------------------------------------

class ProductEditorViewModel(private val productId: String?, private val repo: StoreOwnerRepository) : ViewModel() {
    var loading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var categories by mutableStateOf<List<CategoryDto>>(emptyList())
        private set
    var product by mutableStateOf<StoreProductDto?>(null)
        private set

    var name by mutableStateOf("")
    var description by mutableStateOf("")
    var price by mutableStateOf("")
    var category by mutableStateOf<CategoryDto?>(null)
    var available by mutableStateOf(true)
    var trackStock by mutableStateOf(false)
    var stock by mutableStateOf("")
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var saving by mutableStateOf(false)
        private set
    var uploading by mutableStateOf(false)
        private set
    var message by mutableStateOf<UserMessage?>(null)
    var done by mutableStateOf(false)
        private set

    val isNew get() = productId == null && product == null

    init { load() }

    fun load() {
        loading = true
        loadError = null
        viewModelScope.launch {
            val cats = repo.categories()
            val existing = productId?.let { repo.product(it) }
            cats.onSuccess { categories = it }
            val error = cats.exceptionOrNull() ?: existing?.exceptionOrNull()
            if (error != null) {
                loadError = error.userMessage
            } else {
                existing?.getOrNull()?.let(::fill)
            }
            loading = false
        }
    }

    private fun fill(p: StoreProductDto) {
        product = p
        name = p.name
        description = p.description.orEmpty()
        price = centavosToInput(p.priceCentavos)
        category = categories.find { it.id == p.categoryId }
        available = p.isAvailable
        trackStock = p.stockQuantity != null
        stock = p.stockQuantity?.toString().orEmpty()
    }

    fun save() {
        val centavos = parsePesoToCentavos(price)
        val stockQty = if (trackStock) stock.trim().toIntOrNull() else null
        errors = buildMap {
            if (name.isBlank()) put("name", "Enter a product name")
            if (centavos == null) put("price", "Enter a price like 85 or 85.50")
            if (trackStock && (stockQty == null || stockQty < 0)) put("stock", "Enter how many you have")
        }
        if (errors.isNotEmpty() || saving) return
        val body = ProductUpsertRequest(
            name = name.trim(),
            description = description.trim().ifEmpty { null },
            priceCentavos = centavos!!,
            categoryId = category?.id,
            isAvailable = available,
            stockQuantity = stockQty,
        )
        saving = true
        viewModelScope.launch {
            val current = product
            val result = if (current == null) repo.createProduct(body) else repo.updateProduct(current.id, body)
            result
                .onSuccess {
                    val wasNew = current == null
                    product = it
                    message = UserMessage(if (wasNew) "Product added. You can add a photo now." else "Product saved")
                    if (!wasNew) done = true
                }
                .onFailure { e ->
                    errors = (e as? ph.kuhadala.app.data.remote.ApiException)?.fieldErrors.orEmpty()
                        .mapKeys { if (it.key == "priceCentavos") "price" else it.key }
                    message = UserMessage(e.userMessage, isError = true)
                }
            saving = false
        }
    }

    fun uploadImageBytes(bytes: ByteArray) {
        val p = product ?: return
        if (uploading) return
        uploading = true
        viewModelScope.launch {
            repo.uploadProductImage(p.id, bytes)
                .onSuccess { product = it; message = UserMessage("Photo updated") }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            uploading = false
        }
    }

    fun delete() {
        val p = product ?: return
        saving = true
        viewModelScope.launch {
            repo.deleteProduct(p.id)
                .onSuccess { done = true }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            saving = false
        }
    }
}

@Composable
fun ProductEditorScreen(productId: String?, onDone: () -> Unit) {
    val vm = appViewModel(key = productId ?: "new") { ProductEditorViewModel(productId, it.storeOwnerRepository) }
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingPhotoUri = uri
    }
    LaunchedEffect(vm.done) { if (vm.done) onDone() }

    KScreen(
        title = if (vm.product == null) "New product" else "Edit product",
        header = {
            StoreBackHeader(
                title = if (vm.product == null) "New product" else "Edit product",
                onBack = onDone,
                trailing = if (vm.product != null) {
                    {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(StoreColors.CardBg)
                                .border(1.dp, StoreColors.Border, RoundedCornerShape(13.dp))
                                .clickable { confirmDelete = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Remove product",
                                tint = StoreColors.Danger,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                } else null,
            )
        },
        containerColor = StoreColors.CanvasBg,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            if (!vm.loading && vm.loadError == null) {
                Surface(
                    color = StoreColors.CardBg,
                    border = BorderStroke(1.dp, StoreColors.Border),
                ) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                        PrimaryButton(
                            text = if (vm.product == null) "Add product" else "Save changes",
                            onClick = vm::save,
                            loading = vm.saving,
                        )
                    }
                }
            }
        },
    ) {
        when {
            vm.loading -> LoadingState()
            vm.loadError != null -> RetryRow(vm.loadError!!, vm::load)
            else -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StoreCard(padding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ProductImage(
                            vm.product?.imageUrl,
                            contentDescription = "Product photo",
                            name = vm.name.ifBlank { "New product" },
                            size = 76.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Product photo",
                                color = StoreColors.InkPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (vm.product == null) {
                                Text(
                                    text = "Save the product first, then add a photo.",
                                    color = StoreColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                )
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(11.dp))
                                        .clickable(enabled = !vm.uploading) {
                                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                    shape = RoundedCornerShape(11.dp),
                                    color = StoreColors.BrandTint,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (vm.uploading) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = StoreColors.Brand)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.PhotoCamera,
                                                contentDescription = null,
                                                tint = StoreColors.BrandOnTint,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(
                                            text = if (vm.product?.imageUrl == null) "Add photo" else "Change photo",
                                            color = StoreColors.BrandOnTint,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                StoreCard(padding = 16.dp, contentSpacing = 10.dp) {
                    StoreSectionTitle("Product details")
                    KTextField(vm.name, { vm.name = it }, "Product name", error = vm.errors["name"])
                    KTextField(vm.description, { vm.description = it }, "Description (optional)", singleLine = false, minLines = 2)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            KTextField(
                                vm.price,
                                { vm.price = it },
                                "Price",
                                prefix = "₱ ",
                                keyboardType = KeyboardType.Decimal,
                                error = vm.errors["price"],
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            SelectField(
                                label = "Category",
                                options = listOf<CategoryDto?>(null) + vm.categories,
                                selected = vm.category,
                                optionLabel = { it?.name ?: "No category" },
                                onSelect = { vm.category = it },
                                placeholder = "No category",
                            )
                        }
                    }
                }

                StoreCard(padding = 16.dp, contentSpacing = 12.dp) {
                    StoreSectionTitle("Availability & stock")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Available to order", color = StoreColors.InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Turn off when sold out for the day.", color = StoreColors.InkSecondary, fontSize = 12.sp)
                        }
                        StoreToggleSwitch(checked = vm.available, onCheckedChange = { vm.available = it })
                    }
                    HorizontalDivider(color = StoreColors.Border, thickness = 1.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Track stock", color = StoreColors.InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Orders stop when stock runs out.", color = StoreColors.InkSecondary, fontSize = 12.sp)
                        }
                        StoreToggleSwitch(checked = vm.trackStock, onCheckedChange = { vm.trackStock = it })
                    }
                    if (vm.trackStock) {
                        KTextField(
                            vm.stock,
                            { vm.stock = it.filter(Char::isDigit).take(6) },
                            "Quantity in stock",
                            keyboardType = KeyboardType.Number,
                            error = vm.errors["stock"],
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    pendingPhotoUri?.let { uri ->
        ImageCropDialog(
            uri = uri,
            aspectRatio = 1f,
            title = "Crop food photo",
            onDismiss = { pendingPhotoUri = null },
            onCropped = { bytes ->
                pendingPhotoUri = null
                vm.uploadImageBytes(bytes)
            },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Remove ${vm.product?.name ?: "product"}?",
            message = "It will disappear from your menu. Past orders keep their records.",
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

// ---------------------------------------------------------------------------
// Categories
// ---------------------------------------------------------------------------

class StoreCategoriesViewModel(private val repo: StoreOwnerRepository) : LoadViewModel<List<CategoryDto>>({ repo.categories() }) {
    fun create(name: String, onDone: () -> Unit) = mutate({ repo.createCategory(name).map { } }, "Category added", onDone)
    fun rename(id: String, name: String, onDone: () -> Unit) = mutate({ repo.renameCategory(id, name).map { } }, "Category renamed", onDone)
    fun delete(id: String) = mutate({ repo.deleteCategory(id) }, "Category removed") {}

    private fun mutate(call: suspend () -> Result<Unit>, success: String, onDone: () -> Unit) {
        viewModelScope.launch {
            call()
                .onSuccess { message = UserMessage(success); onDone(); refreshSilently() }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
        }
    }
}

@Composable
fun StoreCategoriesScreen(onBack: () -> Unit) {
    val vm = appViewModel { StoreCategoriesViewModel(it.storeOwnerRepository) }
    var editing by remember { mutableStateOf<CategoryDto?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryDto?>(null) }

    KScreen(
        title = "Categories",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add category") })
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { cats ->
            if (cats.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Filled.Category, "No categories yet", "Group your menu, e.g. Ulam, Drinks, Desserts.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, bottom = 96.dp)) {
                    items(cats, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleSmall)
                                Text("${c.productCount} product${if (c.productCount == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { editing = c }) { Icon(Icons.Filled.Edit, contentDescription = "Rename ${c.name}") }
                            IconButton(onClick = { deleting = c }) { Icon(Icons.Filled.Delete, contentDescription = "Remove ${c.name}") }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (creating) NameDialog("New category", "", onDismiss = { creating = false }) { name -> vm.create(name) { creating = false } }
    editing?.let { c -> NameDialog("Rename category", c.name, onDismiss = { editing = null }) { name -> vm.rename(c.id, name) { editing = null } } }
    deleting?.let { c ->
        ConfirmDialog(
            title = "Remove ${c.name}?",
            message = "Its products stay on your menu as uncategorized.",
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = { vm.delete(c.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { KTextField(name, { name = it.take(60) }, "Name") },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
