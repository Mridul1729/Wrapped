package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ListeningVaultRepository(
    private val dao: ListeningDao,
    private val artworkCacheManager: ArtworkCacheManager? = null,
) {
    val allEvents: Flow<List<ListeningEventEntity>> = dao.observeAllEvents()

    suspend fun upsertTrackedSession(
        existingRowId: Long?,
        trackTitle: String,
        artistName: String,
        albumName: String,
        listenedDurationMs: Long,
        trackLengthMs: Long,
        startedAtMs: Long,
        sourceApp: String,
        sourcePackage: String,
        genreTag: String?,
        artworkUrl: String?,
        artistImageUrl: String?,
    ): Long? {
        if (trackTitle.isBlank() || artistName.isBlank()) return existingRowId
        val safeDuration = listenedDurationMs.coerceAtLeast(1_000L)
        val resolvedArtistPhoto = artistImageUrl
            ?: artworkUrl
            ?: dao.findLatestArtistImage(artistName)
            ?: dao.findLatestCoverForArtist(artistName)
        val resolvedCover = artworkUrl ?: resolvedArtistPhoto

        return if (existingRowId == null) {
            dao.insertEvent(
                ListeningEventEntity(
                    trackTitle = trackTitle.trim(),
                    artistName = artistName.trim(),
                    albumName = albumName.trim().ifBlank { "Single" },
                    durationMs = safeDuration,
                    trackLengthMs = trackLengthMs.coerceAtLeast(0L),
                    playedAtMs = startedAtMs,
                    playCount = 1,
                    sourceApp = sourceApp.ifBlank { "Music Player" },
                    sourcePackage = sourcePackage,
                    genreTag = genreTag?.takeIf { it.isNotBlank() }
                        ?: SpotifyHistoryParser.inferGenre(artistName, trackTitle),
                    artworkUrl = resolvedCover,
                    artistImageUrl = resolvedArtistPhoto,
                ),
            )
        } else {
            dao.updateSessionProgress(
                id = existingRowId,
                durationMs = safeDuration,
                artworkUrl = resolvedCover,
                artistImageUrl = resolvedArtistPhoto,
            )
            existingRowId
        }
    }

    suspend fun importSpotifyHistory(events: List<ListeningEventEntity>) {
        if (events.isEmpty()) return
        events.chunked(250).forEach { batch ->
            dao.insertEvents(batch)
        }
    }

    suspend fun deleteEvent(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
        artworkCacheManager?.clearAllArtwork()
    }
}
