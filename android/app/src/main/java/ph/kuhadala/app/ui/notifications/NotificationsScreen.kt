package ph.kuhadala.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatRelative
import ph.kuhadala.app.data.remote.NotificationDto
import ph.kuhadala.app.data.repository.NotificationRepository
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.theme.Spacing

class NotificationsViewModel(private val repo: NotificationRepository) : LoadViewModel<List<NotificationDto>>({ repo.list() }) {
    fun open(n: NotificationDto) {
        if (!n.isRead) viewModelScope.launch {
            repo.markRead(n.id)
            state.let { s -> if (s is ph.kuhadala.app.ui.common.UiState.Success) setData(s.data.map { if (it.id == n.id) it.copy(isRead = true) else it }) }
        }
    }

    fun markAllRead() = viewModelScope.launch {
        repo.markAllRead().onSuccess { refreshSilently() }
    }
}

/** Inbox shared by all roles. [onOpenOrder] routes to the role's own order screen. */
@Composable
fun NotificationsScreen(onBack: () -> Unit, onOpenOrder: (String) -> Unit) {
    val repo = LocalAppContainer.current.notificationRepository
    val vm = appViewModel { NotificationsViewModel(it.notificationRepository) }
    LiveRefresh(pollMillis = null, onRefresh = vm::refreshSilently)

    KScreen(
        title = "Notifications",
        onBack = onBack,
        actions = { IconButton(onClick = { vm.markAllRead() }) { Icon(Icons.Filled.DoneAll, contentDescription = "Mark all as read") } },
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { items ->
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Filled.NotificationsNone, "No notifications yet", "Order updates will show up here.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.xl)) {
                    items(items, key = { it.id }) { n ->
                        NotificationRow(n) {
                            vm.open(n)
                            n.orderId?.let(onOpenOrder)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: NotificationDto, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (n.isRead) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.padding(top = 6.dp).size(8.dp).background(
                if (n.isRead) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primary,
                CircleShape,
            ),
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.SemiBold)
            Text(n.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatRelative(n.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
