package com.example.data.local

import com.example.service.MediaMetadataSanitizer
import com.example.service.MusicAppFilter
import kotlinx.coroutines.flow.Flow

class ListeningVaultRepository(
    private val dao: ListeningDao,
    private val artworkCacheManager: ArtworkCacheManager? = null,
    private val metadataEnricher: MusicMetadataEnricher? = null,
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

        val existingVerifiedPortrait = artworkCacheManager?.getExistingArtistPortrait(artistName)
        val cachedArtistImg = existingVerifiedPortrait
            ?: artistImageUrl?.takeIf { artworkCacheManager?.isVerifiedArtistPortrait(it) == true }
            ?: dao.findLatestArtistImage(artistName)
            ?: artistImageUrl
        val resolvedCover = artworkUrl ?: dao.findLatestCoverForTrack(artistName, trackTitle)
        val resolvedArtistPhoto = cachedArtistImg ?: resolvedCover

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
                trackLengthMs = trackLengthMs.coerceAtLeast(0L),
                albumName = albumName.trim().ifBlank { "Single" },
                artworkUrl = resolvedCover,
                artistImageUrl = resolvedArtistPhoto,
            )
            existingRowId
        }
    }

    suspend fun enrichTrackAndArtist(
        artistName: String,
        trackTitle: String,
        currentCoverPath: String?,
        currentArtistImagePath: String?,
        currentAlbumName: String,
        currentGenreTag: String,
        forceRefresh: Boolean = false,
    ): EnrichedTrackMetadata? {
        val enricher = metadataEnricher ?: return null
        val enriched = enricher.enrich(
            artistName = artistName,
            trackTitle = trackTitle,
            currentCoverPath = currentCoverPath,
            currentArtistImagePath = currentArtistImagePath,
            currentAlbumName = currentAlbumName,
            currentGenreTag = currentGenreTag,
            forceRefresh = forceRefresh,
        )
        if (!enriched.artistPortraitPath.isNullOrBlank()) {
            dao.updateArtistPortraitForArtist(artistName, enriched.artistPortraitPath)
        }
        if (enriched.coverArtPath != null || enriched.albumName != null || enriched.genreTag != null) {
            dao.updateTrackMetadata(
                artistName = artistName,
                trackTitle = trackTitle,
                artworkUrl = enriched.coverArtPath,
                albumName = enriched.albumName,
                genreTag = enriched.genreTag,
            )
        }
        return enriched
    }

    /**
     * Cleans noisy artist/track names and refreshes missing/low-res covers, real artist portraits,
     * and accurate genres across existing saved plays.
     */
    suspend fun refreshVaultMetadata(): Int {
        val events = dao.getAllEventsOnce()
        if (events.isEmpty()) return 0
        var updatedCount = 0

        // Normalize unique (artist, track) pairs
        val grouped = events.groupBy { it.artistName to it.trackTitle }
        grouped.values.take(30).forEach { group ->
            val sample = group.first()
            val cleaned = MediaMetadataSanitizer.clean(
                rawTitle = sample.trackTitle,
                rawArtist = sample.artistName,
                rawAlbum = sample.albumName,
            )
            val result = enrichTrackAndArtist(
                artistName = cleaned.artistName,
                trackTitle = cleaned.trackTitle,
                currentCoverPath = sample.artworkUrl,
                currentArtistImagePath = sample.artistImageUrl,
                currentAlbumName = cleaned.albumName,
                currentGenreTag = sample.genreTag,
                forceRefresh = true,
            )
            if (result != null && (
                    result.artistPortraitPath != null ||
                        result.coverArtPath != null ||
                        result.albumName != null ||
                        result.genreTag != null
                    )
            ) {
                if (!cleaned.artistName.equals(sample.artistName, ignoreCase = true)) {
                    result.artistPortraitPath?.let { dao.updateArtistPortraitForArtist(sample.artistName, it) }
                }
                if (result.coverArtPath != null || result.albumName != null || result.genreTag != null) {
                    dao.updateTrackMetadata(
                        artistName = sample.artistName,
                        trackTitle = sample.trackTitle,
                        artworkUrl = result.coverArtPath,
                        albumName = result.albumName,
                        genreTag = result.genreTag,
                    )
                }
                updatedCount += 1
            }
        }
        return updatedCount
    }

    /**
     * Removes any previously recorded non-music / browser plays (e.g. Chrome audio from earlier).
     */
    suspend fun removeNonMusicPlays(): Int {
        val events = dao.getAllEventsOnce()
        val idsToRemove = events
            .filter { MusicAppFilter.isBrowserOrNonMusicRecord(it.sourcePackage, it.sourceApp) }
            .map { it.id }
        if (idsToRemove.isNotEmpty()) {
            idsToRemove.chunked(200).forEach { batch ->
                dao.deleteByIds(batch)
            }
        }
        return idsToRemove.size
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
