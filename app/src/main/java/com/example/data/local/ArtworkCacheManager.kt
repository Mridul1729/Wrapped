package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ArtworkCacheManager(context: Context) {

    private val appContext = context.applicationContext

    private val coversDir: File by lazy {
        File(appContext.filesDir, "phases_art/covers").apply { mkdirs() }
    }

    private val artistsDir: File by lazy {
        File(appContext.filesDir, "phases_art/artists").apply { mkdirs() }
    }

    fun isVerifiedArtistPortrait(path: String?): Boolean {
        if (path.isNullOrBlank() || !path.startsWith("/")) return false
        val file = File(path)
        return file.exists() && file.name.startsWith("portrait_") && file.length() > 1024L
    }

    fun getExistingArtistPortrait(artistName: String): String? {
        val prefix = "portrait_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return runCatching {
            artistsDir.listFiles()
                ?.firstOrNull { it.name.startsWith(prefix) && it.length() > 1024L }
                ?.absolutePath
        }.getOrNull()
    }

    fun isHighResLocalFile(path: String?, minEdgePx: Int = 200): Boolean {
        if (path.isNullOrBlank() || !path.startsWith("/")) return false
        return runCatching {
            val file = File(path)
            if (!file.exists() || file.length() < 2048L) return@runCatching false
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth >= minEdgePx && opts.outHeight >= minEdgePx
        }.getOrDefault(false)
    }

    /**
     * Converts Android 8+ HARDWARE bitmaps into bounded software ARGB_8888 copies so
     * getPixel(), createScaledBitmap(), and compress() never crash with IllegalStateException.
     */
    fun toBoundedSoftwareCopy(source: Bitmap?, maxSizePx: Int = 640): Bitmap? {
        if (source == null || source.isRecycled) return null
        return runCatching {
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return@runCatching null

            val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                source.config == Bitmap.Config.HARDWARE
            val software = if (isHardware) {
                source.copy(Bitmap.Config.ARGB_8888, false) ?: return@runCatching null
            } else {
                source
            }

            val maxDim = maxOf(w, h)
            val result = if (maxDim > maxSizePx) {
                val scale = maxSizePx.toFloat() / maxDim.toFloat()
                val newW = (w * scale).toInt().coerceAtLeast(1)
                val newH = (h * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(software, newW, newH, true)
            } else if (software === source) {
                software.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                software
            }

            if (software !== source && software !== result && !software.isRecycled) {
                software.recycle()
            }
            result
        }.getOrNull()
    }

    fun isValidArtworkBitmap(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled) return false
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            if (w < 48 || h < 48) return@runCatching false

            val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                bitmap.config == Bitmap.Config.HARDWARE
            // Avoid calling getPixel() on HARDWARE bitmaps (throws IllegalStateException on Android 8+)
            if (isHardware) return@runCatching true

            // Reject solid single-color placeholder rectangles (common when notifications boot up)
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
        }.getOrDefault(false)
    }

    fun saveCoverArtwork(
        bitmap: Bitmap?,
        artistName: String,
        trackOrAlbum: String,
    ): String? {
        val src = bitmap ?: return null
        if (!isValidArtworkBitmap(src)) return null
        val prefix = "cover_${stableKey("${artistName.trim().lowercase(Locale.US)}|${trackOrAlbum.trim().lowercase(Locale.US)}")}_"
        return saveBitmapWithContentHash(src, coversDir, prefix, maxSizePx = 640)
    }

    fun saveVerifiedArtistPortrait(
        bitmap: Bitmap?,
        artistName: String,
    ): String? {
        val src = bitmap ?: return null
        if (!isValidArtworkBitmap(src)) return null
        val prefix = "portrait_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return saveBitmapWithContentHash(src, artistsDir, prefix, maxSizePx = 640)
    }

    fun saveFallbackArtistArtwork(
        bitmap: Bitmap?,
        artistName: String,
    ): String? {
        // Never overwrite an already verified artist portrait with an album cover
        getExistingArtistPortrait(artistName)?.let { return it }
        val src = bitmap ?: return null
        if (!isValidArtworkBitmap(src)) return null
        val prefix = "artist_${stableKey(artistName.trim().lowercase(Locale.US))}_"
        return saveBitmapWithContentHash(src, artistsDir, prefix, maxSizePx = 512)
    }

    fun saveArtworkFromUriString(
        uriString: String?,
        artistName: String,
        trackOrAlbum: String,
    ): String? {
        if (uriString.isNullOrBlank()) return null
        if (uriString.startsWith("/")) {
            val file = File(uriString)
            if (file.exists() && file.length() > 512L) return uriString
        }
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (parsed.scheme == "content" || parsed.scheme == "file") {
            val bytes = runCatching {
                appContext.contentResolver.openInputStream(parsed)?.use { stream ->
                    readBoundedBytes(stream, MAX_IMAGE_DOWNLOAD_BYTES)
                }
            }.getOrNull()
            val bitmap = bytes?.let { decodeSampledBitmap(it, maxEdgePx = 640) }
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
        runCatching {
            coversDir.listFiles()?.forEach { it.delete() }
            artistsDir.listFiles()?.forEach { it.delete() }
        }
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
                    val bytes = conn.inputStream.use { stream ->
                        readBoundedBytes(stream, MAX_IMAGE_DOWNLOAD_BYTES)
                    } ?: return@runCatching null
                    decodeSampledBitmap(bytes, maxEdgePx = 640)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxEdgePx * 2 ||
            (bounds.outHeight / sampleSize) > maxEdgePx * 2
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun saveBitmapWithContentHash(
        bitmap: Bitmap,
        dir: File,
        prefix: String,
        maxSizePx: Int,
    ): String? {
        return runCatching {
            val softwareCopy = toBoundedSoftwareCopy(bitmap, maxSizePx = maxSizePx) ?: return@runCatching null
            if (!isValidArtworkBitmap(softwareCopy)) {
                if (!softwareCopy.isRecycled) softwareCopy.recycle()
                return@runCatching null
            }
            val baos = ByteArrayOutputStream()
            softwareCopy.compress(Bitmap.CompressFormat.JPEG, 90, baos)
            if (!softwareCopy.isRecycled) {
                softwareCopy.recycle()
            }
            val bytes = baos.toByteArray()
            if (bytes.size < 512) return@runCatching null

            val contentHash = stableBytesKey(bytes)
            val target = File(dir, "$prefix$contentHash.jpg")
            if (target.exists() && target.length() == bytes.size.toLong()) {
                return@runCatching target.absolutePath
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

    private fun stableKey(raw: String): String {
        return stableBytesKey(raw.toByteArray(Charsets.UTF_8)).take(14)
    }

    private fun stableBytesKey(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_IMAGE_DOWNLOAD_BYTES = 5 * 1024 * 1024
    }
}
