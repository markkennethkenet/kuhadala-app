package ph.kuhadala.app.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.formatRelative
import ph.kuhadala.app.data.remote.NotificationDto
import ph.kuhadala.app.data.repository.NotificationRepository
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.ui.common.LiveRefresh
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UiState
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.theme.Canvas
import ph.kuhadala.app.ui.theme.Dahon
import ph.kuhadala.app.ui.theme.DahonOnTint
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.Ink
import ph.kuhadala.app.ui.theme.InkMuted
import ph.kuhadala.app.ui.theme.Line
import ph.kuhadala.app.ui.theme.Paper
import ph.kuhadala.app.ui.theme.Sili
import ph.kuhadala.app.ui.theme.StatusPalette
import ph.kuhadala.app.ui.theme.SuccessInk
import ph.kuhadala.app.ui.theme.SuccessTint
import ph.kuhadala.app.ui.theme.SurfaceSunk
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HeroDark = Color(0xFF141D2B)
private val HeroMuted = Color(0xFFD5DCE6)
private val ManilaZone: ZoneId = ZoneId.of("Asia/Manila")
private val TimeOnlyFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val DayGroupFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d", Locale.US)

class NotificationsViewModel(private val repo: NotificationRepository) : LoadViewModel<List<NotificationDto>>({ repo.list() }) {
    fun open(n: NotificationDto) {
        if (!n.isRead) viewModelScope.launch {
            repo.markRead(n.id)
            state.let { s ->
                if (s is UiState.Success) {
                    setData(s.data.map { if (it.id == n.id) it.copy(isRead = true) else it })
                }
            }
        }
    }

    fun markAllRead() = viewModelScope.launch {
        repo.markAllRead().onSuccess { refreshSilently() }
    }
}

