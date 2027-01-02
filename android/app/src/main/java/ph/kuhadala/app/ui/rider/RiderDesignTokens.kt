package ph.kuhadala.app.ui.rider

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

internal object RiderColors {
    val Canvas = Color(0xFFF9F7F3)
    val Card = Color(0xFFFFFFFF)
    val Border = Color(0xFFEBE1D6)
    val HeaderBellBorder = Color(0xFFECE3D9)

    val Ink = Color(0xFF241A15)
    val InkMuted = Color(0xFF63564E)

    val BrandButton = Color(0xFFB64016)
    val BrandText = Color(0xFFA83B14)
    val BrandAccent = Color(0xFFA73812)
    val BrandBadge = Color(0xFFC64A1A)
    val BrandTint = Color(0xFFFCECE1)
    val SupportIconBg = Color(0xFFF7DCCA)

    val DutyGreenBg = Color(0xFFE5F3EB)
    val DutyGreenBorder = Color(0xFFD5EADB)
    val DutyGreenHalo = Color(0xFFD0EADD)
    val DutyGreenDot = Color(0xFF217653)
    val DutyGreenText = Color(0xFF185B41)

    val OffDutyBg = Color(0xFFF3EEE5)
    val OffDutyHalo = Color(0xFFE7DFD3)

    val EspressoCard = Color(0xFF302019)
    val EspressoBadge = Color(0xFF523226)
    val EspressoDivider = Color(0xFF624638)
    val EspressoMuted = Color(0xFFF5DED0)

    val NeutralIconBg = Color(0xFFF7F2EC)
    val DangerText = Color(0xFFA12B26)
}

@Composable
internal fun RiderScreenHeader(
    title: String,
    onNotifications: () -> Unit,
) {
    val unreadCount by LocalAppContainer.current.notificationRepository.unreadCount.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(RiderColors.Canvas)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "KUHADALA  /  RIDER",
                color = RiderColors.BrandText,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.25.sp,
                maxLines = 1,
            )
            Text(
                text = title,
                color = RiderColors.Ink,
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(modifier = Modifier.size(44.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(RiderColors.Card)
                    .border(1.dp, RiderColors.HeaderBellBorder, CircleShape)
                    .clickable(onClick = onNotifications),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = if (unreadCount > 0) "Notifications, $unreadCount unread" else "Notifications",
                    tint = RiderColors.Ink,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(RiderColors.BrandBadge),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun RiderCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    containerColor: Color = RiderColors.Card,
    borderColor: Color = RiderColors.Border,
    contentSpacing: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(19.dp),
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
internal fun RiderPill(
    text: String,
    containerColor: Color = RiderColors.BrandTint,
    contentColor: Color = RiderColors.BrandAccent,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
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
internal fun RiderIconBadge(
    icon: ImageVector,
    contentDescription: String? = null,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    containerColor: Color = RiderColors.BrandTint,
    tint: Color = RiderColors.BrandAccent,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun RiderDutySwitch(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = RiderColors.DutyGreenDot,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFC9BFB3),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
internal fun RiderStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    RiderCard(
        modifier = modifier,
        padding = 13.dp,
        contentSpacing = 2.dp,
    ) {
        Text(
            text = value,
            color = RiderColors.Ink,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.9).sp,
            maxLines = 1,
        )
        Text(
            text = label,
            color = RiderColors.InkMuted,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
