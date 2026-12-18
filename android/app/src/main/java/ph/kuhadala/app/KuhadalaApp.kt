package ph.kuhadala.app

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.di.AppContainer
import ph.kuhadala.app.notifications.NotificationWorker

class KuhadalaApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.systemNotifier.createChannel()
        ProcessLifecycleOwner.get().lifecycle.addObserver(container.notificationPoller)

        // Background notification checks run only while someone is signed in.
        container.appScope.launch {
            container.authRepository.state
                .distinctUntilChangedBy { it is SessionState.LoggedIn }
                .collect { state ->
                    when (state) {
                        is SessionState.LoggedIn -> {
                            NotificationWorker.schedule(this@KuhadalaApp)
                            container.notificationPoller.pokeNow()
                        }
                        SessionState.LoggedOut -> {
                            NotificationWorker.cancel(this@KuhadalaApp)
                            container.notificationRepository.clear()
                        }
                        SessionState.Loading -> Unit
                    }
                }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    /** Images load through the same OkHttp client (and auth) as the API. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.okHttpClient })) }
            .crossfade(true)
            .build()
}
