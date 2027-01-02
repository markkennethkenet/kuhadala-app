package ph.kuhadala.app.ui.store

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.theme.Canvas
import ph.kuhadala.app.ui.theme.Dahon
import ph.kuhadala.app.ui.theme.DahonOnTint
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.ForestGreen
import ph.kuhadala.app.ui.theme.Ink
import ph.kuhadala.app.ui.theme.InkMuted
import ph.kuhadala.app.ui.theme.Line
import ph.kuhadala.app.ui.theme.Paper
import ph.kuhadala.app.ui.theme.Sili
import ph.kuhadala.app.ui.theme.SuccessInk
import ph.kuhadala.app.ui.theme.SuccessTint
import ph.kuhadala.app.ui.theme.SurfaceSunk

/**
 * Store-side design tokens aligned with Kuhadala's original Flame Orange (#F2651A),
 * Deep Navy (#141D2B), Cream Canvas (#FBF8F3), and semantic Forest Green palette.
 */
internal object StoreColors {
    val CanvasBg = Canvas
    val CardBg = Paper
    val Border = Line
    val InkPrimary = Ink
    val InkSecondary = InkMuted
    val Brand = Dahon
    val BrandTint = DahonTint
    val BrandOnTint = DahonOnTint
    val HeroDark = Color(0xFF141D2B)
    val HeroMuted = Color(0xFFD5DCE6)
    val OpenBg = SuccessTint
    val OpenBorder = Color(0xFFCDE9D7)
    val OpenInk = SuccessInk
    val OpenSwitch = ForestGreen
    val ClosedBg = SurfaceSunk
    val Danger = Sili
}

@Composable
internal fun StoreScreenHeader(
    eyebrow: String,
    title: String,
    onNotifications: () -> Unit,
    extraActions: @Composable RowScope.() -> Unit = {},
) {
    val unreadCount by LocalAppContainer.current.notificationRepository.unreadCount.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StoreColors.CanvasBg)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = eyebrow.uppercase(),
                color = StoreColors.Brand,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.25.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                color = StoreColors.InkPrimary,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            extraActions()
            Surface(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onNotifications),
                shape = RoundedCornerShape(14.dp),
                color = StoreColors.CardBg,
                border = BorderStroke(1.dp, StoreColors.Border),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = if (unreadCount > 0) "Notifications, $unreadCount unread" else "Notifications",
                        tint = StoreColors.InkPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(StoreColors.BrandTint)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                color = StoreColors.BrandOnTint,
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoreBackHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StoreColors.CanvasBg)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(StoreColors.CardBg)
                .border(1.dp, StoreColors.Border, RoundedCornerShape(13.dp))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = StoreColors.InkPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        Text(
            text = title,
            color = StoreColors.InkPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
internal fun StoreCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    containerColor: Color = StoreColors.CardBg,
    borderColor: Color = StoreColors.Border,
    contentSpacing: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
            content = content,
        )
    }
}

@Composable
internal fun StorePill(
    text: String,
    containerColor: Color = StoreColors.BrandTint,
    contentColor: Color = StoreColors.BrandOnTint,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun StoreStatusBanner(
    isOpen: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    StoreCard(
        padding = 14.dp,
        containerColor = if (isOpen) StoreColors.OpenBg else StoreColors.ClosedBg,
        borderColor = if (isOpen) StoreColors.OpenBorder else StoreColors.Border,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isOpen) StoreColors.OpenSwitch else StoreColors.InkSecondary),
                    )
                    Text(
                        text = if (isOpen) "Open for orders" else "Closed",
                        color = if (isOpen) StoreColors.OpenInk else StoreColors.InkPrimary,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = if (isOpen) "Customers can order from you now." else "Turn on when you're ready to take orders.",
                    color = if (isOpen) StoreColors.OpenInk.copy(alpha = 0.85f) else StoreColors.InkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            StoreToggleSwitch(checked = isOpen, enabled = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
internal fun StoreToggleSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = StoreColors.OpenSwitch,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFC9BFB3),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
internal fun StoreSectionTitle(text: String) {
    Text(
        text = text,
        color = StoreColors.InkPrimary,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    )
}

@Composable
internal fun StoreIconBadge(
    icon: ImageVector,
    size: Dp = 32.dp,
    iconSize: Dp = 17.dp,
    containerColor: Color = StoreColors.BrandTint,
    tint: Color = StoreColors.Brand,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
