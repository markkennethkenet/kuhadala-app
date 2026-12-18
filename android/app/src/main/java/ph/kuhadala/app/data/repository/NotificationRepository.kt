package ph.kuhadala.app.data.repository

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ph.kuhadala.app.data.remote.ApiService
import ph.kuhadala.app.data.remote.NotificationDto
import ph.kuhadala.app.data.remote.apiCall
import ph.kuhadala.app.data.remote.apiCallUnit
import ph.kuhadala.app.notifications.SystemNotifier

/**
 * In-app notifications. The pilot uses polling (foreground every few seconds,
 * background every 15 minutes via WorkManager) instead of a push service, so
 * no third-party push account is needed. New items are also shown as Android
 * system notifications.
 */
class NotificationRepository(
    context: Context,
    private val api: ApiService,
    private val notifier: SystemNotifier,
) {
    private val prefs = context.getSharedPreferences("kuhadala_notifications", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    /** Bumped whenever new notifications arrive, so open screens can refresh their data. */
    private val _updates = MutableStateFlow(0L)
    val updates: StateFlow<Long> = _updates.asStateFlow()

    suspend fun list() = apiCall { api.notifications(limit = 50).items }

    suspend fun markRead(id: String) = apiCallUnit { api.markNotificationRead(id) }.also { refreshCount() }

    suspend fun markAllRead() = apiCallUnit { api.markAllNotificationsRead() }.also { refreshCount() }

    suspend fun refreshCount() {
        apiCall { api.unreadCount() }.onSuccess { _unreadCount.value = it.count }
    }

    /**
     * Fetches unread notifications newer than the last one already shown and
     * posts them as system notifications. Safe to call from the poller and the
     * background worker at the same time.
     */
    suspend fun checkForNew(): Result<Int> = mutex.withLock {
        var since = prefs.getString(KEY_LAST_SEEN, null)
        if (since == null) {
            // First check after login: whatever already exists counts as seen.
            val latest = apiCall { api.notifications(limit = 1).items }.getOrElse { return@withLock Result.failure(it) }
            since = latest.firstOrNull()?.createdAt ?: EPOCH
            prefs.edit { putString(KEY_LAST_SEEN, since) }
        }
        apiCall { api.notifications(limit = 20, unreadOnly = true, since = since).items }.map { items ->
            val fresh: List<NotificationDto> = items.sortedBy { it.createdAt }
            fresh.forEach(notifier::show)
            fresh.lastOrNull()?.let { latest -> prefs.edit { putString(KEY_LAST_SEEN, latest.createdAt) } }
            if (fresh.isNotEmpty()) _updates.value = System.currentTimeMillis()
            refreshCount()
            fresh.size
        }
    }

    fun clear() {
        prefs.edit { clear() }
        _unreadCount.value = 0
        notifier.cancelAll()
    }

    private companion object {
        const val KEY_LAST_SEEN = "last_seen_created_at"
        const val EPOCH = "1970-01-01T00:00:00.000Z"
    }
}
