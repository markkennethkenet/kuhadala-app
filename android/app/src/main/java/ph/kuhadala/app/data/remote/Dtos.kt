package ph.kuhadala.app.data.remote

import kotlinx.serialization.Serializable

// Wire models for the Kuhadala REST API (/api/v1). Field names match the JSON exactly.
// Money is always integer centavos; timestamps are ISO-8601 strings.

@Serializable
data class ItemsEnvelope<T>(val items: List<T>)

// ---------------------------------------------------------------------------
// Auth
// ---------------------------------------------------------------------------

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    val fullName: String,
    val phone: String? = null,
    val role: String,
)

@Serializable
data class TokensDto(val accessToken: String, val refreshToken: String, val expiresIn: Int)

@Serializable
data class AuthResponse(val user: UserDto, val tokens: TokensDto)

@Serializable
data class TokensEnvelope(val tokens: TokensDto)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class RegisterRequest(val fullName: String, val email: String, val phone: String, val password: String)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

@Serializable
data class SessionStoreDto(val id: String, val name: String, val isOpen: Boolean)

@Serializable
data class SessionRiderDto(val availability: String, val vehicleType: String, val plateNumber: String? = null)

@Serializable
data class SessionDto(
    val user: UserDto,
    val store: SessionStoreDto? = null,
    val rider: SessionRiderDto? = null,
)

// ---------------------------------------------------------------------------
// Catalog
// ---------------------------------------------------------------------------

@Serializable
data class ServiceAreaDto(
    val id: String,
    val barangay: String,
    val municipality: String,
    val province: String,
    val deliveryFeeCentavos: Int = 0,
)

@Serializable
data class StoreSummaryDto(
    val id: String,
    val name: String,
    val isOpen: Boolean,
    val description: String? = null,
    val addressLine: String? = null,
    val contactPhone: String? = null,
    val operatingHours: String? = null,
    val logoUrl: String? = null,
    val barangay: String? = null,
    val productCount: Int = 0,
)

@Serializable
data class CategoryDto(val id: String, val name: String, val productCount: Int = 0, val sortOrder: Int = 0)

@Serializable
data class StoreDetailDto(
    val id: String,
    val name: String,
    val isOpen: Boolean,
    val description: String? = null,
    val addressLine: String? = null,
    val contactPhone: String? = null,
    val operatingHours: String? = null,
    val logoUrl: String? = null,
    val barangay: String? = null,
    val categories: List<CategoryDto> = emptyList(),
)

@Serializable
data class CatalogProductDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val priceCentavos: Int,
    val imageUrl: String? = null,
    val isAvailable: Boolean,
    val maxQuantity: Int = 99,
    val categoryId: String? = null,
    val categoryName: String? = null,
)

// ---------------------------------------------------------------------------
// Customer
// ---------------------------------------------------------------------------

@Serializable
data class CustomerProfileDto(
    val id: String,
    val email: String,
    val fullName: String,
    val phone: String? = null,
    val defaultServiceAreaId: String? = null,
    val defaultServiceAreaName: String? = null,
    val defaultAddressLine: String? = null,
    val defaultLandmark: String? = null,
)

@Serializable
data class CustomerProfileUpdate(
    val fullName: String,
    val phone: String,
    val defaultServiceAreaId: String?,
    val defaultAddressLine: String?,
    val defaultLandmark: String?,
)

@Serializable
data class CheckoutItem(val productId: String, val quantity: Int)

@Serializable
data class DeliveryDetailsRequest(
    val serviceAreaId: String,
    val addressLine: String,
    val landmark: String?,
    val instructions: String?,
    val contactName: String,
    val contactPhone: String,
)

@Serializable
data class CheckoutRequest(
    val storeId: String,
    val items: List<CheckoutItem>,
    val delivery: DeliveryDetailsRequest,
)

@Serializable
data class QuoteLineDto(
    val productId: String,
    val productName: String,
    val unitPriceCentavos: Int,
    val quantity: Int,
    val lineTotalCentavos: Int,
)

@Serializable
data class QuoteDto(
    val items: List<QuoteLineDto>,
    val subtotalCentavos: Int,
    val deliveryFeeCentavos: Int,
    val totalCentavos: Int,
    val paymentMethod: String,
)

// ---------------------------------------------------------------------------
// Orders (shared by every role)
// ---------------------------------------------------------------------------

@Serializable
data class OrderSummaryDto(
    val id: String,
    val orderNumber: String,
    val status: String,
    val statusLabel: String,
    val createdAt: String,
    val updatedAt: String,
    val totalCentavos: Int,
    val storeId: String,
    val storeName: String,
    val customerName: String,
    val barangay: String,
    val deliveryAddressLine: String,
    val paymentStatus: String,
    val itemCount: Int,
    val riderId: String? = null,
    val riderName: String? = null,
    val assignmentStatus: String? = null,
)

@Serializable
data class OrderStoreDto(val id: String, val name: String, val addressLine: String? = null, val contactPhone: String? = null)

@Serializable
data class OrderCustomerDto(val id: String, val fullName: String, val phone: String? = null)

@Serializable
data class OrderDeliveryDto(
    val serviceArea: ServiceAreaDto,
    val addressLine: String,
    val landmark: String? = null,
    val instructions: String? = null,
    val contactName: String,
    val contactPhone: String,
)

@Serializable
data class OrderItemDto(
    val productId: String,
    val productName: String,
    val unitPriceCentavos: Int,
    val quantity: Int,
    val lineTotalCentavos: Int,
)

@Serializable
data class PaymentDto(
    val method: String,
    val status: String,
    val amountCentavos: Int,
    val collectedAt: String? = null,
    val collectedAmountCentavos: Int? = null,
)

