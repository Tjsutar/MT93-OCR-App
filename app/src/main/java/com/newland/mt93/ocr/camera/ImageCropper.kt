package com.newland.mt93.ocr.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.newland.mt93.ocr.model.OcrBoundingBox
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Normalized crop rectangle in 0f..1f coordinates relative to the image dimensions.
 */
data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun clamped(): NormalizedCropRect {
        val l = left.coerceIn(0f, 0.95f)
        val t = top.coerceIn(0f, 0.95f)
        val r = right.coerceIn(l + 0.05f, 1f)
        val b = bottom.coerceIn(t + 0.05f, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    companion object {
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)
        val DEFAULT_LABEL = NormalizedCropRect(0.08f, 0.20f, 0.92f, 0.80f)
    }
}

object ImageCropper {

    /**
     * Decodes an image file with subsampling to limit memory usage on handheld devices,
     * and applies EXIF orientation so the resulting bitmap is upright.
     */
    fun decodeAndOrient(file: File, maxDimension: Int = 2048): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)

        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Failed to decode captured image.")

        val exif = ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        val oriented = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        return resizeForOcr(oriented, maxDimension)
    }

    fun cropNormalized(source: Bitmap, rect: NormalizedCropRect): Bitmap {
        val safe = rect.clamped()
        val x = (safe.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val y = (safe.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val w = ((safe.right - safe.left) * source.width).roundToInt()
            .coerceIn(1, source.width - x)
        val h = ((safe.bottom - safe.top) * source.height).roundToInt()
            .coerceIn(1, source.height - y)
        return Bitmap.createBitmap(source, x, y, w, h)
    }

    fun cropPixelBox(source: Bitmap, box: OcrBoundingBox, paddingPx: Int = 24): Bitmap {
        val x = (box.left - paddingPx).coerceIn(0, source.width - 1)
        val y = (box.top - paddingPx).coerceIn(0, source.height - 1)
        val right = (box.right + paddingPx).coerceIn(x + 1, source.width)
        val bottom = (box.bottom + paddingPx).coerceIn(y + 1, source.height)
        return Bitmap.createBitmap(source, x, y, right - x, bottom - y)
    }

    fun resizeForOcr(source: Bitmap, maxDimension: Int = 1600): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimension) return source

        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true).also {
            if (it !== source) source.recycle()
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        var w = width
        var h = height
        while (max(w, h) / 2 >= maxDimension) {
            sampleSize *= 2
            w /= 2
            h /= 2
        }
        return sampleSize
    }
}
