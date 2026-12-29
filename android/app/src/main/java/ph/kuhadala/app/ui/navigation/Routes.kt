package ph.kuhadala.app.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe navigation routes.

// Auth
@Serializable object AuthWelcomeRoute
@Serializable object LoginRoute
@Serializable object RegisterRoute
@Serializable object ForgotPasswordRoute

// Shared
@Serializable object NotificationsRoute
@Serializable object AccountRoute

// Customer
@Serializable object StoresRoute
@Serializable data class StoreDetailRoute(val storeId: String)
@Serializable object CartRoute
@Serializable object CheckoutRoute
@Serializable object CustomerOrdersRoute
@Serializable data class CustomerOrderRoute(val orderId: String)
@Serializable object PabiliRoute

// Store owner
@Serializable object StoreDashboardRoute
@Serializable object StoreOrdersRoute
@Serializable data class StoreOrderRoute(val orderId: String)
@Serializable object StoreProductsRoute
@Serializable data class ProductEditorRoute(val productId: String? = null)
@Serializable object StoreCategoriesRoute
@Serializable object StoreProfileRoute

// Rider
@Serializable object RiderActiveRoute
@Serializable object RiderEarningsRoute
@Serializable object RiderHistoryRoute
@Serializable data class RiderDeliveryRoute(val orderId: String)
@Serializable object RiderProfileRoute

// Dispatcher
@Serializable object DispatchDashboardRoute
@Serializable data class DispatchOrdersRoute(val filter: String = "READY")
@Serializable data class DispatchOrderRoute(val orderId: String)
@Serializable object DispatchPabiliRoute
@Serializable object DispatchRidersRoute
