package ph.kuhadala.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.core.net.toUri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.paymentColors
import ph.kuhadala.app.ui.common.paymentLabel
import ph.kuhadala.app.ui.theme.MoneyStyle
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusColors

@Composable
fun Pill(text: String, colors: StatusColors, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Surface(modifier, color = colors.container, contentColor = colors.content, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun StatusChip(status: String, modifier: Modifier = Modifier, customerFacing: Boolean = false) {
    val s = OrderStatus.from(status)
    if (s == null) {
        Pill(status, ph.kuhadala.app.ui.theme.StatusPalette.neutral, modifier)
    } else {
        Pill(if (customerFacing) s.customerLabel else s.label, s.colors, modifier, s.icon)
    }
}

@Composable
fun PaymentChip(status: String, modifier: Modifier = Modifier) {
    Pill(paymentLabel(status), paymentColors(status), modifier)
}

@Composable
fun Money(centavos: Int, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) {
    Text(formatPeso(centavos), modifier = modifier, style = style.merge(MoneyStyle), color = color)
}

/** Card with an optional title, used to group sections on detail screens. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(Spacing.lg)) {
            if (title != null || trailing != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    trailing?.invoke()
                }
                Spacer(Modifier.height(Spacing.md))
            }
            content()
        }
    }
}

/** Clickable list card. */
@Composable
fun ListCard(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(Spacing.lg), content = content)
    }
}

@Composable
fun InfoRow(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        action?.invoke()
    }
}

/** Opens the phone dialer (never places the call automatically). */
@Composable
fun CallButton(phone: String?, who: String) {
    if (phone.isNullOrBlank()) return
    val context = LocalContext.current
    IconButton(onClick = {
        val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, "tel:$phone".toUri())
        runCatching { context.startActivity(intent) }
    }) {
        Icon(Icons.Filled.Phone, contentDescription = "Call $who", tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun AmountRow(label: String, centavos: Int, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
        Text(label, style = style, color = if (emphasized) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant)
        Money(centavos, style = style.copy(fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal))
    }
}

/** Product photo from the backend, with a friendly placeholder when there is none or it fails. */
@Composable
fun ProductImage(path: String?, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val base = LocalAppContainer.current.imageBaseUrl
    val shape = MaterialTheme.shapes.medium
    val placeholder: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Fastfood, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
        }
    }
    Box(modifier.size(size).clip(shape).semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        if (path.isNullOrBlank()) {
            placeholder()
        } else {
            SubcomposeAsyncImage(
                model = if (path.startsWith("http")) path else base + path,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { placeholder() },
                error = { placeholder() },
            )
        }
    }
}

/** Big number tile for dashboards. */
@Composable
fun StatTile(label: String, value: String, colors: StatusColors, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else Modifier),
        color = colors.container,
        contentColor = colors.content,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(Spacing.lg)) {
            Text(value, style = MaterialTheme.typography.headlineMedium.merge(MoneyStyle))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = Spacing.lg, bottom = Spacing.sm),
    )
}
