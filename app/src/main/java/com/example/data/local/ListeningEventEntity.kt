package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "listening_events")
data class ListeningEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val durationMs: Long,
    val trackLengthMs: Long = 0L,
    val playedAtMs: Long,
    val playCount: Int = 1,
    val sourceApp: String,
    val sourcePackage: String = "",
    val genreTag: String,
    val artworkUrl: String? = null,
    val artistImageUrl: String? = null,
)
