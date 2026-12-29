package ph.kuhadala.app.data.remote

import okhttp3.MultipartBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/** Kuhadala REST API, relative to {API_BASE_URL}api/v1/. See docs/API.md. */
interface ApiService {

    // App config
    @GET("app-config")
    suspend fun appConfig(): AppConfigDto

    // Auth
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequest): Response<Unit>

    @GET("auth/me")
    suspend fun me(): SessionDto

    @POST("auth/change-password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): Response<Unit>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): Response<Unit>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: ResetPasswordRequest): Response<Unit>

    @POST("auth/phone/request-otp")
    suspend fun requestPhoneOtp(@Body body: PhoneOtpRequest): PhoneOtpRequestResponse

    @POST("auth/phone/verify-otp")
    suspend fun verifyPhoneOtp(@Body body: PhoneOtpVerifyRequest): AuthResponse

    @POST("auth/social")
    suspend fun socialLogin(@Body body: SocialLoginRequest): AuthResponse

    @POST("auth/phone/link-verify")
    suspend fun verifyAndLinkPhone(@Body body: LinkPhoneRequest): SessionDto

    // Catalog
    @GET("service-areas")
    suspend fun serviceAreas(): ItemsEnvelope<ServiceAreaDto>

    @GET("catalog/stores")
    suspend fun stores(@Query("q") query: String? = null): ItemsEnvelope<StoreSummaryDto>

    @GET("catalog/stores/{id}")
    suspend fun store(@Path("id") storeId: String): StoreDetailDto

    @GET("catalog/stores/{id}/products")
    suspend fun storeProducts(@Path("id") storeId: String): ItemsEnvelope<CatalogProductDto>

    // Customer
    @GET("customer/me/profile")
    suspend fun customerProfile(): CustomerProfileDto

    @PATCH("customer/me/profile")
    suspend fun updateCustomerProfile(@Body body: CustomerProfileUpdate): CustomerProfileDto

    @POST("customer/orders/preview")
    suspend fun previewOrder(@Body body: CheckoutRequest): QuoteDto

    @POST("customer/orders")
    suspend fun placeOrder(@Header("Idempotency-Key") idempotencyKey: String, @Body body: CheckoutRequest): OrderDetailDto

    @GET("customer/orders")
    suspend fun customerOrders(@Query("scope") scope: String, @Query("limit") limit: Int = 50): ItemsEnvelope<OrderSummaryDto>

    @GET("customer/orders/{id}")
    suspend fun customerOrder(@Path("id") id: String): OrderDetailDto

    @POST("customer/orders/{id}/cancel")
    suspend fun cancelCustomerOrder(@Path("id") id: String, @Body body: CancelOrderRequest): OrderDetailDto

    @POST("customer/orders/{id}/review")
    suspend fun reviewOrder(@Path("id") id: String, @Body body: ReviewRequest): OrderDetailDto

    @GET("customer/favorites")
    suspend fun favoriteStores(): FavoriteStoresDto

    @POST("customer/favorites/{storeId}")
    suspend fun addFavoriteStore(@Path("storeId") storeId: String): Response<Unit>

    @DELETE("customer/favorites/{storeId}")
    suspend fun removeFavoriteStore(@Path("storeId") storeId: String): Response<Unit>

    // Store owner
    @GET("store/me")
    suspend fun storeProfile(): StoreProfileDto

    @PATCH("store/me")
    suspend fun updateStoreProfile(@Body body: StoreProfileUpdate): StoreProfileDto

    @PATCH("store/me")
    suspend fun setStoreOpen(@Body body: StoreOpenUpdate): StoreProfileDto

    @Multipart
    @POST("store/me/logo")
    suspend fun uploadStoreLogo(@Part image: MultipartBody.Part): StoreProfileDto

    @GET("store/dashboard")
    suspend fun storeDashboard(): StoreDashboardDto

    @GET("store/sales")
    suspend fun storeSales(): StoreSalesDto

    @GET("store/categories")
    suspend fun storeCategories(): ItemsEnvelope<CategoryDto>

    @POST("store/categories")
    suspend fun createCategory(@Body body: CategoryRequest): CategoryDto

    @PATCH("store/categories/{id}")
    suspend fun renameCategory(@Path("id") id: String, @Body body: CategoryRequest): CategoryDto

    @DELETE("store/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: String): Response<Unit>

    @GET("store/products")
    suspend fun storeProducts(): ItemsEnvelope<StoreProductDto>

    @GET("store/products/{id}")
    suspend fun storeProduct(@Path("id") id: String): StoreProductDto

    @POST("store/products")
    suspend fun createProduct(@Body body: ProductUpsertRequest): StoreProductDto

    @PATCH("store/products/{id}")
    suspend fun updateProduct(@Path("id") id: String, @Body body: ProductUpsertRequest): StoreProductDto

    @PATCH("store/products/{id}")
    suspend fun setProductAvailability(@Path("id") id: String, @Body body: ProductAvailabilityUpdate): StoreProductDto

    @DELETE("store/products/{id}")
    suspend fun deleteProduct(@Path("id") id: String): Response<Unit>

    @Multipart
    @POST("store/products/{id}/image")
    suspend fun uploadProductImage(@Path("id") id: String, @Part image: MultipartBody.Part): StoreProductDto

    @GET("store/orders")
    suspend fun storeOrders(@Query("scope") scope: String, @Query("limit") limit: Int = 100): ItemsEnvelope<OrderSummaryDto>

    @GET("store/orders/{id}")
    suspend fun storeOrder(@Path("id") id: String): OrderDetailDto

    @POST("store/orders/{id}/accept")
    suspend fun acceptOrder(@Path("id") id: String): OrderDetailDto

    @POST("store/orders/{id}/decline")
    suspend fun declineOrder(@Path("id") id: String, @Body body: DeclineRequest): OrderDetailDto

    @POST("store/orders/{id}/ready")
    suspend fun markOrderReady(@Path("id") id: String): OrderDetailDto

    // Dispatcher
    @GET("dispatch/dashboard")
    suspend fun dispatchDashboard(): DispatchDashboardDto

    @GET("dispatch/orders")
    suspend fun dispatchOrders(
        @Query("scope") scope: String? = null,
        @Query("status") status: String? = null,
        @Query("limit") limit: Int = 100,
    ): ItemsEnvelope<OrderSummaryDto>

    @GET("dispatch/orders/{id}")
    suspend fun dispatchOrder(@Path("id") id: String): OrderDetailDto

    @POST("dispatch/orders/{id}/assign")
    suspend fun assignRider(@Path("id") id: String, @Body body: AssignRiderRequest): OrderDetailDto

    @POST("dispatch/orders/{id}/cancel")
    suspend fun cancelDispatchOrder(@Path("id") id: String, @Body body: CancelOrderRequest): OrderDetailDto

    @GET("dispatch/riders")
    suspend fun dispatchRiders(): ItemsEnvelope<DispatchRiderDto>

    @PATCH("dispatch/riders/{id}/availability")
    suspend fun setRiderAvailability(@Path("id") riderId: String, @Body body: AvailabilityRequest): DispatchRiderDto

    // Rider
    @GET("rider/me")
    suspend fun riderProfile(): RiderProfileDto

    @PATCH("rider/me/availability")
    suspend fun setOwnAvailability(@Body body: AvailabilityRequest): RiderProfileDto

    @GET("rider/deliveries")
    suspend fun riderDeliveries(@Query("scope") scope: String, @Query("limit") limit: Int = 50): ItemsEnvelope<OrderSummaryDto>

    @GET("rider/open-jobs")
    suspend fun riderOpenJobs(): ItemsEnvelope<OrderSummaryDto>

    @POST("rider/deliveries/{id}/claim")
    suspend fun claimDelivery(@Path("id") id: String): OrderDetailDto

    @GET("rider/deliveries/{id}")
    suspend fun riderDelivery(@Path("id") id: String): OrderDetailDto

    @POST("rider/deliveries/{id}/acknowledge")
    suspend fun acknowledgeDelivery(@Path("id") id: String): OrderDetailDto

    @POST("rider/deliveries/{id}/release")
    suspend fun releaseDelivery(@Path("id") id: String, @Body body: ReleaseDeliveryRequest): Response<Unit>

    @POST("rider/deliveries/{id}/pickup")
    suspend fun pickUpDelivery(@Path("id") id: String): OrderDetailDto

    @POST("rider/deliveries/{id}/deliver")
    suspend fun completeDelivery(@Path("id") id: String, @Body body: DeliverRequest): OrderDetailDto

    @POST("rider/deliveries/{id}/fail")
    suspend fun failDelivery(@Path("id") id: String, @Body body: FailDeliveryRequest): OrderDetailDto

    @POST("rider/deliveries/{id}/collect-payment")
    suspend fun collectPayment(@Path("id") id: String, @Body body: CollectPaymentRequest): OrderDetailDto

    @Multipart
    @POST("rider/deliveries/{id}/proof-photo")
    suspend fun uploadDeliveryProof(@Path("id") id: String, @Part image: MultipartBody.Part): OrderDetailDto

    @GET("rider/earnings")
    suspend fun riderEarnings(): RiderEarningsDto

    // Pabili (Buy-for-Me)
    @POST("pabili")
    suspend fun createPabili(@Body body: CreatePabiliRequest): PabiliOrderDto

    @Multipart
    @POST("pabili/{id}/attachment")
    suspend fun uploadPabiliAttachment(@Path("id") id: String, @Part image: MultipartBody.Part): PabiliOrderDto

    @GET("pabili/mine")
    suspend fun myPabili(): ItemsEnvelope<PabiliOrderDto>

    @POST("pabili/{id}/cancel")
    suspend fun cancelPabili(@Path("id") id: String, @Body body: CancelOrderRequest): PabiliOrderDto

    @GET("pabili/assigned")
    suspend fun riderPabili(@Query("scope") scope: String = "active"): ItemsEnvelope<PabiliOrderDto>

    @GET("pabili/open")
    suspend fun openPabili(): ItemsEnvelope<PabiliOrderDto>

    @POST("pabili/{id}/claim")
    suspend fun claimPabili(@Path("id") id: String): PabiliOrderDto

    @POST("pabili/{id}/release")
    suspend fun releasePabili(@Path("id") id: String, @Body body: ReleaseDeliveryRequest): Response<Unit>

    @POST("pabili/{id}/start-buying")
    suspend fun startBuyingPabili(@Path("id") id: String): PabiliOrderDto

    @POST("pabili/{id}/bought")
    suspend fun boughtPabili(@Path("id") id: String, @Body body: PabiliBoughtRequest): PabiliOrderDto

    @POST("pabili/{id}/deliver")
    suspend fun deliverPabili(@Path("id") id: String): PabiliOrderDto

    @GET("pabili")
    suspend fun dispatchPabili(@Query("scope") scope: String = "active"): ItemsEnvelope<PabiliOrderDto>

    @POST("pabili/{id}/assign")
    suspend fun assignPabili(@Path("id") id: String, @Body body: AssignRiderRequest): PabiliOrderDto

    // Notifications
    @GET("notifications")
    suspend fun notifications(
        @Query("limit") limit: Int = 50,
        @Query("unreadOnly") unreadOnly: Boolean? = null,
        @Query("since") since: String? = null,
    ): ItemsEnvelope<NotificationDto>

    @GET("notifications/unread-count")
    suspend fun unreadCount(): CountDto

    @POST("notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String): Response<Unit>

    @POST("notifications/read-all")
    suspend fun markAllNotificationsRead(): Response<Unit>
}

/** Used only by the token authenticator, on a client without the authenticator, so a refresh can never recurse. */
interface RefreshApi {
    @POST("auth/refresh")
    fun refresh(@Body body: RefreshRequest): Call<TokensEnvelope>
}
