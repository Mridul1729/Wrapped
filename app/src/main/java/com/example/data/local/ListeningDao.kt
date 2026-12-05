package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningDao {
    @Query("SELECT * FROM listening_events ORDER BY playedAtMs DESC")
    fun observeAllEvents(): Flow<List<ListeningEventEntity>>

    @Query("SELECT * FROM listening_events ORDER BY playedAtMs DESC")
    suspend fun getAllEventsOnce(): List<ListeningEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ListeningEventEntity): Long

    @Query(
        "UPDATE listening_events SET durationMs = :durationMs, " +
            "trackLengthMs = CASE WHEN :trackLengthMs > 0 THEN :trackLengthMs ELSE trackLengthMs END, " +
            "albumName = CASE WHEN :albumName != 'Single' AND (albumName = 'Single' OR albumName = '') THEN :albumName ELSE albumName END, " +
            "artworkUrl = COALESCE(:artworkUrl, artworkUrl), " +
            "artistImageUrl = COALESCE(:artistImageUrl, artistImageUrl) " +
            "WHERE id = :id",
    )
    suspend fun updateSessionProgress(
        id: Long,
        durationMs: Long,
        trackLengthMs: Long,
        albumName: String,
        artworkUrl: String?,
        artistImageUrl: String?,
    )

    @Query(
        "UPDATE listening_events SET artistImageUrl = :artistImageUrl " +
            "WHERE LOWER(artistName) = LOWER(:artistName)",
    )
    suspend fun updateArtistPortraitForArtist(artistName: String, artistImageUrl: String)

    @Query(
        "UPDATE listening_events SET " +
            "artworkUrl = COALESCE(:artworkUrl, artworkUrl), " +
            "albumName = COALESCE(:albumName, albumName), " +
            "genreTag = COALESCE(:genreTag, genreTag) " +
            "WHERE LOWER(artistName) = LOWER(:artistName) AND LOWER(trackTitle) = LOWER(:trackTitle)",
    )
    suspend fun updateTrackMetadata(
        artistName: String,
        trackTitle: String,
        artworkUrl: String?,
        albumName: String?,
        genreTag: String?,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<ListeningEventEntity>)

    @Query(
        "SELECT artistImageUrl FROM listening_events " +
            "WHERE LOWER(artistName) = LOWER(:artistName) AND artistImageUrl IS NOT NULL " +
            "ORDER BY CASE WHEN artistImageUrl LIKE '%/portrait_%' THEN 0 ELSE 1 END, playedAtMs DESC LIMIT 1",
    )
    suspend fun findLatestArtistImage(artistName: String): String?

    @Query(
        "SELECT artworkUrl FROM listening_events " +
            "WHERE LOWER(artistName) = LOWER(:artistName) AND LOWER(trackTitle) = LOWER(:trackTitle) AND artworkUrl IS NOT NULL " +
            "ORDER BY playedAtMs DESC LIMIT 1",
    )
    suspend fun findLatestCoverForTrack(artistName: String, trackTitle: String): String?

    @Query("DELETE FROM listening_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM listening_events WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM listening_events")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM listening_events")
    suspend fun countAll(): Int
}
