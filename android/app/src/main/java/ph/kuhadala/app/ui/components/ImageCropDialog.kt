package ph.kuhadala.app.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.ui.theme.Dahon
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full-screen photo crop, zoom, pan, and rotate editor.
 * Returns a compressed JPEG [ByteArray] of the exact framed region when the user taps Save.
 */
@Composable
fun ImageCropDialog(
    uri: Uri,
    aspectRatio: Float,
    title: String,
    onDismiss: () -> Unit,
    onCropped: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(uri) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var cropBoxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(uri) {
        loadError = null
        runCatching { ImageCompressor.decodeForEditing(context, uri) }
            .onSuccess { bmp ->
                sourceBitmap = bmp
                workingBitmap = bmp
                zoom = 1f
                offset = Offset.Zero
            }
            .onFailure { loadError = "Could not load that photo. Try another image." }
    }

    fun clampOffset(raw: Offset, currentZoom: Float, bmp: Bitmap?, box: IntSize): Offset {
        if (bmp == null || box.width == 0 || box.height == 0) return Offset.Zero
        val baseScale = max(box.width.toFloat() / bmp.width, box.height.toFloat() / bmp.height)
        val dispW = bmp.width * baseScale * currentZoom
        val dispH = bmp.height * baseScale * currentZoom
        val maxX = max(0f, (dispW - box.width) / 2f)
        val maxY = max(0f, (dispH - box.height) / 2f)
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY),
        )
    }

    fun rotateBy(degrees: Float) {
        val current = workingBitmap ?: return
        scope.launch {
            val rotated = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(
                    current,
                    0,
                    0,
                    current.width,
                    current.height,
                    Matrix().apply { postRotate(degrees) },
                    true,
                )
            }
            workingBitmap = rotated
            zoom = 1f
            offset = Offset.Zero
        }
    }

    fun saveCrop() {
        val bmp = workingBitmap ?: return
        val box = cropBoxSize
        if (saving || box.width == 0 || box.height == 0) return
        saving = true
        scope.launch {
            val result = runCatching {
                val cropped = withContext(Dispatchers.Default) {
                    val baseScale = max(box.width.toFloat() / bmp.width, box.height.toFloat() / bmp.height)
                    val totalScale = baseScale * zoom
                    val srcW = (box.width / totalScale).coerceAtMost(bmp.width.toFloat())
                    val srcH = (box.height / totalScale).coerceAtMost(bmp.height.toFloat())
                    val centerX = bmp.width / 2f - offset.x / totalScale
                    val centerY = bmp.height / 2f - offset.y / totalScale
                    val left = (centerX - srcW / 2f).coerceIn(0f, max(0f, bmp.width - srcW)).roundToInt()
                    val top = (centerY - srcH / 2f).coerceIn(0f, max(0f, bmp.height - srcH)).roundToInt()
                    val w = srcW.roundToInt().coerceIn(1, bmp.width - left)
                    val h = srcH.roundToInt().coerceIn(1, bmp.height - top)
                    Bitmap.createBitmap(bmp, left, top, w, h)
                }
                ImageCompressor.encodeJpeg(cropped)
            }
            saving = false
            result.onSuccess { onCropped(it) }
                .onFailure { loadError = "Could not save cropped photo." }
        }
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF101318))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !saving, onClick = onDismiss),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1F242D),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !saving && workingBitmap != null, onClick = ::saveCrop),
                    shape = RoundedCornerShape(12.dp),
                    color = Dahon,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (saving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                        Text(
                            text = if (saving) "Saving…" else "Save",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Crop stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadError != null -> {
                        Text(loadError!!, color = Color(0xFFFFB4AB), fontSize = 14.sp)
                    }
                    workingBitmap == null -> {
                        CircularProgressIndicator(color = Dahon)
                    }
                    else -> {
                        val bmp = workingBitmap!!
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(aspectRatio)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clipToBounds()
                                    .background(Color.Black)
                                    .onSizeChanged { newSize ->
                                        cropBoxSize = newSize
                                        offset = clampOffset(offset, zoom, bmp, newSize)
                                    }
                                    .pointerInput(bmp) {
                                        detectTransformGestures { _, pan, gestureZoom, _ ->
                                            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                            zoom = nextZoom
                                            offset = clampOffset(offset + pan, nextZoom, bmp, cropBoxSize)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = zoom
                                            scaleY = zoom
                                            translationX = offset.x
                                            translationY = offset.y
                                        },
                                )

                                // Rule-of-thirds grid overlay
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val gridColor = Color.White.copy(alpha = 0.35f)
                                    val thirdW = size.width / 3f
                                    val thirdH = size.height / 3f
                                    drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1.dp.toPx())
                                    drawLine(gridColor, Offset(thirdW * 2, 0f), Offset(thirdW * 2, size.height), strokeWidth = 1.dp.toPx())
                                    drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1.dp.toPx())
                                    drawLine(gridColor, Offset(0f, thirdH * 2), Offset(size.width, thirdH * 2), strokeWidth = 1.dp.toPx())
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(16.dp)),
                                )
                            }

                            Text(
                                text = "Pinch or drag to position inside the frame",
                                color = Color(0xFFB0B8C4),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            // Bottom controls: Zoom slider + Rotate Left / Rotate Right / Reset
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF181C23),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom", tint = Color(0xFFD5DCE6), modifier = Modifier.size(20.dp))
                        Slider(
                            value = zoom,
                            onValueChange = { next ->
                                zoom = next
                                offset = clampOffset(offset, next, workingBitmap, cropBoxSize)
                            },
                            valueRange = 1f..4f,
                            enabled = workingBitmap != null && !saving,
                            colors = SliderDefaults.colors(
                                thumbColor = Dahon,
                                activeTrackColor = Dahon,
                                inactiveTrackColor = Color(0xFF333A47),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${String.format("%.1f", zoom)}×",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CropToolButton(
                            icon = Icons.AutoMirrored.Filled.RotateLeft,
                            label = "Rotate left",
                            enabled = workingBitmap != null && !saving,
                            modifier = Modifier.weight(1f),
                            onClick = { rotateBy(-90f) },
                        )
                        CropToolButton(
                            icon = Icons.AutoMirrored.Filled.RotateRight,
                            label = "Rotate right",
                            enabled = workingBitmap != null && !saving,
                            modifier = Modifier.weight(1f),
                            onClick = { rotateBy(90f) },
                        )
                        CropToolButton(
                            icon = Icons.Filled.Refresh,
                            label = "Reset",
                            enabled = sourceBitmap != null && !saving,
                            modifier = Modifier.weight(0.85f),
                            onClick = {
                                workingBitmap = sourceBitmap
                                zoom = 1f
                                offset = Offset.Zero
                            },
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun CropToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF252B36),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
            Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
