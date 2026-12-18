package ph.kuhadala.app.notifications

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.local.SecureTokenStore
import ph.kuhadala.app.data.repository.NotificationRepository

/**
 * Polls for new notifications while the app is in the foreground. Attached to
 * ProcessLifecycleOwner, so it stops as soon as the app goes to the background
 * (the WorkManager job takes over from there).
 */
class NotificationPoller(
    private val scope: CoroutineScope,
    private val tokens: SecureTokenStore,
    private val repository: NotificationRepository,
    private val intervalMillis: Long = 10_000,
) : DefaultLifecycleObserver {
    private var job: Job? = null

    override fun onStart(owner: LifecycleOwner) = start()

    override fun onStop(owner: LifecycleOwner) = stop()

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                if (tokens.hasSession) repository.checkForNew()
                delay(intervalMillis)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Triggers an immediate check, e.g. right after login. */
    fun pokeNow() {
        stop()
        start()
    }
}
