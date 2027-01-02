package ph.kuhadala.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Shrinks a picked photo to a JPEG the backend accepts (≤ ~1.8 MB, longest
 * side ≤ 1280 px). Phone photos are often 5–10 MB, and small uploads matter on
 * mobile data.
 */
object ImageCompressor {
    private const val MAX_SIDE = 1280
    private const val MAX_EDIT_SIDE = 1600
    private const val MAX_BYTES = 1_800_000

    suspend fun compress(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val decoded = decodeInternal(context, uri, MAX_SIDE)
        encodeJpegInternal(decoded)
    }

    suspend fun decodeForEditing(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        decodeInternal(context, uri, MAX_EDIT_SIDE)
    }

    suspend fun encodeJpeg(bitmap: Bitmap): ByteArray = withContext(Dispatchers.IO) {
        encodeJpegInternal(bitmap)
    }

    private fun decodeInternal(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "That file is not an image" }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not read the image")

        val rotated = applyExifRotation(context, uri, decoded)
        val factor = maxSide.toFloat() / max(rotated.width, rotated.height)
        return if (factor < 1f) {
            rotated.scale((rotated.width * factor).toInt(), (rotated.height * factor).toInt())
        } else rotated
    }

    private fun encodeJpegInternal(bitmap: Bitmap): ByteArray {
        val factor = MAX_SIDE.toFloat() / max(bitmap.width, bitmap.height)
        val finalBitmap = if (factor < 1f) {
            bitmap.scale((bitmap.width * factor).toInt().coerceAtLeast(1), (bitmap.height * factor).toInt().coerceAtLeast(1))
        } else bitmap

        var quality = 85
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > MAX_BYTES && quality >= 45)
        return bytes
    }

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: return bitmap
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }
}
