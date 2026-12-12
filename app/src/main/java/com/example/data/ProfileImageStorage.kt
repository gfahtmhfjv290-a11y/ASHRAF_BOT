package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

object ProfileImageStorage {

    private const val AVATAR_MAX_DIM = 240
    private const val AVATAR_MAX_BYTES = 55_000
    private const val BG_MAX_WIDTH = 640
    private const val BG_MAX_HEIGHT = 360
    private const val BG_MAX_BYTES = 85_000

    /**
     * Converts a picked Photo Picker URI into a permanent Base64 data URI
     * (`data:image/jpeg;base64,...`) AND caches a local file backup so the image
     * never disappears when temporary Android Picker URI permissions expire.
     */
    suspend fun encodePickedImageForProfile(
        context: Context,
        uri: Uri,
        isAvatar: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = decodeBitmapFromUri(context, uri)
                ?: throw IllegalStateException("تعذر قراءة الصورة المختارة")

            val scaled = if (isAvatar) {
                scaleBitmapFit(rawBitmap, AVATAR_MAX_DIM, AVATAR_MAX_DIM)
            } else {
                scaleBitmapFit(rawBitmap, BG_MAX_WIDTH, BG_MAX_HEIGHT)
            }
            if (scaled !== rawBitmap) {
                rawBitmap.recycle()
            }

            val maxBytes = if (isAvatar) AVATAR_MAX_BYTES else BG_MAX_BYTES
            var jpegBytes = compressToMaxSize(scaled, maxBytes)
            if (jpegBytes.size > maxBytes) {
                val smaller = scaleBitmapFit(scaled, scaled.width / 2, scaled.height / 2)
                if (smaller !== scaled) {
                    scaled.recycle()
                }
                jpegBytes = compressToMaxSize(smaller, maxBytes)
                smaller.recycle()
            } else {
                scaled.recycle()
            }

            // Save local file backup inside permanent app storage
            runCatching {
                val dir = File(context.filesDir, "profile_cache").apply { mkdirs() }
                val fileName = if (isAvatar) "last_avatar.jpg" else "last_bg.jpg"
                File(dir, fileName).writeBytes(jpegBytes)
            }

            val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64"
        }
    }

    suspend fun uriToBase64DataUrl(
        context: Context,
        uri: Uri,
        maxDimension: Int = 420
    ): String = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = decodeBitmapFromUri(context, uri) ?: return@runCatching ""
            val scaled = scaleBitmapFit(rawBitmap, maxDimension, maxDimension)
            if (scaled !== rawBitmap) rawBitmap.recycle()
            val jpegBytes = compressToMaxSize(scaled, BG_MAX_BYTES)
            scaled.recycle()
            val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64"
        }.getOrDefault("")
    }

    /**
     * Resolves a stored avatarUrl/profileBgUrl into a Coil-compatible model:
     * - `data:image/...;base64,...` -> decoded ByteArray (always works offline & across restarts)
     * - `http(s)://...` -> URL string
     * - `file://...` -> File if it still exists
     * - `content://...` -> Uri only if app still holds read permission, otherwise null
     */
    fun resolveCoilModel(context: Context, rawUrl: String): Any? {
        val url = rawUrl.trim()
        if (url.isBlank()) return null

        if (url.startsWith("data:image/", ignoreCase = true)) {
            val commaIdx = url.indexOf(',')
            if (commaIdx in 0 until url.length - 1) {
                val payload = url.substring(commaIdx + 1)
                return runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
            }
            return null
        }

        if (url.startsWith("https://", ignoreCase = true)) {
            return url
        }

        if (url.startsWith("file://", ignoreCase = true)) {
            val path = Uri.parse(url).path ?: return null
            val file = File(path)
            return if (file.exists() && file.canRead()) file else null
        }

        if (url.startsWith("content://", ignoreCase = true)) {
            val uri = Uri.parse(url)
            val readable = runCatching {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }.getOrDefault(false)
            return if (readable) uri else null
        }

        return url
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val maxSide = maxOf(w, h)
                if (maxSide > 1024) {
                    val scale = 1024f / maxSide.toFloat()
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / sampleSize > 1024) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }
    }

    private fun scaleBitmapFit(bitmap: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxW && h <= maxH) return bitmap
        val ratio = minOf(maxW.toFloat() / w.toFloat(), maxH.toFloat() / h.toFloat())
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun compressToMaxSize(bitmap: Bitmap, maxBytes: Int): ByteArray {
        val qualities = intArrayOf(82, 72, 62, 52, 42, 34)
        var best = ByteArray(0)
        for (q in qualities) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
            best = baos.toByteArray()
            if (best.size <= maxBytes) break
        }
        return best
    }
}
