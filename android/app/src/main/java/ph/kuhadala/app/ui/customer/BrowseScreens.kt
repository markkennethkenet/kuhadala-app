package ph.kuhadala.app.ui.customer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OutdoorGrill
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.RiceBowl
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import ph.kuhadala.app.R
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.data.local.AddToCartResult
import ph.kuhadala.app.data.local.CartItem
import ph.kuhadala.app.data.local.CartStore
import ph.kuhadala.app.data.remote.CatalogProductDto
import ph.kuhadala.app.data.remote.OrderSummaryDto
import ph.kuhadala.app.data.remote.StoreDetailDto
import ph.kuhadala.app.data.remote.StoreSummaryDto
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AddButton
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.LightStatusBarIcons
import ph.kuhadala.app.ui.components.MetaItem
import ph.kuhadala.app.ui.components.Money
import ph.kuhadala.app.ui.components.NotificationBell
import ph.kuhadala.app.ui.components.Pill
import ph.kuhadala.app.ui.components.ProductImage
import ph.kuhadala.app.ui.components.QuantityStepper
import ph.kuhadala.app.ui.components.StoreCover
import ph.kuhadala.app.ui.theme.DahonDeep
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.ForestGreen
import ph.kuhadala.app.ui.theme.ManggaTint
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusColors

private const val DEFAULT_PLACE = "Poblacion, Monkayo"

fun deliveryFeeLabel(centavos: Int) = if (centavos == 0) "Free delivery" else "${formatPeso(centavos)} delivery"

// ---------------------------------------------------------------------------
// Home: modern food-delivery layout (curved hero, categories, carousels, shelves)
// ---------------------------------------------------------------------------

data class FeaturedShelf(
    val store: StoreSummaryDto,
    val products: List<CatalogProductDto>,
)

data class HomeData(
    val stores: List<StoreSummaryDto>,
    val featuredShelves: List<FeaturedShelf>,
    val deliverTo: String,
    val deliveryFeeCentavos: Int?,
    val activeOrders: List<OrderSummaryDto>,
    val favoriteIds: Set<String> = emptySet(),
)

private data class QuickCategory(val label: String, val keyword: String, val icon: ImageVector, val tint: Color, val iconTint: Color)

private val QUICK_CATEGORIES = listOf(
    QuickCategory("All", "", Icons.Filled.Storefront, Color(0xFFFFF0E8), Color(0xFFF24D16)),
    QuickCategory("Favorites", "__FAV__", Icons.Filled.Favorite, Color(0xFFFFE4E6), Color(0xFFE11D48)),
    QuickCategory("Ulam", "ulam", Icons.Filled.Restaurant, Color(0xFFFFF0CC), Color(0xFF9A5B00)),
    QuickCategory("Breads", "bread", Icons.Filled.BakeryDining, Color(0xFFFFE7D9), Color(0xFFA84300)),
    QuickCategory("Grill", "grill", Icons.Filled.OutdoorGrill, Color(0xFFFDE8E7), Color(0xFFC0312B)),
    QuickCategory("Drinks", "drink", Icons.Filled.LocalCafe, Color(0xFFE1F2FA), Color(0xFF006494)),
    QuickCategory("Rice", "rice", Icons.Filled.RiceBowl, Color(0xFFEDE6FF), Color(0xFF5A32A3)),
)

