package ph.kuhadala.app.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import ph.kuhadala.app.data.remote.AppJson

@Serializable
data class CartItem(
    val productId: String,
    val name: String,
    val unitPriceCentavos: Int,
    val imageUrl: String? = null,
    val quantity: Int,
    val maxQuantity: Int = 99,
) {
    val lineTotalCentavos: Long get() = unitPriceCentavos.toLong() * quantity
}

@Serializable
data class Cart(
    val storeId: String? = null,
    val storeName: String? = null,
    val items: List<CartItem> = emptyList(),
) {
    val itemCount: Int get() = items.sumOf { it.quantity }
    /** Estimate only; the server recalculates totals at checkout. */
    val estimatedSubtotalCentavos: Long get() = items.sumOf { it.lineTotalCentavos }
    val isEmpty: Boolean get() = items.isEmpty()
}

sealed interface AddToCartResult {
    data object Added : AddToCartResult
    /** The cart holds items from another store; the caller should ask before replacing it. */
    data class DifferentStore(val currentStoreName: String) : AddToCartResult
}

/** A single-store cart, persisted so it survives process death. Cleared on logout. */
class CartStore(context: Context) {
    private val prefs = context.getSharedPreferences("kuhadala_cart", Context.MODE_PRIVATE)
    private val _cart = MutableStateFlow(load())
    val cart: StateFlow<Cart> = _cart.asStateFlow()

    fun add(storeId: String, storeName: String, item: CartItem, replaceOtherStore: Boolean = false): AddToCartResult {
        val current = _cart.value
        if (!current.isEmpty && current.storeId != storeId && !replaceOtherStore) {
            return AddToCartResult.DifferentStore(current.storeName ?: "another store")
        }
        _cart.update { cart ->
            val base = if (cart.storeId == storeId) cart else Cart(storeId, storeName)
            val existing = base.items.find { it.productId == item.productId }
            val items = if (existing != null) {
                base.items.map {
                    if (it.productId == item.productId) {
                        it.copy(quantity = (it.quantity + item.quantity).coerceAtMost(item.maxQuantity), maxQuantity = item.maxQuantity,
                            unitPriceCentavos = item.unitPriceCentavos)
                    } else it
                }
            } else {
                base.items + item.copy(quantity = item.quantity.coerceIn(1, item.maxQuantity))
            }
            base.copy(storeName = storeName, items = items)
        }
        persist()
        return AddToCartResult.Added
    }

    fun setQuantity(productId: String, quantity: Int) {
        _cart.update { cart ->
            val items = cart.items.mapNotNull {
                if (it.productId != productId) it else if (quantity <= 0) null else it.copy(quantity = quantity.coerceAtMost(it.maxQuantity))
            }
            if (items.isEmpty()) Cart() else cart.copy(items = items)
        }
        persist()
    }

    fun remove(productId: String) = setQuantity(productId, 0)

    fun clear() {
        _cart.value = Cart()
        persist()
    }

    private fun persist() = prefs.edit { putString(KEY, AppJson.encodeToString(Cart.serializer(), _cart.value)) }

    private fun load(): Cart = prefs.getString(KEY, null)
        ?.let { runCatching { AppJson.decodeFromString(Cart.serializer(), it) }.getOrNull() }
        ?: Cart()

    private companion object {
        const val KEY = "cart"
    }
}
