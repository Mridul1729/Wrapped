package com.example.service

import java.util.Locale

data class TrackedMediaEvent(
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val trackLengthMs: Long,
    val playbackPositionMs: Long,
    val isPlaying: Boolean,
    val sourceApp: String,
    val sourcePackage: String,
    val genreTag: String? = null,
    val coverArtPath: String? = null,
    val artistImagePath: String? = null,
)

data class SessionCommitRequest(
    val existingRowId: Long?,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val listenedDurationMs: Long,
    val trackLengthMs: Long,
    val startedAtMs: Long,
    val sourceApp: String,
    val sourcePackage: String,
    val genreTag: String?,
    val coverArtPath: String?,
    val artistImagePath: String?,
    val isNewScrobble: Boolean,
)

class PlaybackSessionTracker(
    private val minScrobbleMs: Long = 15_000L,
    private val persistStepMs: Long = 10_000L,
) {
    data class ActiveSession(
        val key: String,
        var trackTitle: String,
        var artistName: String,
        var albumName: String,
        var trackLengthMs: Long,
        var sourceApp: String,
        var sourcePackage: String,
        var genreTag: String?,
        var coverArtPath: String?,
        var artistImagePath: String?,
        val startedAtMs: Long,
        var accumulatedPlayMs: Long = 0L,
        var activePlayStartedAtMs: Long? = null,
        var lastPlaybackPositionMs: Long = 0L,
        var persistedRowId: Long? = null,
        var lastPersistedDurationMs: Long = 0L,
    )

    private var current: ActiveSession? = null

    fun currentListenedMs(nowMs: Long): Long {
        val s = current ?: return 0L
        val running = s.activePlayStartedAtMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return s.accumulatedPlayMs + running
    }

    fun activeSessionSnapshot(): ActiveSession? = current

    fun onMediaUpdate(
        event: TrackedMediaEvent,
        nowMs: Long,
    ): List<SessionCommitRequest> {
        val requests = mutableListOf<SessionCommitRequest>()
        val nextKey = buildKey(event.artistName, event.trackTitle, event.sourcePackage)
        val existing = current

        if (existing == null || existing.key != nextKey) {
            if (existing != null) {
                finalizeSession(existing, nowMs)?.let { requests.add(it) }
            }
            current = createSession(nextKey, event, nowMs)
            return requests
        }

        // Same track: accrue time if currently playing
        accrueRunningTime(existing, nowMs)

        // Detect full replay of same track (seeked back near start after playing >= 35s)
        val isReplaySeekBack = event.isPlaying &&
            event.playbackPositionMs in 0L..8_000L &&
            existing.lastPlaybackPositionMs >= 35_000L &&
            existing.accumulatedPlayMs >= 30_000L

        if (isReplaySeekBack) {
            finalizeSession(existing, nowMs)?.let { requests.add(it) }
            current = createSession(nextKey, event, nowMs)
            return requests
        }

        // Update metadata / artwork if arrived asynchronously
        if (event.albumName.isNotBlank() && existing.albumName == "Single") {
            existing.albumName = event.albumName
        }
        if (event.trackLengthMs > 0L && existing.trackLengthMs <= 0L) {
            existing.trackLengthMs = event.trackLengthMs
        }
        if (!event.genreTag.isNullOrBlank() && existing.genreTag.isNullOrBlank()) {
            existing.genreTag = event.genreTag
        }
        if (!event.coverArtPath.isNullOrBlank()) {
            existing.coverArtPath = event.coverArtPath
        }
        if (!event.artistImagePath.isNullOrBlank()) {
            existing.artistImagePath = event.artistImagePath
        }
        if (event.playbackPositionMs >= 0L) {
            existing.lastPlaybackPositionMs = event.playbackPositionMs
        }

        existing.activePlayStartedAtMs = if (event.isPlaying) nowMs else null

        // Persist if paused after threshold or if enough new time accumulated
        if (shouldPersist(existing, forceOnPause = !event.isPlaying)) {
            requests.add(buildCommitRequest(existing))
        }

        return requests
    }

    fun onHeartbeat(nowMs: Long): SessionCommitRequest? {
        val s = current ?: return null
        if (s.activePlayStartedAtMs == null) return null
        accrueRunningTime(s, nowMs)
        s.activePlayStartedAtMs = nowMs
        return if (shouldPersist(s, forceOnPause = false)) {
            buildCommitRequest(s)
        } else {
            null
        }
    }

    fun onSessionCleared(nowMs: Long): SessionCommitRequest? {
        val s = current ?: return null
        current = null
        return finalizeSession(s, nowMs)
    }

    fun attachPersistedRowId(key: String, rowId: Long, savedDurationMs: Long) {
        val s = current ?: return
        if (s.key == key) {
            s.persistedRowId = rowId
            s.lastPersistedDurationMs = maxOf(s.lastPersistedDurationMs, savedDurationMs)
        }
    }

    private fun finalizeSession(session: ActiveSession, nowMs: Long): SessionCommitRequest? {
        accrueRunningTime(session, nowMs)
        session.activePlayStartedAtMs = null
        if (session.accumulatedPlayMs < minScrobbleMs) {
            return null
        }
        if (session.persistedRowId != null &&
            session.accumulatedPlayMs - session.lastPersistedDurationMs < 2_000L
        ) {
            return null
        }
        return buildCommitRequest(session)
    }

    private fun accrueRunningTime(session: ActiveSession, nowMs: Long) {
        val start = session.activePlayStartedAtMs ?: return
        val delta = (nowMs - start).coerceIn(0L, 120_000L)
        session.accumulatedPlayMs += delta
        session.activePlayStartedAtMs = nowMs
    }

    private fun shouldPersist(session: ActiveSession, forceOnPause: Boolean): Boolean {
        if (session.accumulatedPlayMs < minScrobbleMs) return false
        if (session.persistedRowId == null) return true
        val delta = session.accumulatedPlayMs - session.lastPersistedDurationMs
        return if (forceOnPause) delta >= 2_000L else delta >= persistStepMs
    }

    private fun buildCommitRequest(session: ActiveSession): SessionCommitRequest {
        val isNew = session.persistedRowId == null
        session.lastPersistedDurationMs = session.accumulatedPlayMs
        return SessionCommitRequest(
            existingRowId = session.persistedRowId,
            trackTitle = session.trackTitle,
            artistName = session.artistName,
            albumName = session.albumName,
            listenedDurationMs = session.accumulatedPlayMs,
            trackLengthMs = session.trackLengthMs,
            startedAtMs = session.startedAtMs,
            sourceApp = session.sourceApp,
            sourcePackage = session.sourcePackage,
            genreTag = session.genreTag,
            coverArtPath = session.coverArtPath,
            artistImagePath = session.artistImagePath,
            isNewScrobble = isNew,
        )
    }

    private fun createSession(
        key: String,
        event: TrackedMediaEvent,
        nowMs: Long,
    ): ActiveSession {
        return ActiveSession(
            key = key,
            trackTitle = event.trackTitle,
            artistName = event.artistName,
            albumName = event.albumName.ifBlank { "Single" },
            trackLengthMs = event.trackLengthMs.coerceAtLeast(0L),
            sourceApp = event.sourceApp,
            sourcePackage = event.sourcePackage,
            genreTag = event.genreTag,
            coverArtPath = event.coverArtPath,
            artistImagePath = event.artistImagePath,
            startedAtMs = nowMs,
            accumulatedPlayMs = 0L,
            activePlayStartedAtMs = if (event.isPlaying) nowMs else null,
            lastPlaybackPositionMs = event.playbackPositionMs.coerceAtLeast(0L),
        )
    }

    companion object {
        fun buildKey(artistName: String, trackTitle: String, sourcePackage: String): String {
            return "${artistName.trim().lowercase(Locale.US)}|${trackTitle.trim().lowercase(Locale.US)}|${sourcePackage.trim().lowercase(Locale.US)}"
        }
    }
}
