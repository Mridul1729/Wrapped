package com.example.data.local

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

object SpotifyHistoryParser {

    private val isoFormatMillis = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val isoFormatSec = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val accountDataFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun parseJson(jsonText: String): List<ListeningEventEntity> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("events")
                    ?: root.optJSONArray("history")
                    ?: root.optJSONArray("items")
                    ?: JSONArray()
            }
            else -> return emptyList()
        }

        val results = ArrayList<ListeningEventEntity>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseSingleObject(obj)?.let { results.add(it) }
        }
        return results
    }

    private fun parseSingleObject(obj: JSONObject): ListeningEventEntity? {
        // Format A: Spotify Extended Streaming History (Streaming_History_Audio_*.json)
        val extendedTrack = obj.optString("master_metadata_track_name").takeIf { it.isNotBlank() && it != "null" }
        val extendedArtist = obj.optString("master_metadata_album_artist_name").takeIf { it.isNotBlank() && it != "null" }
        val extendedAlbum = obj.optString("master_metadata_album_album_name").takeIf { it.isNotBlank() && it != "null" }
        val extendedMs = obj.optLong("ms_played", -1L)
        val extendedTs = obj.optString("ts").takeIf { it.isNotBlank() && it != "null" }

        if (extendedTrack != null && extendedArtist != null && extendedMs > 0L) {
            if (extendedMs < 15_000L) return null
            val playedAt = parseTimestamp(extendedTs) ?: System.currentTimeMillis()
            return ListeningEventEntity(
                trackTitle = extendedTrack,
                artistName = extendedArtist,
                albumName = extendedAlbum ?: "Single",
                durationMs = extendedMs,
                trackLengthMs = extendedMs,
                playedAtMs = playedAt,
                playCount = 1,
                sourceApp = "Spotify Export",
                sourcePackage = "com.spotify.music",
                genreTag = inferGenre(extendedArtist, extendedTrack),
            )
        }

        // Format B: Spotify Account Data (StreamingHistory_music_*.json)
        val legacyTrack = obj.optString("trackName").takeIf { it.isNotBlank() && it != "null" }
        val legacyArtist = obj.optString("artistName").takeIf { it.isNotBlank() && it != "null" }
        val legacyMs = obj.optLong("msPlayed", -1L)
        val legacyEndTime = obj.optString("endTime").takeIf { it.isNotBlank() && it != "null" }

        if (legacyTrack != null && legacyArtist != null && legacyMs > 0L) {
            if (legacyMs < 15_000L) return null
            val playedAt = parseTimestamp(legacyEndTime) ?: System.currentTimeMillis()
            return ListeningEventEntity(
                trackTitle = legacyTrack,
                artistName = legacyArtist,
                albumName = "Spotify History",
                durationMs = legacyMs,
                trackLengthMs = legacyMs,
                playedAtMs = playedAt,
                playCount = 1,
                sourceApp = "Spotify Export",
                sourcePackage = "com.spotify.music",
                genreTag = inferGenre(legacyArtist, legacyTrack),
            )
        }

        // Format C: Generic Local_Wrapped JSON format
        val genericTrack = obj.optString("track")
            .ifBlank { obj.optString("trackTitle") }
            .ifBlank { obj.optString("title") }
        val genericArtist = obj.optString("artist")
            .ifBlank { obj.optString("artistName") }
        val genericMs = obj.optLong("durationMs", obj.optLong("duration_ms", 180_000L))
        val genericTs = obj.optLong("playedAtMs", obj.optLong("timestamp", 0L))

        if (genericTrack.isNotBlank() && genericArtist.isNotBlank() && genericMs >= 15_000L) {
            return ListeningEventEntity(
                trackTitle = genericTrack,
                artistName = genericArtist,
                albumName = obj.optString("album", "Local Vault"),
                durationMs = genericMs,
                trackLengthMs = genericMs,
                playedAtMs = if (genericTs > 0L) genericTs else System.currentTimeMillis(),
                playCount = obj.optInt("playCount", 1).coerceAtLeast(1),
                sourceApp = obj.optString("sourceApp", "Local JSON"),
                sourcePackage = obj.optString("sourcePackage", ""),
                genreTag = obj.optString("genre").ifBlank { inferGenre(genericArtist, genericTrack) },
                artworkUrl = obj.optString("artworkUrl").takeIf { it.isNotBlank() && it != "null" },
                artistImageUrl = obj.optString("artistImageUrl").takeIf { it.isNotBlank() && it != "null" },
            )
        }

        return null
    }

    private fun parseTimestamp(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching { isoFormatSec.parse(raw)?.time }.getOrNull()
            ?: runCatching { isoFormatMillis.parse(raw)?.time }.getOrNull()
            ?: runCatching { accountDataFormat.parse(raw)?.time }.getOrNull()
    }

    fun inferGenre(artist: String, track: String): String {
        val key = "$artist $track".lowercase(Locale.US)
        return when {
            key.contains("fred") || key.contains("four tet") || key.contains("disclosure") ||
                key.contains("bicep") || key.contains("skrillex") || key.contains("daft punk") ||
                key.contains("kaytranada") || key.contains("jamie xx") ->
                "Electronic • Dance"
            key.contains("khruangbin") || key.contains("tame") || key.contains("leon") ||
                key.contains("pink floyd") || key.contains("mac demarco") ->
                "Psychedelic • Indie"
            key.contains("caroline") || key.contains("charli") || key.contains("magdalena") ||
                key.contains("fka") || key.contains("billie") || key.contains("lorde") ->
                "Alt Pop • Synth"
            key.contains("weeknd") || key.contains("frank") || key.contains("sza") ||
                key.contains("sampha") || key.contains("daniel caesar") || key.contains("brent") ->
                "R&B • Soul"
            key.contains("kendrick") || key.contains("drake") || key.contains("kanye") ||
                key.contains("travis") || key.contains("tyler") || key.contains("j. cole") ->
                "Hip-Hop • Rap"
            key.contains("radiohead") || key.contains("strokes") || key.contains("arctic") ||
                key.contains("mitski") || key.contains("nirvana") || key.contains("deftones") ->
                "Alt Rock • Indie"
            key.contains("arijit") || key.contains("pritam") || key.contains("rahman") ||
                key.contains("diljit") || key.contains("ap dhillon") || key.contains("anuv") ->
                "Desi Indie • Pop"
            key.contains("lofi") || key.contains("ambient") || key.contains("piano") ||
                key.contains("sleep") || key.contains("study") ->
                "Ambient • Focus"
            else -> "Late-Night Mix"
        }
    }
}
