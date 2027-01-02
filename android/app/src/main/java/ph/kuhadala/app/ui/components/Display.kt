package ph.kuhadala.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.net.toUri
import coil3.compose.SubcomposeAsyncImage
import ph.kuhadala.app.core.formatPeso
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.OrderStatus
import ph.kuhadala.app.ui.common.paymentColors
import ph.kuhadala.app.ui.common.paymentLabel
import ph.kuhadala.app.ui.theme.DisplayFamily
import ph.kuhadala.app.ui.theme.MoneyStyle
import ph.kuhadala.app.ui.theme.Spacing
import ph.kuhadala.app.ui.theme.StatusColors
import ph.kuhadala.app.ui.theme.StatusPalette

@Composable
fun Pill(text: String, colors: StatusColors, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Surface(modifier, color = colors.container, contentColor = colors.content, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun StatusChip(status: String, modifier: Modifier = Modifier, customerFacing: Boolean = false) {
    val s = OrderStatus.from(status)
    if (s == null) {
        Pill(status, StatusPalette.neutral, modifier)
    } else {
        Pill(if (customerFacing) s.customerLabel else s.label, s.colors, modifier, s.icon)
    }
}

@Composable
fun PaymentChip(status: String, modifier: Modifier = Modifier) {
    Pill(paymentLabel(status), paymentColors(status), modifier)
}

@Composable
fun Money(centavos: Int, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) {
    Text(formatPeso(centavos), modifier = modifier, style = style.merge(MoneyStyle), color = color)
}

@Composable
fun Money(centavos: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) {
    Text(formatPeso(centavos), modifier = modifier, style = style.merge(MoneyStyle), color = color)
}

/** One fact with its icon, such as opening hours or the delivery fee. */
@Composable
fun MetaItem(icon: ImageVector, text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** White card that groups a section on a detail screen. */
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
    ) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = 18.dp)) {
            if (title != null || trailing != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    trailing?.invoke()
                }
                Spacer(Modifier.height(Spacing.md))
            }
            content()
        }
    }
}

/** Clickable white card for list items. */
@Composable
fun ListCard(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(Spacing.lg), content = content)
    }
}

@Composable
fun InfoRow(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    IconButton(
        onClick = {
            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, "tel:$phone".toUri())
            runCatching { context.startActivity(intent) }
        },
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(Icons.Filled.Phone, contentDescription = "Call $who", modifier = Modifier.size(20.dp))
    }
}

@Composable
fun AmountRow(label: String, centavos: Int, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emphasized) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Money(centavos, style = MaterialTheme.typography.headlineSmall)
        } else {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Money(centavos, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---------------------------------------------------------------------------
// Images and placeholder art
// ---------------------------------------------------------------------------

/**
 * Tone-on-tone pairs for stores and dishes without a photo. The pair is
 * picked from the name, so the same store always gets the same colors.
 */
private val ArtTones = listOf(
    Color(0xFFDFF1E6) to Color(0xFF0A6B47), // dahon (leaf)
    Color(0xFFFFEFC7) to Color(0xFF8A5A00), // mangga (mango)
    Color(0xFFFFE2DC) to Color(0xFFA0301F), // sili (chili)
    Color(0xFFEDE5F9) to Color(0xFF5B3B91), // ube
    Color(0xFFEBF3D3) to Color(0xFF4E6A10), // calamansi
    Color(0xFFDDEEF5) to Color(0xFF1C5B73), // dagat (sea)
)

private fun toneFor(seed: String) = ArtTones[(seed.hashCode() and Int.MAX_VALUE) % ArtTones.size]

/**
 * Placeholder that sets the start of [name] in heavy display type, cropped
 * by the tile's edge. Thumbnails show the first letter; covers show the
 * first word.
 */
@Composable
fun NameArt(name: String, modifier: Modifier = Modifier, wordMode: Boolean = false) {
    val (bg, fg) = toneFor(name)
    val trimmed = name.trim().ifEmpty { "K" }
    BoxWithConstraints(modifier.background(bg).clearAndSetSemantics { }) {
        val density = LocalDensity.current
        if (wordMode) {
            val word = trimmed.substringBefore(' ').removeSuffix("'s").removeSuffix("’s")
            val size = with(density) { (maxHeight * 0.64f).toSp() }
            Text(
                word,
                color = fg,
                style = TextStyle(
                    fontFamily = DisplayFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = size,
                    lineHeight = size,
                    letterSpacing = (-0.03).em,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .offset(x = (-3).dp, y = maxHeight * 0.17f),
            )
        } else {
            val size = with(density) { (maxWidth * 0.8f).toSp() }
            Text(
                trimmed.take(1).uppercase(),
                color = fg,
                style = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.Black, fontSize = size, lineHeight = size),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .offset(x = maxWidth * 0.1f, y = maxWidth * 0.24f),
            )
        }
    }
}

/** Photo from the backend; shows [placeholder] while loading, on error, or when there is none. */
@Composable
fun RemoteImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit,
) {
    val base = LocalAppContainer.current.imageBaseUrl
    Box(modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        if (path.isNullOrBlank()) {
            placeholder()
        } else {
            SubcomposeAsyncImage(
                model = if (path.startsWith("http")) path else base + path,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
                loading = { placeholder() },
                error = { placeholder() },
            )
        }
    }
}

/** Square product photo, or name art when there is no photo. */
@Composable
fun ProductImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    name: String? = contentDescription,
    shape: Shape = MaterialTheme.shapes.medium,
) {
    RemoteImage(path, contentDescription, modifier.size(size).clip(shape)) {
        NameArt(name ?: "Kuhadala", Modifier.fillMaxSize())
    }
}

/** Wide cover for a store: its photo if it has one, else its name as art. */
@Composable
fun StoreCover(name: String, imagePath: String?, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large) {
    RemoteImage(imagePath, contentDescription = null, modifier = modifier.clip(shape)) {
        NameArt(name, Modifier.fillMaxSize(), wordMode = true)
    }
}

/** Big number tile for dashboards. The bar on top carries the status color. */
@Composable
fun StatTile(label: String, value: String, colors: StatusColors, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else Modifier),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(Spacing.lg)) {
            Box(Modifier.size(width = 24.dp, height = 5.dp).background(colors.content, CircleShape))
            Spacer(Modifier.height(Spacing.md))
            Text(value, style = MaterialTheme.typography.displaySmall.merge(MoneyStyle))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        modifier = modifier.padding(top = Spacing.xl, bottom = Spacing.xs),
    )
}
