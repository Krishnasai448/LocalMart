package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class CompressedImage(
    val bytes: ByteArray,
    val contentType: String,
    val extension: String
)

/**
 * Compresses images locally on-device using native Android APIs (100% free, zero paid APIs).
 * Keeps uploads compact (~100-450 KB) to preserve Supabase Free 1 GB storage quota.
 */
object ImageCompressor {
    private const val MAX_DIMENSION = 1280
    private const val MAX_INPUT_BYTES = 20L * 1024L * 1024L // 20 MB raw guard
    private const val MAX_OUTPUT_BYTES = 2 * 1024 * 1024    // 2 MB target cap

    private val allowedMimeTypes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    suspend fun compress(context: Context, uri: Uri, quality: Int = 78): Result<CompressedImage> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri)?.lowercase()
                if (mime != null && mime !in allowedMimeTypes) {
                    return@withContext Result.failure(IllegalArgumentException("Only JPEG, PNG, or WebP images are allowed."))
                }

                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > MAX_INPUT_BYTES) {
                        return@withContext Result.failure(IllegalArgumentException("Image is too large (max 20 MB before compression)."))
                    }
                }

                // Read bounds first
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return@withContext Result.failure(IllegalArgumentException("Could not read selected image."))
                }

                // Calculate inSampleSize power of 2
                var sampleSize = 1
                var w = bounds.outWidth
                var h = bounds.outHeight
                while (w / 2 >= MAX_DIMENSION || h / 2 >= MAX_DIMENSION) {
                    w /= 2
                    h /= 2
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val rawBitmap = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalArgumentException("Failed to decode image."))

                // Apply EXIF rotation
                val orientation = try {
                    resolver.openInputStream(uri)?.use {
                        ExifInterface(it).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                } catch (_: Exception) {
                    ExifInterface.ORIENTATION_NORMAL
                }

                val oriented = rotateIfNeeded(rawBitmap, orientation)
                val scaled = scaleDownIfNeeded(oriented, MAX_DIMENSION)

                // Use WebP (smaller) on API 30+, JPEG otherwise
                val useWebP = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                val format = if (useWebP) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                val contentType = if (useWebP) "image/webp" else "image/jpeg"
                val ext = if (useWebP) "webp" else "jpg"

                var currentQuality = quality
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(format, currentQuality, out)
                    bytes = out.toByteArray()
                    currentQuality -= 10
                } while (bytes.size > MAX_OUTPUT_BYTES && currentQuality >= 40)

                if (scaled !== rawBitmap && !scaled.isRecycled) scaled.recycle()
                if (oriented !== rawBitmap && oriented !== scaled && !oriented.isRecycled) oriented.recycle()
                if (!rawBitmap.isRecycled) rawBitmap.recycle()

                if (bytes.size > 4_800_000) {
                    return@withContext Result.failure(IllegalArgumentException("Compressed image exceeds storage limit (5 MB)."))
                }

                Result.success(CompressedImage(bytes, contentType, ext))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
