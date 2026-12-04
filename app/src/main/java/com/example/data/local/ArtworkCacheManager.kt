package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

class ArtworkCacheManager(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "phases_art/covers").apply { mkdirs() }
    }

    private val artistsDir: File by lazy {
        File(context.filesDir, "phases_art/artists").apply { mkdirs() }
    }

    fun saveCoverArtwork(
        bitmap: Bitmap?,
        artistName: String,
        albumOrTrack: String,
    ): String? {
        if (bitmap == null || bitmap.isRecycled) return null
        val key = stableKey("${artistName.trim().lowercase(Locale.US)}|${albumOrTrack.trim().lowercase(Locale.US)}")
        val target = File(coversDir, "cover_$key.jpg")
        return saveBitmapToFile(bitmap, target)
    }

    fun saveArtistArtwork(
        bitmap: Bitmap?,
        artistName: String,
    ): String? {
        if (bitmap == null || bitmap.isRecycled) return null
        val key = stableKey(artistName.trim().lowercase(Locale.US))
        val target = File(artistsDir, "artist_$key.jpg")
        return saveBitmapToFile(bitmap, target)
    }

    fun saveArtworkFromUriString(
        uriString: String?,
        artistName: String,
        albumOrTrack: String,
    ): String? {
        if (uriString.isNullOrBlank()) return null
        if (uriString.startsWith("/")) {
            val file = File(uriString)
            if (file.exists()) return uriString
        }
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (parsed.scheme == "content" || parsed.scheme == "file") {
            val bitmap = runCatching {
                context.contentResolver.openInputStream(parsed)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
            if (bitmap != null) {
                return saveCoverArtwork(bitmap, artistName, albumOrTrack)
            }
        }
        if (parsed.scheme == "http" || parsed.scheme == "https") {
            return uriString
        }
        return null
    }

    fun clearAllArtwork() {
        coversDir.listFiles()?.forEach { it.delete() }
        artistsDir.listFiles()?.forEach { it.delete() }
    }

    private fun saveBitmapToFile(bitmap: Bitmap, target: File): String? {
        return runCatching {
            val scaled = scaleDownIfNeeded(bitmap, maxSizePx = 512)
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
            target.absolutePath
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxSizePx: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return bitmap
        val maxDim = maxOf(w, h)
        if (maxDim <= maxSizePx) return bitmap
        val scale = maxSizePx.toFloat() / maxDim.toFloat()
        val newW = (w * scale).toInt().coerceAtLeast(1)
        val newH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun stableKey(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
