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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.data.local.AddToCartResult
import ph.kuhadala.app.data.local.CartItem
import ph.kuhadala.app.data.local.CartStore
import ph.kuhadala.app.data.remote.CatalogProductDto
import ph.kuhadala.app.data.remote.StoreDetailDto
import ph.kuhadala.app.data.remote.StoreSummaryDto
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.ListCard
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.SectionHeader
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusPalette

// ---------------------------------------------------------------------------
// Store list
// ---------------------------------------------------------------------------

class StoresViewModel(repo: CustomerRepository) : LoadViewModel<List<StoreSummaryDto>>({ repo.stores() })

@Composable
fun StoresScreen(onOpenStore: (String) -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { StoresViewModel(it.customerRepository) }
    var query by rememberSaveable { mutableStateOf("") }
    KScreen(
        title = "Kuhadala",
        subtitle = "Poblacion, Monkayo",
        onNotifications = onNotifications,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { stores ->
            val filtered = stores.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search stores") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                    )
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.Filled.Storefront,
                            if (stores.isEmpty()) "No stores yet" else "No matching stores",
                            if (stores.isEmpty()) "Participating stores in Poblacion will appear here." else "Try a different name.",
                        )
                    }
                }
                items(filtered, key = { it.id }) { store -> StoreCard(store) { onOpenStore(store.id) } }
            }
        }
    }
}

@Composable
private fun StoreCard(store: StoreSummaryDto, onClick: () -> Unit) {
    ListCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProductImage(store.logoUrl, contentDescription = null, size = 56.dp)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(store.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                store.description?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (store.isOpen) Pill("Open", StatusPalette.delivered) else Pill("Closed", StatusPalette.neutral)
            Text(
                listOfNotNull(store.operatingHours, "${store.productCount} items").joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Store menu
// ---------------------------------------------------------------------------

data class StoreMenu(val store: StoreDetailDto, val products: List<CatalogProductDto>)

class StoreDetailViewModel(
    storeId: String,
    repo: CustomerRepository,
    private val cart: CartStore,
) : LoadViewModel<StoreMenu>({
    kotlinx.coroutines.coroutineScope {
        val store = async { repo.store(storeId) }
        val products = async { repo.products(storeId) }
        store.await().mapCatching { StoreMenu(it, products.await().getOrThrow()) }
    }
}) {
    var pendingReplace by mutableStateOf<Pair<CatalogProductDto, String>?>(null)

    fun add(product: CatalogProductDto, replace: Boolean = false) {
        val menu = (state as? ph.kuhadala.app.ui.common.UiState.Success)?.data ?: return
        val item = CartItem(product.id, product.name, product.priceCentavos, product.imageUrl, 1, product.maxQuantity)
        when (val r = cart.add(menu.store.id, menu.store.name, item, replaceOtherStore = replace)) {
            AddToCartResult.Added -> message = UserMessage("Added ${product.name}")
            is AddToCartResult.DifferentStore -> pendingReplace = product to r.currentStoreName
        }
    }
}

@Composable
fun StoreDetailScreen(storeId: String, onBack: () -> Unit, onViewCart: () -> Unit) {
    val container = LocalAppContainer.current
    val vm = appViewModel(key = storeId) { StoreDetailViewModel(storeId, it.customerRepository, it.cartStore) }
    val cart by container.cartStore.cart.collectAsStateWithLifecycle()
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val menu = (vm.state as? ph.kuhadala.app.ui.common.UiState.Success)?.data

    KScreen(
        title = menu?.store?.name ?: "Store",
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            if (!cart.isEmpty && cart.storeId == storeId) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                    Box(Modifier.navigationBarsPadding().padding(Spacing.lg)) {
                        PrimaryButton(
                            "View cart · ${cart.itemCount} item${if (cart.itemCount == 1) "" else "s"} · ${formatPeso(cart.estimatedSubtotalCentavos)}",
                            onViewCart,
                            icon = Icons.Filled.ShoppingCart,
                        )
                    }
                }
            }
        },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            val store = data.store
            val categories = store.categories
            val visible = data.products.filter { category == null || it.categoryId == category }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        store.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (store.isOpen) Pill("Open now", StatusPalette.delivered) else Pill("Closed", StatusPalette.neutral)
                            store.operatingHours?.let {
                                Spacer(Modifier.width(Spacing.sm))
                                Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        store.addressLine?.let {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!store.isOpen) {
                            Spacer(Modifier.height(Spacing.xs))
                            InfoBanner("This store is closed right now. You can browse, but ordering is paused.", Icons.Filled.Info)
                        }
                    }
                }
                if (categories.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), contentPadding = PaddingValues(vertical = Spacing.xs)) {
                            item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All") }) }
                            items(categories, key = { it.id }) { c ->
                                FilterChip(selected = category == c.id, onClick = { category = c.id }, label = { Text(c.name) })
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item { EmptyState(Icons.Filled.Storefront, "No items here yet", "This store hasn't added products to this category.") }
                }
                var lastCategory: String? = "__none__"
                visible.forEach { product ->
                    if (category == null && product.categoryName != lastCategory) {
                        lastCategory = product.categoryName
                        item(key = "header-${product.categoryName}") { SectionHeader(product.categoryName ?: "Other items") }
                    }
                    item(key = product.id) {
                        val inCart = cart.items.find { it.productId == product.id && cart.storeId == storeId }?.quantity ?: 0
                        ProductRow(product, storeOpen = store.isOpen, inCart = inCart, onAdd = { vm.add(product) })
                    }
                }
                item { Spacer(Modifier.height(Spacing.xl)) }
            }
        }
    }

    vm.pendingReplace?.let { (product, currentStore) ->
        ConfirmDialog(
            title = "Start a new cart?",
            message = "Your cart has items from $currentStore. Orders are placed one store at a time, so adding this will clear that cart.",
            confirmLabel = "Start new cart",
            onConfirm = {
                vm.pendingReplace = null
                vm.add(product, replace = true)
            },
            onDismiss = { vm.pendingReplace = null },
        )
    }
}

@Composable
private fun ProductRow(product: CatalogProductDto, storeOpen: Boolean, inCart: Int, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        ProductImage(product.imageUrl, contentDescription = product.name, size = 76.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(product.name, style = MaterialTheme.typography.titleMedium)
            product.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Money(product.priceCentavos, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(Spacing.sm))
        when {
            !product.isAvailable -> Pill("Sold out", StatusPalette.neutral)
            else -> androidx.compose.material3.FilledTonalButton(
                onClick = onAdd,
                enabled = storeOpen && inCart < product.maxQuantity,
                shape = MaterialTheme.shapes.medium,
            ) { Text(if (inCart > 0) "Add · $inCart" else "Add") }
        }
    }
}