/** Inbox shared by all roles. [onOpenOrder] routes to the role's own order screen. */
@Composable
fun NotificationsScreen(onBack: () -> Unit, onOpenOrder: (String) -> Unit) {
    val auth = LocalAppContainer.current.authRepository
    val authState by auth.state.collectAsStateWithLifecycle()
    val roleLabel = when ((authState as? SessionState.LoggedIn)?.session?.user?.role) {
        "STORE" -> "MERCHANT"
        "RIDER" -> "RIDER"
        "DISPATCHER" -> "DISPATCH"
        else -> "CUSTOMER"
    }
    val vm = appViewModel { NotificationsViewModel(it.notificationRepository) }
    LiveRefresh(pollMillis = null, onRefresh = vm::refreshSilently)

    KScreen(
        title = "Notifications",
        header = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Canvas)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(13.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Ink,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "KUHADALA  /  $roleLabel",
                        color = Dahon,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.25.sp,
                    )
                    Text(
                        text = "Notifications",
                        color = Ink,
                        fontSize = 26.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.7).sp,
                    )
                }
            }
        },
        containerColor = Canvas,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { items ->
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Filled.NotificationsNone, "No notifications yet", "Order updates will show up here.")
                }
            } else {
                val unreadCount = items.count { !it.isRead }
                val featured = items.firstOrNull { !it.isRead && it.orderId != null }
                val activityItems = remember(items, featured?.id) {
                    if (featured != null) items.filterNot { it.id == featured.id } else items
                }
                val grouped = remember(activityItems) {
                    groupNotificationsByDate(activityItems)
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Unread count pill + Mark all as read button
                    item(key = "toolbar") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (unreadCount > 0) DahonTint else SuccessTint)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (unreadCount > 0) Dahon else SuccessInk),
                                )
                                Text(
                                    text = if (unreadCount > 0) "$unreadCount unread" else "All caught up",
                                    color = if (unreadCount > 0) DahonOnTint else SuccessInk,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = unreadCount > 0) { vm.markAllRead() },
                                shape = RoundedCornerShape(12.dp),
                                color = Paper,
                                border = BorderStroke(1.dp, Line),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DoneAll,
                                        contentDescription = null,
                                        tint = if (unreadCount > 0) Dahon else InkMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Mark all as read",
                                        color = if (unreadCount > 0) Ink else InkMuted,
                                        fontSize = 12.5.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    // Highlighted action card for latest unread order notification
                    if (featured != null) {
                        item(key = "featured-${featured.id}") {
                            FeaturedNotificationCard(
                                n = featured,
                                onClick = {
                                    vm.open(featured)
                                    featured.orderId?.let(onOpenOrder)
                                },
                            )
                        }
                    }

                    if (grouped.isNotEmpty()) {
                        item(key = "activity-title") {
                            Text(
                                text = "Order activity",
                                color = Ink,
                                fontSize = 18.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                        }

                        grouped.forEach { (dateLabel, groupItems) ->
                            item(key = "group-$dateLabel") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = dateLabel,
                                        color = InkMuted,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.0.sp,
                                    )
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(19.dp),
                                        color = Paper,
                                        border = BorderStroke(1.dp, Line),
                                    ) {
                                        Column {
                                            groupItems.forEachIndexed { idx, n ->
                                                if (idx > 0) {
                                                    HorizontalDivider(color = Line, thickness = 1.dp)
                                                }
                                                NotificationActivityRow(
                                                    n = n,
                                                    showTime = dateLabel != "EARLIER",
                                                    onClick = {
                                                        vm.open(n)
                                                        n.orderId?.let(onOpenOrder)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedNotificationCard(
    n: NotificationDto,
    onClick: () -> Unit,
) {
    val isNewOrder = n.title.contains("new order", ignoreCase = true) ||
        n.body.contains("waiting for", ignoreCase = true)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = HeroDark,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isNewOrder) "NEEDS YOUR CONFIRMATION" else "LATEST UPDATE",
                    color = HeroMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.15.sp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = HeroMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = formatRelative(n.createdAt),
                        color = HeroMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = n.title,
                    color = Color.White,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = n.body,
                    color = HeroMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(onClick = onClick),
                shape = RoundedCornerShape(13.dp),
                color = Color.White,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Dahon,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isNewOrder) "Review order" else "Open order",
                        color = HeroDark,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationActivityRow(
    n: NotificationDto,
    showTime: Boolean,
    onClick: () -> Unit,
) {
    val badge = notificationBadgeFor(n)
    val timeText = remember(n.createdAt, showTime) {
        if (!showTime) "" else formatShortTime(n.createdAt)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badge.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = badge.icon,
                contentDescription = null,
                tint = badge.tint,
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = n.title,
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (n.isRead) FontWeight.SemiBold else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (timeText.isNotEmpty()) {
                    Text(
                        text = timeText,
                        color = InkMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }
                if (!n.isRead) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Dahon),
                    )
                }
            }
            Text(
                text = n.body,
                color = InkMuted,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
        }
    }
}

private data class NotificationBadge(val icon: ImageVector, val container: Color, val tint: Color)

private fun notificationBadgeFor(n: NotificationDto): NotificationBadge {
    val text = "${n.type} ${n.title}".lowercase(Locale.US)
    return when {
        "cancel" in text || "declin" in text || "fail" in text ->
            NotificationBadge(Icons.Outlined.Cancel, StatusPalette.declined.container, Sili)
        "deliver" in text || "complet" in text || "collect" in text || "paid" in text ->
            NotificationBadge(Icons.Filled.Check, SuccessTint, SuccessInk)
        "rider" in text || "pickup" in text || "on_the_way" in text || "way" in text ->
            NotificationBadge(Icons.Filled.TwoWheeler, StatusPalette.assigned.container, StatusPalette.assigned.content)
        "new" in text || "order" in text || "pabili" in text || "ready" in text ->
            NotificationBadge(Icons.Outlined.AddBox, DahonTint, Dahon)
        else ->
            NotificationBadge(Icons.Outlined.Notifications, SurfaceSunk, InkMuted)
    }
}

private fun formatShortTime(iso: String?): String = runCatching {
    if (iso.isNullOrBlank()) "" else Instant.parse(iso).atZone(ManilaZone).format(TimeOnlyFmt)
}.getOrDefault("")

private fun groupNotificationsByDate(items: List<NotificationDto>): List<Pair<String, List<NotificationDto>>> {
    val today = LocalDate.now(ManilaZone)
    val groups = LinkedHashMap<String, MutableList<NotificationDto>>()
    items.forEach { n ->
        val label = runCatching {
            val d = Instant.parse(n.createdAt).atZone(ManilaZone).toLocalDate()
            when {
                d == today -> "TODAY"
                d == today.minusDays(1) -> "YESTERDAY"
                d.isBefore(today.minusDays(30)) -> "EARLIER"
                else -> d.format(DayGroupFmt).uppercase(Locale.US)
            }
        }.getOrDefault("EARLIER")
        groups.getOrPut(label) { mutableListOf() }.add(n)
    }
    return groups.entries.map { it.key to it.value }
}
