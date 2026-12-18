package ph.kuhadala.app.data.repository

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import ph.kuhadala.app.data.remote.ApiService
import ph.kuhadala.app.data.remote.AssignRiderRequest
import ph.kuhadala.app.data.remote.AvailabilityRequest
import ph.kuhadala.app.data.remote.CategoryRequest
import ph.kuhadala.app.data.remote.CheckoutRequest
import ph.kuhadala.app.data.remote.CollectPaymentRequest
import ph.kuhadala.app.data.remote.CustomerProfileUpdate
import ph.kuhadala.app.data.remote.DeclineRequest
import ph.kuhadala.app.data.remote.DeliverRequest
import ph.kuhadala.app.data.remote.ProductAvailabilityUpdate
import ph.kuhadala.app.data.remote.ProductUpsertRequest
import ph.kuhadala.app.data.remote.StoreOpenUpdate
import ph.kuhadala.app.data.remote.StoreProfileUpdate
import ph.kuhadala.app.data.remote.apiCall
import ph.kuhadala.app.data.remote.apiCallUnit

/** Browsing stores and placing orders. */
class CustomerRepository(private val api: ApiService) {
    suspend fun serviceAreas() = apiCall { api.serviceAreas().items }
    suspend fun stores(query: String? = null) = apiCall { api.stores(query?.takeIf { it.isNotBlank() }).items }
    suspend fun store(id: String) = apiCall { api.store(id) }
    suspend fun products(storeId: String) = apiCall { api.storeProducts(storeId).items }
    suspend fun profile() = apiCall { api.customerProfile() }
    suspend fun updateProfile(update: CustomerProfileUpdate) = apiCall { api.updateCustomerProfile(update) }
    suspend fun preview(request: CheckoutRequest) = apiCall { api.previewOrder(request) }
    suspend fun placeOrder(idempotencyKey: String, request: CheckoutRequest) = apiCall { api.placeOrder(idempotencyKey, request) }
    suspend fun orders(scope: String) = apiCall { api.customerOrders(scope).items }
    suspend fun order(id: String) = apiCall { api.customerOrder(id) }
}

/** Store-owner operations, always scoped by the server to the signed-in owner's store. */
class StoreOwnerRepository(private val api: ApiService) {
    suspend fun profile() = apiCall { api.storeProfile() }
    suspend fun updateProfile(update: StoreProfileUpdate) = apiCall { api.updateStoreProfile(update) }
    suspend fun setOpen(open: Boolean) = apiCall { api.setStoreOpen(StoreOpenUpdate(open)) }
    suspend fun dashboard() = apiCall { api.storeDashboard() }

    suspend fun categories() = apiCall { api.storeCategories().items }
    suspend fun createCategory(name: String) = apiCall { api.createCategory(CategoryRequest(name)) }
    suspend fun renameCategory(id: String, name: String) = apiCall { api.renameCategory(id, CategoryRequest(name)) }
    suspend fun deleteCategory(id: String) = apiCallUnit { api.deleteCategory(id) }

    suspend fun products() = apiCall { api.storeProducts().items }
    suspend fun product(id: String) = apiCall { api.storeProduct(id) }
    suspend fun createProduct(body: ProductUpsertRequest) = apiCall { api.createProduct(body) }
    suspend fun updateProduct(id: String, body: ProductUpsertRequest) = apiCall { api.updateProduct(id, body) }
    suspend fun setAvailability(id: String, available: Boolean) =
        apiCall { api.setProductAvailability(id, ProductAvailabilityUpdate(available)) }
    suspend fun deleteProduct(id: String) = apiCallUnit { api.deleteProduct(id) }
    suspend fun uploadProductImage(id: String, jpeg: ByteArray) = apiCall {
        val part = MultipartBody.Part.createFormData("image", "product.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
        api.uploadProductImage(id, part)
    }

    suspend fun orders(scope: String) = apiCall { api.storeOrders(scope).items }
    suspend fun order(id: String) = apiCall { api.storeOrder(id) }
    suspend fun accept(id: String) = apiCall { api.acceptOrder(id) }
    suspend fun decline(id: String, reason: String) = apiCall { api.declineOrder(id, DeclineRequest(reason)) }
    suspend fun markReady(id: String) = apiCall { api.markOrderReady(id) }
}

class DispatchRepository(private val api: ApiService) {
    suspend fun dashboard() = apiCall { api.dispatchDashboard() }
    suspend fun orders(scope: String? = null, status: String? = null) = apiCall { api.dispatchOrders(scope, status).items }
    suspend fun order(id: String) = apiCall { api.dispatchOrder(id) }
    suspend fun riders() = apiCall { api.dispatchRiders().items }
    suspend fun assign(orderId: String, riderId: String, reassign: Boolean) =
        apiCall { api.assignRider(orderId, AssignRiderRequest(riderId, reassign)) }
    suspend fun setRiderAvailability(riderId: String, available: Boolean) =
        apiCall { api.setRiderAvailability(riderId, AvailabilityRequest(if (available) "AVAILABLE" else "OFF_DUTY")) }
}

class RiderRepository(private val api: ApiService) {
    suspend fun profile() = apiCall { api.riderProfile() }
    suspend fun setAvailable(available: Boolean) =
        apiCall { api.setOwnAvailability(AvailabilityRequest(if (available) "AVAILABLE" else "OFF_DUTY")) }
    suspend fun deliveries(scope: String) = apiCall { api.riderDeliveries(scope).items }
    suspend fun delivery(id: String) = apiCall { api.riderDelivery(id) }
    suspend fun acknowledge(id: String) = apiCall { api.acknowledgeDelivery(id) }
    suspend fun pickUp(id: String) = apiCall { api.pickUpDelivery(id) }
    suspend fun deliver(id: String, note: String?) = apiCall { api.completeDelivery(id, DeliverRequest(note?.takeIf { it.isNotBlank() })) }
    suspend fun collectPayment(id: String, amountCentavos: Int) = apiCall { api.collectPayment(id, CollectPaymentRequest(amountCentavos)) }
}