class StoresViewModel(private val repo: CustomerRepository) : LoadViewModel<HomeData>({
    coroutineScope {
        val stores = async { repo.stores() }
        val areas = async { repo.serviceAreas() }
        val profile = async { repo.profile() }
        val orders = async { repo.orders("active") }
        val favs = async { repo.favoriteStoreIds() }
        stores.await().map { list ->
            val areaList = areas.await().getOrNull().orEmpty()
            val me = profile.await().getOrNull()
            val area = areaList.find { it.id == me?.defaultServiceAreaId } ?: areaList.singleOrNull()
            val place = area?.let { "${it.barangay}, ${it.municipality}" } ?: DEFAULT_PLACE
            // Load dishes for the top 2 open stores to populate the home showcase shelves.
            val shelves = list.filter { it.isOpen }.take(2).map { store ->
                async {
                    val items = repo.products(store.id).getOrNull().orEmpty().filter { it.isAvailable }
                    FeaturedShelf(store, items.take(8))
                }
            }.map { it.await() }.filter { it.products.isNotEmpty() }

            HomeData(
                stores = list,
                featuredShelves = shelves,
                deliverTo = me?.defaultAddressLine?.takeIf { it.isNotBlank() }?.let { "$it, ${area?.barangay ?: "Poblacion"}" } ?: place,
                deliveryFeeCentavos = area?.deliveryFeeCentavos,
                activeOrders = orders.await().getOrNull().orEmpty(),
                favoriteIds = favs.await().getOrNull().orEmpty(),
            )
        }
    }
}) {
    var localFavorites by mutableStateOf<Set<String>?>(null)

    fun isFavorite(storeId: String, loaded: Set<String>): Boolean =
        (localFavorites ?: loaded).contains(storeId)

    fun toggleFavorite(storeId: String, loaded: Set<String>, scope: kotlinx.coroutines.CoroutineScope) {
        val current = localFavorites ?: loaded
        val adding = !current.contains(storeId)
        localFavorites = if (adding) current + storeId else current - storeId
        scope.launch {
            if (adding) repo.addFavorite(storeId) else repo.removeFavorite(storeId)
        }
    }
}

