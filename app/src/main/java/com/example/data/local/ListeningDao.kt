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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ListeningEventEntity): Long

    @Query(
        "UPDATE listening_events SET durationMs = :durationMs, " +
            "artworkUrl = COALESCE(:artworkUrl, artworkUrl), " +
            "artistImageUrl = COALESCE(:artistImageUrl, artistImageUrl) " +
            "WHERE id = :id",
    )
    suspend fun updateSessionProgress(
        id: Long,
        durationMs: Long,
        artworkUrl: String?,
        artistImageUrl: String?,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<ListeningEventEntity>)

    @Query(
        "SELECT artistImageUrl FROM listening_events " +
            "WHERE LOWER(artistName) = LOWER(:artistName) AND artistImageUrl IS NOT NULL " +
            "ORDER BY playedAtMs DESC LIMIT 1",
    )
    suspend fun findLatestArtistImage(artistName: String): String?

    @Query(
        "SELECT artworkUrl FROM listening_events " +
            "WHERE LOWER(artistName) = LOWER(:artistName) AND artworkUrl IS NOT NULL " +
            "ORDER BY playedAtMs DESC LIMIT 1",
    )
    suspend fun findLatestCoverForArtist(artistName: String): String?

    @Query("DELETE FROM listening_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM listening_events")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM listening_events")
    suspend fun countAll(): Int
}