@Serializable
data class OrderRiderDto(
    val id: String,
    val fullName: String? = null,
    val phone: String? = null,
    val vehicleType: String? = null,
    val plateNumber: String? = null,
    val assignmentStatus: String? = null,
    val assignedAt: String? = null,
    val acknowledgedAt: String? = null,
)

@Serializable
data class StatusHistoryDto(
    val fromStatus: String? = null,
    val toStatus: String,
    val toStatusLabel: String,
    val changedByName: String,
    val changedByRole: String,
    val note: String? = null,
    val createdAt: String,
)

@Serializable
data class OrderDetailDto(
    val id: String,
    val orderNumber: String,
    val status: String,
    val statusLabel: String,
    val createdAt: String,
    val updatedAt: String,
    val acceptedAt: String? = null,
    val readyAt: String? = null,
    val pickedUpAt: String? = null,
    val deliveredAt: String? = null,
    val declinedAt: String? = null,
    val declineReason: String? = null,
    val store: OrderStoreDto,
    val customer: OrderCustomerDto,
    val delivery: OrderDeliveryDto,
    val items: List<OrderItemDto>,
    val subtotalCentavos: Int,
    val deliveryFeeCentavos: Int,
    val totalCentavos: Int,
    val payment: PaymentDto,
    val rider: OrderRiderDto? = null,
    val statusHistory: List<StatusHistoryDto> = emptyList(),
)

@Serializable
data class DeclineRequest(val reason: String)

// ---------------------------------------------------------------------------
// Store (owner)
// ---------------------------------------------------------------------------

@Serializable
data class StoreProfileDto(
    val id: String,
    val name: String,
    val isOpen: Boolean,
    val isParticipating: Boolean = true,
    val description: String? = null,
    val addressLine: String? = null,
    val contactPhone: String? = null,
    val operatingHours: String? = null,
    val logoUrl: String? = null,
    val barangay: String? = null,
    val municipality: String? = null,
)

@Serializable
data class StoreProfileUpdate(
    val name: String? = null,
    val isOpen: Boolean? = null,
    val description: String? = null,
    val addressLine: String? = null,
    val contactPhone: String? = null,
    val operatingHours: String? = null,
)

@Serializable
data class StoreOpenUpdate(val isOpen: Boolean)

@Serializable
data class StoreTodayDto(val deliveredCount: Int, val declinedCount: Int, val deliveredSalesCentavos: Int)

@Serializable
data class StoreDashboardDto(
    val activeByStatus: Map<String, Int>,
    val today: StoreTodayDto,
    val store: StoreProfileDto,
)

@Serializable
data class StoreProductDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val priceCentavos: Int,
    val imageUrl: String? = null,
    val isAvailable: Boolean,
    val stockQuantity: Int? = null,
    val categoryId: String? = null,
    val categoryName: String? = null,
)

/** Create/update body. Nulls are sent explicitly so fields can be cleared. */
@Serializable
data class ProductUpsertRequest(
    val name: String,
    val description: String?,
    val priceCentavos: Int,
    val categoryId: String?,
    val isAvailable: Boolean,
    val stockQuantity: Int?,
)

@Serializable
data class ProductAvailabilityUpdate(val isAvailable: Boolean)

@Serializable
data class CategoryRequest(val name: String)

// ---------------------------------------------------------------------------
// Dispatcher
// ---------------------------------------------------------------------------

@Serializable
data class DispatchRidersCountDto(val available: Int, val busy: Int, val offDuty: Int)

@Serializable
data class DispatchTodayDto(val deliveredCount: Int, val declinedCount: Int, val codPendingCount: Int)

@Serializable
data class DispatchDashboardDto(
    val activeByStatus: Map<String, Int>,
    val riders: DispatchRidersCountDto,
    val today: DispatchTodayDto,
)

@Serializable
data class RiderActiveOrderDto(val id: String, val orderNumber: String? = null, val assignmentStatus: String? = null)

@Serializable
data class DispatchRiderDto(
    val id: String,
    val fullName: String,
    val phone: String? = null,
    val vehicleType: String,
    val plateNumber: String? = null,
    val availability: String,
    val isBusy: Boolean,
    val isAssignable: Boolean,
    val activeOrder: RiderActiveOrderDto? = null,
    val completedToday: Int = 0,
)

@Serializable
data class AssignRiderRequest(val riderId: String, val reassign: Boolean)

@Serializable
data class AvailabilityRequest(val availability: String)

// ---------------------------------------------------------------------------
// Rider
// ---------------------------------------------------------------------------

@Serializable
data class RiderProfileDto(
    val id: String,
    val fullName: String,
    val phone: String? = null,
    val email: String,
    val vehicleType: String,
    val plateNumber: String? = null,
    val availability: String,
    val activeDeliveryCount: Int = 0,
    val completedDeliveryCount: Int = 0,
)

@Serializable
data class DeliverRequest(val note: String?)

@Serializable
data class CollectPaymentRequest(val amountCentavos: Int)

// ---------------------------------------------------------------------------
// Notifications
// ---------------------------------------------------------------------------

@Serializable
data class NotificationDto(
    val id: String,
    val orderId: String? = null,
    val type: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAt: String,
)

@Serializable
data class CountDto(val count: Int)

// ---------------------------------------------------------------------------
// Errors
// ---------------------------------------------------------------------------

@Serializable
data class ErrorEnvelope(val error: ErrorBody)

@Serializable
data class ErrorBody(val code: String, val message: String, val details: ErrorDetails? = null)

@Serializable
data class ErrorDetails(val fields: Map<String, String>? = null)