@Composable
fun StoresScreen(onOpenStore: (String) -> Unit, onOpenOrder: (String) -> Unit, onOpenPabili: () -> Unit, onNotifications: () -> Unit) {
    val vm = appViewModel { StoresViewModel(it.customerRepository) }
    LiveRefresh(onRefresh = vm::refreshSilently)
    LightStatusBarIcons()
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("") }
    val home = (vm.state as? UiState.Success)?.data
    val firstOpenStoreId = home?.stores?.firstOrNull { it.isOpen }?.id

    KScreen(
        title = "Kuhadala",
        message = vm.message,
        onMessageShown = { vm.message = null },
        header = {
            HomeHeader(
                deliverTo = home?.deliverTo ?: DEFAULT_PLACE,
                feeCentavos = home?.deliveryFeeCentavos,
                query = query,
                onQuery = { query = it },
                onNotifications = onNotifications,
                onStartOrdering = firstOpenStoreId?.let { id -> { onOpenStore(id) } },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val q = query.trim()
            val activeFilter = q.ifEmpty { selectedCategory }
            val matches = data.stores.filter { store ->
                when {
                    activeFilter.isEmpty() -> true
                    activeFilter == "__FAV__" -> vm.isFavorite(store.id, data.favoriteIds)
                    else -> {
                        val shelfMatch = data.featuredShelves.any { shelf ->
                            shelf.store.id == store.id && shelf.products.any {
                                it.name.contains(activeFilter, ignoreCase = true) ||
                                    it.categoryName?.contains(activeFilter, ignoreCase = true) == true
                            }
                        }
                        store.name.contains(activeFilter, ignoreCase = true) ||
                            store.description?.contains(activeFilter, ignoreCase = true) == true ||
                            shelfMatch
                    }
                }
            }
            val open = matches.filter { it.isOpen }
            val closed = matches.filterNot { it.isOpen }
            val showDiscovery = q.isEmpty() && selectedCategory.isEmpty()

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = Spacing.md, bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                if (q.isEmpty()) {
                    item(key = "service-pills") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            ServiceModePill("Food", selected = true, onClick = { selectedCategory = "" })
                            ServiceModePill("Grocery", selected = false, onClick = onOpenPabili)
                            ServiceModePill("Medicine", selected = false, onClick = onOpenPabili)
                        }
                    }
                    item(key = "categories") {
                        CategoryStrip(selectedCategory) { cat ->
                            selectedCategory = if (selectedCategory == cat) "" else cat
                        }
                    }
                    item(key = "pabili-banner") {
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            PabiliPromoCard(onClick = onOpenPabili)
                        }
                    }
                    items(data.activeOrders, key = { "order-${it.id}" }) { order ->
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            ActiveOrderStrip(order) { onOpenOrder(order.id) }
                        }
                    }
                }

                if (matches.isEmpty()) {
                    item(key = "empty") {
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            EmptyState(
                                Icons.Filled.Storefront,
                                if (data.stores.isEmpty()) "No stores yet" else "No stores match \"$activeFilter\"",
                                if (data.stores.isEmpty()) "Participating stores in Poblacion will appear here."
                                else "Try another category or clear your search to see every store.",
                            )
                        }
                    }
                }

                if (showDiscovery && open.isNotEmpty()) {
                    item(key = "popular-heading") {
                        SectionHeader("Popular stores", onSeeAll = { onOpenStore(open.first().id) })
                    }
                    item(key = "popular-carousel") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Spacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            items(open, key = { "pop-${it.id}" }) { store ->
                                CarouselStoreCard(store, data.deliveryFeeCentavos) { onOpenStore(store.id) }
                            }
                        }
                    }
                }

                if (showDiscovery && data.featuredShelves.isNotEmpty()) {
                    itemsIndexed(data.featuredShelves, key = { _, s -> "shelf-${s.store.id}" }) { index, shelf ->
                        FeaturedStoreShelf(
                            shelf = shelf,
                            feeCentavos = data.deliveryFeeCentavos,
                            tint = if (index % 2 == 0) DahonTint.copy(alpha = 0.55f) else ManggaTint.copy(alpha = 0.55f),
                            onOpenStore = { onOpenStore(shelf.store.id) },
                        )
                    }
                }

                if (open.isNotEmpty()) {
                    item(key = "all-open") {
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            ListHeading(
                                if (showDiscovery) "All open stores" else "Open now",
                                "${open.size} ${if (open.size == 1) "store" else "stores"}",
                            )
                        }
                    }
                    items(open, key = { it.id }) { store ->
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            StoreCard(
                                store = store,
                                feeCentavos = data.deliveryFeeCentavos,
                                isFavorite = vm.isFavorite(store.id, data.favoriteIds),
                                onToggleFavorite = { vm.toggleFavorite(store.id, data.favoriteIds, scope) },
                            ) { onOpenStore(store.id) }
                        }
                    }
                }

                if (closed.isNotEmpty()) {
                    item(key = "closed") {
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            ListHeading("Closed for now", null)
                        }
                    }
                    items(closed, key = { it.id }) { store ->
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            StoreCard(
                                store = store,
                                feeCentavos = data.deliveryFeeCentavos,
                                isFavorite = vm.isFavorite(store.id, data.favoriteIds),
                                onToggleFavorite = { vm.toggleFavorite(store.id, data.favoriteIds, scope) },
                            ) { onOpenStore(store.id) }
                        }
                    }
                }
            }
        }
    }
}

/** Calm, compact curved green header: delivery address, notification bell, and search pill. */
@Composable
private fun HomeHeader(
    deliverTo: String,
    feeCentavos: Int?,
    query: String,
    onQuery: (String) -> Unit,
    onNotifications: () -> Unit,
    onStartOrdering: (() -> Unit)?,
) {
    val headerShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = headerShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    deliverTo,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.offset(x = 10.dp)) { NotificationBell(onNotifications) }
            }
            Spacer(Modifier.height(Spacing.sm))
            SearchField(query, onQuery)
        }
    }
}

