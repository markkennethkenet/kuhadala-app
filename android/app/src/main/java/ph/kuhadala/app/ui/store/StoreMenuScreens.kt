package ph.kuhadala.app.ui.store

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.core.centavosToInput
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

    KScreen(
        title = "Menu",
        onNotifications = onNotifications,
        actions = { IconButton(onClick = onCategories) { Icon(Icons.Filled.Category, contentDescription = "Manage categories") } },
        message = vm.message,
        onMessageShown = { vm.message = null },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add product") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { products ->
            if (products.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Filled.RestaurantMenu, "Your menu is empty", "Add the products customers can order from you.", actionLabel = "Add product", onAction = onAdd)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, bottom = 96.dp)) {
                    var lastCategory: String? = "__none__"
                    products.forEach { p ->
                        if (p.categoryName != lastCategory) {
                            lastCategory = p.categoryName
                            item(key = "h-${p.categoryName}") { SectionHeader(p.categoryName ?: "Uncategorized") }
                        }
                        item(key = p.id) {
                            ProductListRow(p, onClick = { onEdit(p.id) }, onToggle = { vm.setAvailable(p, it) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
        Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            androidx.compose.material3.Surface(onClick = onClick, color = MaterialTheme.colorScheme.background) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductImage(p.imageUrl, contentDescription = null, name = p.name, size = 56.dp)
                    Spacer(Modifier.width(Spacing.md))
                    Column {
                        Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Money(p.priceCentavos, style = MaterialTheme.typography.bodyMedium)
                        val stock = when {
                            p.stockQuantity == null -> null
                            p.stockQuantity == 0 -> "Out of stock"
                            else -> "${p.stockQuantity} in stock"
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            if (!p.isAvailable) Pill("Sold out", StatusPalette.neutral)
                            stock?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(checked = p.isAvailable, onCheckedChange = onToggle)
            Text(if (p.isAvailable) "Available" else "Hidden", style = MaterialTheme.typography.labelSmall)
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

    fun uploadImage(context: android.content.Context, uri: Uri) {
        val p = product ?: return
        uploading = true
        viewModelScope.launch {
            runCatching { ImageCompressor.compress(context, uri) }
                .onSuccess { bytes ->
                    repo.uploadProductImage(p.id, bytes)
                        .onSuccess { product = it; message = UserMessage("Photo updated") }
                        .onFailure { message = UserMessage(it.userMessage, isError = true) }
                }
                .onFailure { message = UserMessage("Couldn't read that photo. Try another one.", isError = true) }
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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.uploadImage(context, it) } }
    LaunchedEffect(vm.done) { if (vm.done) onDone() }

    KScreen(
        title = if (vm.product == null) "New product" else "Edit product",
        onBack = onDone,
        message = vm.message,
        onMessageShown = { vm.message = null },
        actions = {
            if (vm.product != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Remove product") }
        },
    ) {
        when {
            vm.loading -> LoadingState()
            vm.loadError != null -> RetryRow(vm.loadError!!, vm::load)
            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                SectionCard(title = "Photo") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProductImage(vm.product?.imageUrl, contentDescription = "Product photo", name = vm.name.ifBlank { "New product" }, size = 96.dp)
                        Spacer(Modifier.width(Spacing.lg))
                        Column(Modifier.weight(1f)) {
                            if (vm.product == null) {
                                Text("Save the product first, then add a photo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                SecondaryButton(
                                    if (vm.product?.imageUrl == null) "Add photo" else "Change photo",
                                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    icon = Icons.Filled.AddPhotoAlternate,
                                    loading = vm.uploading,
                                )
                            }
                        }
                    }
                }
                SectionCard(title = "Details") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        KTextField(vm.name, { vm.name = it }, "Product name", error = vm.errors["name"])
                        KTextField(vm.description, { vm.description = it }, "Description (optional)", singleLine = false, minLines = 2)
                        KTextField(
                            vm.price, { vm.price = it }, "Price", prefix = "₱ ",
                            keyboardType = KeyboardType.Decimal, error = vm.errors["price"],
                        )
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
                SectionCard(title = "Availability") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Available to order", style = MaterialTheme.typography.bodyLarge)
                            Text("Turn off when it's sold out for the day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = vm.available, onCheckedChange = { vm.available = it })
                    }
                    Spacer(Modifier.height(Spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Track stock", style = MaterialTheme.typography.bodyLarge)
                            Text("Orders stop automatically when stock runs out.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = vm.trackStock, onCheckedChange = { vm.trackStock = it })
                    }
                    if (vm.trackStock) {
                        Spacer(Modifier.height(Spacing.sm))
                        KTextField(vm.stock, { vm.stock = it.filter(Char::isDigit).take(6) }, "Quantity in stock", keyboardType = KeyboardType.Number, error = vm.errors["stock"])
                    }
                }
                PrimaryButton(if (vm.product == null) "Add product" else "Save changes", vm::save, loading = vm.saving)
                Spacer(Modifier.height(Spacing.xl))
            }
        }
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
