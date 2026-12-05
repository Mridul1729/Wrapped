package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ArtworkCacheManager(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "phases_art/covers").apply { mkdirs() }
    }

    private val artistsDir: File by lazy {
        File(context.filesDir, "phases_art/artists").apply { mkdirs() }
    }

    fun isVerifiedArtistPortrait(path: String?): Boolean {
        if (path.isNullOrBlank() || !path.startsWith("/")) return false
        val file = File(path)
        return file.exists() && file.name.startsWith("portrait_")
    }

    fun getExistingArtistPortrait(artistName: String): String? {
        val prefix = "portrait_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return artistsDir.listFiles()
            ?.firstOrNull { it.name.startsWith(prefix) && it.length() > 1024L }
            ?.absolutePath
    }

    fun isHighResLocalFile(path: String?, minEdgePx: Int = 200): Boolean {
        if (path.isNullOrBlank() || !path.startsWith("/")) return false
        val file = File(path)
        if (!file.exists() || file.length() < 2048L) return false
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth >= minEdgePx && opts.outHeight >= minEdgePx
    }

    fun isValidArtworkBitmap(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled) return false
        val w = bitmap.width
        val h = bitmap.height
        if (w < 48 || h < 48) return false

        // Reject solid single-color placeholder rectangles (common when notifications boot up)
        return runCatching {
            val samples = intArrayOf(
                bitmap.getPixel(w / 4, h / 4),
                bitmap.getPixel(w / 2, h / 2),
                bitmap.getPixel((w * 3) / 4, (h * 3) / 4),
                bitmap.getPixel(w / 4, (h * 3) / 4),
                bitmap.getPixel((w * 3) / 4, h / 4),
            )
            val first = samples[0]
            val r0 = Color.red(first)
            val g0 = Color.green(first)
            val b0 = Color.blue(first)
            samples.any { px ->
                val dr = kotlin.math.abs(Color.red(px) - r0)
                val dg = kotlin.math.abs(Color.green(px) - g0)
                val db = kotlin.math.abs(Color.blue(px) - b0)
                dr + dg + db > 18
            }
        }.getOrDefault(true)
    }

    fun saveCoverArtwork(
        bitmap: Bitmap?,
        artistName: String,
        trackOrAlbum: String,
    ): String? {
        if (!isValidArtworkBitmap(bitmap)) return null
        val prefix = "cover_${stableKey("${artistName.trim().lowercase(Locale.US)}|${trackOrAlbum.trim().lowercase(Locale.US)}")}_"
        return saveBitmapWithContentHash(bitmap!!, coversDir, prefix, maxSizePx = 640)
    }

    fun saveVerifiedArtistPortrait(
        bitmap: Bitmap?,
        artistName: String,
    ): String? {
        if (!isValidArtworkBitmap(bitmap)) return null
        val prefix = "portrait_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return saveBitmapWithContentHash(bitmap!!, artistsDir, prefix, maxSizePx = 640)
    }

    fun saveFallbackArtistArtwork(
        bitmap: Bitmap?,
        artistName: String,
    ): String? {
        // Never overwrite an already verified artist portrait with an album cover
        getExistingArtistPortrait(artistName)?.let { return it }
        if (!isValidArtworkBitmap(bitmap)) return null
        val prefix = "artist_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return saveBitmapWithContentHash(bitmap!!, artistsDir, prefix, maxSizePx = 512)
    }

    fun saveArtworkFromUriString(
        uriString: String?,
        artistName: String,
        trackOrAlbum: String,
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
                val saved = saveCoverArtwork(bitmap, artistName, trackOrAlbum)
                if (!bitmap.isRecycled) bitmap.recycle()
                return saved
            }
        }
        if (parsed.scheme == "http" || parsed.scheme == "https") {
            return downloadAndSaveCover(uriString, artistName, trackOrAlbum)
        }
        return null
    }

    fun downloadAndSaveCover(
        imageUrl: String?,
        artistName: String,
        trackOrAlbum: String,
    ): String? {
        val bmp = downloadBitmap(imageUrl) ?: return null
        val saved = saveCoverArtwork(bmp, artistName, trackOrAlbum)
        if (!bmp.isRecycled) bmp.recycle()
        return saved
    }

    fun downloadAndSaveArtistPortrait(
        imageUrl: String?,
        artistName: String,
    ): String? {
        val bmp = downloadBitmap(imageUrl) ?: return null
        val saved = saveVerifiedArtistPortrait(bmp, artistName)
        if (!bmp.isRecycled) bmp.recycle()
        return saved
    }

    fun clearAllArtwork() {
        coversDir.listFiles()?.forEach { it.delete() }
        artistsDir.listFiles()?.forEach { it.delete() }
    }

    private fun downloadBitmap(imageUrl: String?): Bitmap? {
        if (imageUrl.isNullOrBlank()) return null
        if (!imageUrl.startsWith("https://") && !imageUrl.startsWith("http://")) return null
        return runCatching {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PhasesAndroid/1.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun saveBitmapWithContentHash(
        bitmap: Bitmap,
        dir: File,
        prefix: String,
        maxSizePx: Int,
    ): String? {
        return runCatching {
            val scaled = scaleDownIfNeeded(bitmap, maxSizePx = maxSizePx)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
            val bytes = baos.toByteArray()
            if (bytes.size < 512) return null

            val contentHash = stableBytesKey(bytes)
            val target = File(dir, "$prefix$contentHash.jpg")
            if (target.exists() && target.length() == bytes.size.toLong()) {
                return target.absolutePath
            }

            // Remove older versions for this key so storage stays lean & Coil never sees stale paths
            dir.listFiles()
                ?.filter { it.name.startsWith(prefix) && it.name != target.name }
                ?.forEach { it.delete() }

            FileOutputStream(target).use { out ->
                out.write(bytes)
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
        return stableBytesKey(raw.toByteArray(Charsets.UTF_8)).take(14)
    }

    private fun stableBytesKey(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
