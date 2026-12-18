package ph.kuhadala.app.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.data.local.CartStore
import ph.kuhadala.app.data.local.SecureTokenStore
import ph.kuhadala.app.data.remote.NetworkModule
import ph.kuhadala.app.data.repository.AuthRepository
import ph.kuhadala.app.data.repository.CustomerRepository
import ph.kuhadala.app.data.repository.DispatchRepository
import ph.kuhadala.app.data.repository.NotificationRepository
import ph.kuhadala.app.data.repository.RiderRepository
import ph.kuhadala.app.data.repository.StoreOwnerRepository
import ph.kuhadala.app.notifications.NotificationPoller
import ph.kuhadala.app.notifications.SystemNotifier

/** Manual dependency injection: one instance of each shared object for the whole app. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val tokenStore = SecureTokenStore(context)
    val cartStore = CartStore(context)
    val systemNotifier = SystemNotifier(context)

    private lateinit var authRef: AuthRepository
    private val network = NetworkModule(BuildConfig.API_BASE_URL, tokenStore) { authRef.onSessionExpired() }
    val okHttpClient get() = network.client
    val imageBaseUrl get() = network.imageBaseUrl

    val authRepository = AuthRepository(network.api, tokenStore, cartStore).also { authRef = it }
    val customerRepository = CustomerRepository(network.api)
    val storeOwnerRepository = StoreOwnerRepository(network.api)
    val dispatchRepository = DispatchRepository(network.api)
    val riderRepository = RiderRepository(network.api)
    val notificationRepository = NotificationRepository(context, network.api, systemNotifier)
    val notificationPoller = NotificationPoller(appScope, tokenStore, notificationRepository)
}
