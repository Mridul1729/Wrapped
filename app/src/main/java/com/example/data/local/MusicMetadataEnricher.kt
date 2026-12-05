package com.example.data.local

import com.example.service.MediaMetadataSanitizer
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class EnrichedTrackMetadata(
    val coverArtPath: String? = null,
    val artistPortraitPath: String? = null,
    val albumName: String? = null,
    val genreTag: String? = null,
)

/**
 * Fetches real artist portraits, high-resolution album covers, album titles, and accurate genres
 * from unauthenticated public music catalogs (Deezer + iTunes) and caches images locally on-device.
 */
class MusicMetadataEnricher(
    private val artworkCache: ArtworkCacheManager,
) {
    private val artistAttemptedAt = ConcurrentHashMap<String, Long>()
    private val trackAttemptedAt = ConcurrentHashMap<String, Long>()

    suspend fun enrich(
        artistName: String,
        trackTitle: String,
        currentCoverPath: String?,
        currentArtistImagePath: String?,
        currentAlbumName: String,
        currentGenreTag: String,
        forceRefresh: Boolean = false,
    ): EnrichedTrackMetadata = withContext(Dispatchers.IO) {
        val primaryArtist = MediaMetadataSanitizer.extractPrimaryArtist(artistName)
        if (primaryArtist.isBlank() || primaryArtist.equals("Unknown Artist", ignoreCase = true)) {
            return@withContext EnrichedTrackMetadata()
        }

        val now = System.currentTimeMillis()
        val artistKey = MediaMetadataSanitizer.normalizeForMatch(primaryArtist)
        val trackKey = "$artistKey|${MediaMetadataSanitizer.normalizeForMatch(trackTitle)}"

        var resolvedArtistPortrait = artworkCache.getExistingArtistPortrait(primaryArtist)
            ?: currentArtistImagePath?.takeIf { artworkCache.isVerifiedArtistPortrait(it) }
        var resolvedCover: String? = null
        var resolvedAlbum: String? = null
        var resolvedGenre: String? = null

        val needsArtistPortrait = resolvedArtistPortrait == null &&
            (forceRefresh || shouldRetry(artistAttemptedAt, artistKey, now))
        val needsCover = forceRefresh || !artworkCache.isHighResLocalFile(currentCoverPath, minEdgePx = 220)
        val needsAlbum = currentAlbumName.isBlank() ||
            currentAlbumName.equals("Single", ignoreCase = true) ||
            currentAlbumName.equals("Local Playback", ignoreCase = true) ||
            currentAlbumName.equals("Spotify History", ignoreCase = true)
        val needsGenre = currentGenreTag.isBlank() || currentGenreTag == "Late-Night Mix"
        val canQueryTrack = (needsCover || needsAlbum || needsGenre) &&
            (forceRefresh || shouldRetry(trackAttemptedAt, trackKey, now))

        // 1. Deezer Artist portrait lookup (real portrait photo, not album cover!)
        if (needsArtistPortrait) {
            artistAttemptedAt[artistKey] = now
            val portraitUrl = fetchDeezerArtistPortraitUrl(primaryArtist)
            if (portraitUrl != null) {
                resolvedArtistPortrait = artworkCache.downloadAndSaveArtistPortrait(portraitUrl, primaryArtist)
            }
        }

        // 2. Track lookup for crisp cover art, real album name, and verified genre
        if (canQueryTrack) {
            trackAttemptedAt[trackKey] = now

            // Try Deezer track search first (also yields artist picture if artist search missed)
            val deezerTrack = fetchDeezerTrackInfo(primaryArtist, trackTitle)
            if (deezerTrack != null) {
                if (needsCover && deezerTrack.coverUrl != null) {
                    resolvedCover = artworkCache.downloadAndSaveCover(deezerTrack.coverUrl, primaryArtist, trackTitle)
                }
                if (resolvedArtistPortrait == null && deezerTrack.artistPictureUrl != null) {
                    resolvedArtistPortrait = artworkCache.downloadAndSaveArtistPortrait(
                        deezerTrack.artistPictureUrl,
                        primaryArtist,
                    )
                }
                if (needsAlbum && !deezerTrack.albumTitle.isNullOrBlank()) {
                    resolvedAlbum = deezerTrack.albumTitle
                }
            }

            // Try iTunes Search API for high-res 600x600 cover fallback & accurate genre name
            if (needsGenre || (needsCover && resolvedCover == null) || (needsAlbum && resolvedAlbum == null)) {
                val itunesInfo = fetchItunesTrackInfo(primaryArtist, trackTitle)
                if (itunesInfo != null) {
                    if (needsCover && resolvedCover == null && itunesInfo.coverUrl != null) {
                        resolvedCover = artworkCache.downloadAndSaveCover(itunesInfo.coverUrl, primaryArtist, trackTitle)
                    }
                    if (needsAlbum && resolvedAlbum == null && !itunesInfo.albumTitle.isNullOrBlank()) {
                        resolvedAlbum = itunesInfo.albumTitle
                    }
                    if (needsGenre && !itunesInfo.genre.isNullOrBlank()) {
                        resolvedGenre = formatGenre(itunesInfo.genre)
                    }
                }
            }
        }

        EnrichedTrackMetadata(
            coverArtPath = resolvedCover,
            artistPortraitPath = resolvedArtistPortrait?.takeIf { it != currentArtistImagePath },
            albumName = resolvedAlbum,
            genreTag = resolvedGenre,
        )
    }

    private fun shouldRetry(cache: ConcurrentHashMap<String, Long>, key: String, now: Long): Boolean {
        val prev = cache[key] ?: return true
        return now - prev >= RETRY_COOLDOWN_MS
    }

    private fun fetchDeezerArtistPortraitUrl(artistName: String): String? {
        val encoded = URLEncoder.encode(artistName, "UTF-8")
        val body = httpGet("https://api.deezer.com/search/artist?q=$encoded&limit=5") ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val data = root.optJSONArray("data") ?: return null

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val candidateName = item.optString("name")
            if (!MediaMetadataSanitizer.artistsMatch(artistName, candidateName)) continue

            val pic = item.optString("picture_big")
                .ifBlank { item.optString("picture_xl") }
                .ifBlank { item.optString("picture_medium") }
            if (isRealDeezerImage(pic)) {
                return pic
            }
        }
        return null
    }

    private fun fetchDeezerTrackInfo(artistName: String, trackTitle: String): DeezerTrackResult? {
        val query = URLEncoder.encode("$artistName $trackTitle", "UTF-8")
        val body = httpGet("https://api.deezer.com/search/track?q=$query&limit=5") ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val data = root.optJSONArray("data") ?: return null

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val candTitle = item.optString("title")
            val candArtistObj = item.optJSONObject("artist")
            val candArtist = candArtistObj?.optString("name").orEmpty()
            if (!MediaMetadataSanitizer.artistsMatch(artistName, candArtist)) continue
            if (!MediaMetadataSanitizer.titlesMatch(trackTitle, candTitle)) continue

            val albumObj = item.optJSONObject("album")
            val cover = albumObj?.optString("cover_big")
                ?.ifBlank { albumObj.optString("cover_xl") }
                ?.ifBlank { albumObj.optString("cover_medium") }
                ?.takeIf { isRealDeezerImage(it) }
            val artistPic = candArtistObj?.optString("picture_big")
                ?.ifBlank { candArtistObj.optString("picture_medium") }
                ?.takeIf { isRealDeezerImage(it) }
            val albumTitle = albumObj?.optString("title")?.takeIf { it.isNotBlank() && it != "null" }

            return DeezerTrackResult(
                coverUrl = cover,
                artistPictureUrl = artistPic,
                albumTitle = albumTitle,
            )
        }
        return null
    }

    private fun fetchItunesTrackInfo(artistName: String, trackTitle: String): ItunesTrackResult? {
        val query = URLEncoder.encode("$artistName $trackTitle", "UTF-8")
        val body = httpGet("https://itunes.apple.com/search?term=$query&entity=song&limit=5") ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val results = root.optJSONArray("results") ?: return null

        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val candArtist = item.optString("artistName")
            val candTitle = item.optString("trackName")
            if (!MediaMetadataSanitizer.artistsMatch(artistName, candArtist)) continue
            if (!MediaMetadataSanitizer.titlesMatch(trackTitle, candTitle)) continue

            val rawArt = item.optString("artworkUrl100")
            val hiResArt = if (rawArt.isNotBlank()) {
                rawArt.replace("100x100bb", "600x600bb").replace("100x100", "600x600")
            } else {
                null
            }
            val albumTitle = item.optString("collectionName")
                .replace(" - Single", "")
                .replace(" - EP", "")
                .trim()
                .takeIf { it.isNotBlank() }
            val genre = item.optString("primaryGenreName").takeIf { it.isNotBlank() }
            return ItunesTrackResult(
                coverUrl = hiResArt,
                albumTitle = albumTitle,
                genre = genre,
            )
        }
        return null
    }

    private fun isRealDeezerImage(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.startsWith("http")) return false
        // Deezer default blank placeholder uses empty md5 segment or "images/artist//500x500"
        if (url.contains("//500x500") || url.contains("//250x250") || url.contains("//1000x1000")) return false
        if (url.contains("d41d8cd98f00b204e9800998ecf8427e")) return false
        return true
    }

    private fun formatGenre(raw: String): String {
        val trimmed = raw.trim()
        return when (trimmed.lowercase(Locale.US)) {
            "hip-hop/rap" -> "Hip-Hop • Rap"
            "r&b/soul" -> "R&B • Soul"
            "electronic", "dance" -> "Electronic • Dance"
            "alternative" -> "Alt • Indie"
            "indie pop", "indie rock" -> "Indie • Alt"
            "indian", "bollywood", "indian pop", "regional indian" -> "Desi • Pop"
            "singer/songwriter" -> "Acoustic • Indie"
            "soundtrack" -> "Soundtrack • Score"
            else -> trimmed.replace("/", " • ")
        }
    }

    private fun httpGet(urlString: String): String? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_500
                readTimeout = 4_000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PhasesAndroid/1.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private data class DeezerTrackResult(
        val coverUrl: String?,
        val artistPictureUrl: String?,
        val albumTitle: String?,
    )

    private data class ItunesTrackResult(
        val coverUrl: String?,
        val albumTitle: String?,
        val genre: String?,
    )

    companion object {
        private const val RETRY_COOLDOWN_MS = 30L * 60_000L
    }
}
