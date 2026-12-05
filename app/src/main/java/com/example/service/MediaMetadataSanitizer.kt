package com.example.service

import java.util.Locale

data class CleanedTrackMetadata(
    val trackTitle: String,
    val artistName: String,
    val primaryArtistName: String,
    val albumName: String,
)

object MediaMetadataSanitizer {

    private val AUDIO_EXT_REGEX = Regex("\\.(mp3|flac|m4a|wav|ogg|aac|opus|wma|alac|webm)$", RegexOption.IGNORE_CASE)
    private val TOPIC_SUFFIX_REGEX = Regex("\\s*[-–—]\\s*Topic$", RegexOption.IGNORE_CASE)
    private val VEVO_SUFFIX_REGEX = Regex("(?<=\\w)VEVO$")
    private val OFFICIAL_TAG_REGEX = Regex(
        "\\s*[\\(\\[]\\s*(official\\s*(music\\s*)?(video|audio|lyric(s)?\\s*video|visualizer)|lyrics?|hd|4k|hq|explicit|audio\\s*only)\\s*[\\)\\]]",
        RegexOption.IGNORE_CASE,
    )
    private val FEAT_SPLIT_REGEX = Regex("\\s+(feat\\.?|ft\\.?|featuring|with)\\s+", RegexOption.IGNORE_CASE)
    private val BULLET_SEPARATORS = listOf(" • ", " · ", " — ", " | ")
    private val DURATION_SUFFIX_REGEX = Regex("\\s*[•·|—-]\\s*\\d{1,2}:\\d{2}\\s*$")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{Nd}]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun clean(
        rawTitle: String,
        rawArtist: String?,
        rawAlbum: String?,
    ): CleanedTrackMetadata {
        var title = cleanWhitespace(rawTitle)
        var artist = cleanWhitespace(rawArtist.orEmpty())
        var album = cleanWhitespace(rawAlbum.orEmpty())

        // Strip file extensions from local audio players (e.g. "After Hours.mp3")
        title = AUDIO_EXT_REGEX.replace(title, "").trim()

        // Strip trailing durations jammed into artist/album notifications (e.g. "Artist • 3:42")
        artist = DURATION_SUFFIX_REGEX.replace(artist, "").trim()
        album = DURATION_SUFFIX_REGEX.replace(album, "").trim()

        // Split "Artist • Album" or "Artist — Album" when players pack both into EXTRA_TEXT
        for (sep in BULLET_SEPARATORS) {
            if (artist.contains(sep)) {
                val left = artist.substringBefore(sep).trim()
                val right = artist.substringAfter(sep).trim()
                if (left.isNotBlank()) {
                    artist = left
                    if (album.isBlank() && right.isNotBlank() && !right.equals(title, ignoreCase = true)) {
                        album = right
                    }
                }
                break
            }
        }

        // If artist is blank / "Unknown" and title is formatted "Artist - Song", split cleanly
        val artistMissing = artist.isBlank() ||
            artist.equals("unknown", ignoreCase = true) ||
            artist.equals("unknown artist", ignoreCase = true) ||
            artist.equals("<unknown>", ignoreCase = true)

        if (artistMissing && title.contains(" - ")) {
            val maybeArtist = title.substringBefore(" - ").trim()
            val maybeTitle = title.substringAfter(" - ").trim()
            if (maybeArtist.isNotBlank() && maybeTitle.isNotBlank() && maybeArtist.length <= 60) {
                artist = maybeArtist
                title = maybeTitle
            }
        }

        // Remove noisy video/audio tags like "(Official Music Video)" or "[Lyrics]"
        val strippedTitle = OFFICIAL_TAG_REGEX.replace(title, "").trim()
        if (strippedTitle.isNotBlank()) {
            title = strippedTitle
        }

        // Clean YouTube Music "- Topic" and VEVO channel suffixes
        artist = TOPIC_SUFFIX_REGEX.replace(artist, "").trim()
        artist = VEVO_SUFFIX_REGEX.replace(artist, "").trim()

        // Normalize unknown placeholders
        if (artist.isBlank() ||
            artist.equals("<unknown>", ignoreCase = true) ||
            artist.equals("unknown", ignoreCase = true)
        ) {
            artist = "Unknown Artist"
        }

        if (album.isBlank() ||
            album.equals("<unknown>", ignoreCase = true) ||
            album.equals("unknown", ignoreCase = true) ||
            album.equals("unknown album", ignoreCase = true) ||
            album.equals("local playback", ignoreCase = true)
        ) {
            album = "Single"
        } else {
            album = OFFICIAL_TAG_REGEX.replace(album, "").trim().ifBlank { "Single" }
        }

        val primaryArtist = extractPrimaryArtist(artist)
        val displayArtist = if (artist.contains(",")) {
            artist.split(",").map { it.trim() }.filter { it.isNotBlank() }.joinToString(", ")
        } else {
            artist
        }

        return CleanedTrackMetadata(
            trackTitle = title,
            artistName = primaryArtist.ifBlank { displayArtist },
            primaryArtistName = primaryArtist,
            albumName = album,
        )
    }

    fun extractPrimaryArtist(artist: String): String {
        val cleaned = TOPIC_SUFFIX_REGEX.replace(cleanWhitespace(artist), "").trim()
        if (cleaned.isBlank()) return "Unknown Artist"
        val withoutFeat = FEAT_SPLIT_REGEX.split(cleaned, limit = 2).first().trim()
        val firstInList = when {
            withoutFeat.contains(";") -> withoutFeat.substringBefore(";").trim()
            withoutFeat.contains(" / ") -> withoutFeat.substringBefore(" / ").trim()
            withoutFeat.contains(",") -> {
                val head = withoutFeat.substringBefore(",").trim()
                // Preserve names like "Tyler, The Creator"
                if (withoutFeat.startsWith("tyler, the creator", ignoreCase = true) ||
                    withoutFeat.startsWith("earth, wind", ignoreCase = true) ||
                    withoutFeat.startsWith("crosby, stills", ignoreCase = true)
                ) {
                    withoutFeat
                } else {
                    head
                }
            }
            else -> withoutFeat
        }
        return firstInList.ifBlank { cleaned }
    }

    /**
     * Checks whether two track titles refer to the same track (used to prevent attaching
     * a stale notification cover bitmap from the previous song to the next song).
     */
    fun titlesMatch(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        val na = normalizeForMatch(AUDIO_EXT_REGEX.replace(OFFICIAL_TAG_REGEX.replace(a, ""), ""))
        val nb = normalizeForMatch(AUDIO_EXT_REGEX.replace(OFFICIAL_TAG_REGEX.replace(b, ""), ""))
        if (na.isBlank() || nb.isBlank()) return false
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    fun artistsMatch(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        val na = normalizeForMatch(extractPrimaryArtist(a))
        val nb = normalizeForMatch(extractPrimaryArtist(b))
        if (na.isBlank() || nb.isBlank()) return false
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    fun normalizeForMatch(raw: String): String {
        return NON_ALNUM_REGEX.replace(raw.lowercase(Locale.US), " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun cleanWhitespace(raw: String): String {
        return raw
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