@Composable
private fun CategoryStrip(selectedKeyword: String, onSelect: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(QUICK_CATEGORIES, key = { it.label }) { cat ->
            val selected = selectedKeyword == cat.keyword
            Surface(
                onClick = { onSelect(cat.keyword) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(cat.label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
        if (onSeeAll != null) {
            Surface(
                onClick = onSeeAll,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "See all", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Wide rounded card used in the horizontal "Popular stores" carousel. */
@Composable
private fun CarouselStoreCard(store: StoreSummaryDto, feeCentavos: Int?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(284.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(138.dp)) {
            StoreCover(store.name, store.logoUrl, Modifier.fillMaxSize(), shape = RectangleShape)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            ) {
                Text(
                    "Open now",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Column(Modifier.padding(14.dp)) {
            Text(store.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                feeCentavos?.let { MetaItem(Icons.Filled.DeliveryDining, deliveryFeeLabel(it)) }
                MetaItem(Icons.Filled.RestaurantMenu, "${store.productCount} items")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = CircleShape, color = DahonTint) {
                    Text(
                        "Cash on delivery",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                store.minOrderCentavos?.takeIf { it > 0 }?.let { min ->
                    Surface(shape = CircleShape, color = ManggaTint) {
                        Text(
                            "Min. ${formatPeso(min)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Tinted showcase shelf with store header and horizontal scrollable dish cards. */
@Composable
private fun FeaturedStoreShelf(
    shelf: FeaturedShelf,
    feeCentavos: Int?,
    tint: Color,
    onOpenStore: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        shape = RoundedCornerShape(24.dp),
        color = tint,
    ) {
        Column(Modifier.padding(vertical = Spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StoreCover(shelf.store.name, shelf.store.logoUrl, Modifier.size(46.dp), shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(shelf.store.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subtitle = buildString {
                        feeCentavos?.let { append(deliveryFeeLabel(it)) }
                        shelf.store.minOrderCentavos?.takeIf { it > 0 }?.let {
                            if (isNotEmpty()) append(" · ")
                            append("Min. ${formatPeso(it)}")
                        }
                    }
                    if (subtitle.isNotEmpty()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    onClick = onOpenStore,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open ${shelf.store.name}", modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shelf.products, key = { it.id }) { product ->
                    DishShowcaseCard(product, onClick = onOpenStore)
                }
            }
        }
    }
}

@Composable
private fun DishShowcaseCard(product: CatalogProductDto, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(134.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(8.dp)) {
            ProductImage(
                product.imageUrl,
                contentDescription = product.name,
                size = 118.dp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.height(8.dp))
            Money(product.priceCentavos, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                product.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text("Search Kuhadala") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") } }
        } else null,
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ListHeading(title: String, trailing: String?) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ServiceModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) ForestGreen else MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun PabiliPromoCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFF6F4F0),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().height(152.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Right-side studio photo (extends cleanly behind the green curve so there's zero seam)
            Image(
                painter = painterResource(R.drawable.pabili_banner_photo),
                contentDescription = "KuhaRun groceries and medicine",
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.72f)
                    .fillMaxSize(),
            )
            // Curved Forest Green organic left panel (matching the reference banner)
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val curve = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.56f, 0f)
                    cubicTo(
                        w * 0.65f, h * 0.28f,
                        w * 0.60f, h * 0.78f,
                        w * 0.34f, h,
                    )
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = curve, color = ForestGreen)
            }
            // Left-side copy + crisp white "Order Now" pill button
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.58f)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "KuhaRun & Medicine\nDelivered Fast!",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pharmacy & palengke · From ₱45",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    contentColor = ForestGreen,
                ) {
                    Text(
                        "Order Now",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

/** Mango strip for an order that is still on its way; opens tracking. */
@Composable
private fun ActiveOrderStrip(order: OrderSummaryDto, onClick: () -> Unit) {
    val status = OrderStatus.from(order.status)
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.tertiary,
        contentColor = MaterialTheme.colorScheme.onTertiary,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(Modifier.padding(start = Spacing.md, end = Spacing.sm, top = Spacing.md, bottom = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(status?.icon ?: Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(status?.customerLabel ?: "Order in progress", style = MaterialTheme.typography.titleMedium)
                Text("${order.storeName}, ${order.orderNumber}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("Track", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun StoreCard(
    store: StoreSummaryDto,
    feeCentavos: Int?,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(136.dp)) {
            StoreCover(store.name, store.logoUrl, Modifier.fillMaxSize(), shape = RectangleShape)
            if (onToggleFavorite != null) {
                Surface(
                    onClick = onToggleFavorite,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.92f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            tint = if (isFavorite) Color(0xFFE11D48) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            if (!store.isOpen) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
                Pill(
                    "Closed now",
                    StatusColors(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onSurface),
                    Modifier.align(Alignment.Center),
                    icon = Icons.Filled.Schedule,
                )
            }
        }
        Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(store.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (store.ratingCount > 0 && store.ratingAverage != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFAA00), modifier = Modifier.size(16.dp))
                        Text(
                            "${store.ratingAverage} (${store.ratingCount})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            store.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                feeCentavos?.let { MetaItem(Icons.Filled.DeliveryDining, deliveryFeeLabel(it)) }
                MetaItem(Icons.Filled.RestaurantMenu, "${store.productCount} ${if (store.productCount == 1) "item" else "items"}")
                store.operatingHours?.let { MetaItem(Icons.Filled.Schedule, it, Modifier.weight(1f, fill = false)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Store menu
// ---------------------------------------------------------------------------

data class StoreMenu(val store: StoreDetailDto, val products: List<CatalogProductDto>, val deliveryFeeCentavos: Int?)

class StoreDetailViewModel(
    storeId: String,
    repo: CustomerRepository,
    private val cart: CartStore,
) : LoadViewModel<StoreMenu>({
    coroutineScope {
        val store = async { repo.store(storeId) }
        val products = async { repo.products(storeId) }
        val areas = async { repo.serviceAreas() }
        val profile = async { repo.profile() }
        store.await().mapCatching {
            val areaList = areas.await().getOrNull().orEmpty()
            val area = areaList.find { a -> a.id == profile.await().getOrNull()?.defaultServiceAreaId } ?: areaList.singleOrNull()
            StoreMenu(it, products.await().getOrThrow(), area?.deliveryFeeCentavos)
        }
    }
}) {
    var pendingReplace by mutableStateOf<Pair<CatalogProductDto, String>?>(null)

    fun add(product: CatalogProductDto, replace: Boolean = false) {
        val menu = (state as? UiState.Success)?.data ?: return
        val item = CartItem(product.id, product.name, product.priceCentavos, product.imageUrl, 1, product.maxQuantity)
        // No message on success: the stepper and the cart bar show the change (and the bar is announced).
        when (val r = cart.add(menu.store.id, menu.store.name, item, replaceOtherStore = replace)) {
            AddToCartResult.Added -> Unit
            is AddToCartResult.DifferentStore -> pendingReplace = product to r.currentStoreName
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StoreDetailScreen(storeId: String, onBack: () -> Unit, onViewCart: () -> Unit) {
    val container = LocalAppContainer.current
    val vm = appViewModel(key = storeId) { StoreDetailViewModel(storeId, it.customerRepository, it.cartStore) }
    val cart by container.cartStore.cart.collectAsStateWithLifecycle()
    val menu = (vm.state as? UiState.Success)?.data
    val listState = rememberLazyListState()
    // The pinned bar with the store name appears once the cover has scrolled away.
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex >= 2 } }

    KScreen(
        title = menu?.store?.name ?: "Store",
        message = vm.message,
        onMessageShown = { vm.message = null },
        header = { Spacer(Modifier.height(0.dp)) }, // An empty bar, so the cover draws under the status bar.
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { data ->
                StoreMenuList(
                    data = data,
                    listState = listState,
                    collapsed = collapsed,
                    quantityOf = { id -> if (cart.storeId == storeId) cart.items.find { it.productId == id }?.quantity ?: 0 else 0 },
                    onAdd = vm::add,
                    onRemoveOne = { p, q -> container.cartStore.setQuantity(p.id, q - 1) },
                    onBack = onBack,
                    bottomSpace = if (!cart.isEmpty && cart.storeId == storeId) 96.dp else Spacing.xl,
                )
            }
            AnimatedVisibility(!collapsed, enter = fadeIn(), exit = fadeOut()) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, Modifier.statusBarsPadding().padding(Spacing.md))
            }
            if (!cart.isEmpty && cart.storeId == storeId) {
                CartBar(cart.itemCount, cart.estimatedSubtotalCentavos, onViewCart, Modifier.align(Alignment.BottomCenter))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StoreMenuList(
    data: StoreMenu,
    listState: androidx.compose.foundation.lazy.LazyListState,
    collapsed: Boolean,
    quantityOf: (String) -> Int,
    onAdd: (CatalogProductDto) -> Unit,
    onRemoveOne: (CatalogProductDto, Int) -> Unit,
    onBack: () -> Unit,
    bottomSpace: androidx.compose.ui.unit.Dp,
) {
    val store = data.store
    val sections = remember(data) { data.products.groupBy { it.categoryName ?: "Other items" }.toList() }
    // Item indexes: 0 cover, 1 store info, 2 pinned bar, then a heading and the rows of each section.
    val headingIndex = remember(sections) {
        var next = 3
        sections.map { (_, products) -> next.also { next += 1 + products.size } }
    }
    val density = LocalDensity.current
    // Height of the pinned bar once collapsed: status bar, title row and the tabs.
    var tabsHeightPx by remember { mutableIntStateOf(0) }
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val pinnedHeightPx = statusBarPx + with(density) { 56.dp.roundToPx() } + tabsHeightPx
    // The current section is the last one whose heading has reached the pinned bar.
    // A tapped tab stays selected when the list ends before its section gets there.
    var tapped by remember { mutableStateOf<Int?>(null) }
    val selected by remember(headingIndex, pinnedHeightPx) {
        derivedStateOf {
            val visible = listState.layoutInfo.visibleItemsInfo
            val slack = with(density) { 8.dp.roundToPx() }
            val byScroll = headingIndex.indices.lastOrNull { i ->
                val h = headingIndex[i]
                h < listState.firstVisibleItemIndex || (visible.find { it.index == h }?.offset ?: Int.MAX_VALUE) <= pinnedHeightPx + slack
            } ?: 0
            val t = tapped
            val tappedVisible = t != null && visible.any { it.index == headingIndex[t] }
            if (t != null && tappedVisible && !listState.canScrollForward) t else byScroll
        }
    }
    val scope = rememberCoroutineScope()
    val paper = Color.White
    val sectionBand = Color(0xFFFAF6F2)
    val hairline = Color(0xFFF0EAE4)

    LazyColumn(Modifier.fillMaxSize().background(paper), state = listState, contentPadding = PaddingValues(bottom = bottomSpace)) {
        item(key = "cover") {
            Box(Modifier.fillMaxWidth().height(184.dp)) {
                StoreCover(store.name, store.logoUrl, Modifier.fillMaxSize(), shape = RectangleShape)
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp)
                        .background(paper, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                )
            }
        }
        item(key = "info") { StoreInfo(store, data.deliveryFeeCentavos) }
        stickyHeader(key = "bar") {
            Surface(color = paper, shadowElevation = if (collapsed) 3.dp else 0.dp) {
                Column {
                    if (collapsed) {
                        Row(Modifier.statusBarsPadding().height(56.dp).padding(end = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                            Text(store.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        // Menu heading + item count (Figma 3:46)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Menu",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "${data.products.size} ${if (data.products.size == 1) "item" else "items"}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (sections.size > 1) {
                        // Underline category tabs (Figma 3:49)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .onSizeChanged { tabsHeightPx = it.height + with(density) { 1.dp.roundToPx() } },
                        ) {
                            sections.forEachIndexed { i, (name, _) ->
                                CategoryTab(
                                    name = name,
                                    selected = i == selected,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    tapped = i
                                    scope.launch { listState.animateScrollToItem(headingIndex[i], -pinnedHeightPx) }
                                }
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = hairline)
                    }
                }
            }
        }
        if (sections.isEmpty()) {
            item { EmptyState(Icons.Filled.RestaurantMenu, "No dishes yet", "${store.name} hasn't added anything to order yet.") }
        }
        sections.forEach { (name, products) ->
            item(key = "h-$name") {
                // Soft tinted section header band (Figma 3:57)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(sectionBand)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .semantics { heading() },
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            itemsIndexed(products, key = { _, p -> p.id }) { idx, product ->
                val quantity = quantityOf(product.id)
                ProductRow(
                    product = product,
                    storeOpen = store.isOpen,
                    quantity = quantity,
                    showDivider = idx < products.lastIndex,
                    dividerColor = hairline,
                    onAdd = { onAdd(product) },
                    onRemoveOne = { onRemoveOne(product, quantity) },
                )
            }
        }
    }
}

@Composable
private fun StoreInfo(store: StoreDetailDto, feeCentavos: Int?) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
        Text(
            store.name,
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.semantics { heading() },
        )
        store.description?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(13.dp))
        // Single compact availability & payment pill bar (Figma 3:19)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = DahonTint,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                ) {
                    Row(
                        Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .background(
                                    if (store.isOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    CircleShape,
                                ),
                        )
                        Text(
                            if (store.isOpen) "Open now" else "Closed",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (store.isOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                feeCentavos?.let {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        Icon(Icons.Filled.DeliveryDining, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Text(
                            deliveryFeeLabel(it),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Text(
                        "Cash on delivery",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        store.operatingHours?.let { MetaItem(Icons.Filled.Schedule, it) }
        store.addressLine?.let {
            Spacer(Modifier.height(5.dp))
            MetaItem(Icons.Filled.LocationOn, it)
        }
        if (!store.isOpen) {
            Spacer(Modifier.height(Spacing.md))
            InfoBanner("This store is closed right now. You can look at the menu, but ordering is paused.", Icons.Filled.Info)
        }
    }
}

@Composable
private fun CategoryTab(name: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = modifier.semantics { if (selected) contentDescription = "$name, current section" },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 11.dp, bottom = 11.dp),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                    ),
            )
        }
    }
}

@Composable
private fun ProductRow(
    product: CatalogProductDto,
    storeOpen: Boolean,
    quantity: Int,
    showDivider: Boolean,
    dividerColor: Color,
    onAdd: () -> Unit,
    onRemoveOne: () -> Unit,
) {
    val soldOut = !product.isAvailable
    Column(Modifier.background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp).alpha(if (soldOut) 0.55f else 1f)) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                product.description?.let {
                    Spacer(Modifier.height(3.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Money(product.priceCentavos, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                if (soldOut) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text("Sold out today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            Box(Modifier.size(86.dp)) {
                ProductImage(
                    product.imageUrl,
                    contentDescription = product.name,
                    size = 84.dp,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.alpha(if (soldOut) 0.55f else 1f),
                )
                when {
                    soldOut -> Unit
                    quantity > 0 -> Surface(
                        shape = CircleShape,
                        shadowElevation = 3.dp,
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        QuantityStepper(
                            quantity = quantity,
                            onDecrease = onRemoveOne,
                            onIncrease = onAdd,
                            canIncrease = storeOpen && quantity < product.maxQuantity,
                            name = product.name,
                        )
                    }
                    else -> Surface(
                        onClick = onAdd,
                        enabled = storeOpen,
                        shape = CircleShape,
                        color = if (storeOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier.align(Alignment.BottomEnd).size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "+",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (storeOpen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 1.dp, color = dividerColor)
        }
    }
}

/** Floating cart summary on a store's menu. */
@Composable
fun CartBar(itemCount: Int, subtotalCentavos: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.navigationBarsPadding().padding(horizontal = Spacing.lg, vertical = Spacing.md).fillMaxWidth().height(60.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 22.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape)
                    .semantics { contentDescription = "$itemCount ${if (itemCount == 1) "item" else "items"}" },
                contentAlignment = Alignment.Center,
            ) {
                Text(itemCount.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiary)
            }
            Spacer(Modifier.width(Spacing.md))
            Text("View cart", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Money(subtotalCentavos, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp)) }
    }
}
