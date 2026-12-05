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
    val hasExplicitPosition: Boolean = playbackPositionMs >= 0L,
)

data class SessionCommitRequest(
    val sessionId: Long,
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
        val sessionId: Long,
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
        var maxObservedPositionMs: Long = 0L,
        var hasReportedNonZeroPosition: Boolean = false,
        var persistedRowId: Long? = null,
        var lastPersistedDurationMs: Long = 0L,
    )

    private var nextSessionId: Long = 1L
    private var current: ActiveSession? = null

    fun currentListenedMs(nowMs: Long): Long {
        val s = current ?: return 0L
        val running = s.activePlayStartedAtMs?.let { (nowMs - it).coerceIn(0L, 120_000L) } ?: 0L
        val raw = s.accumulatedPlayMs + running
        return if (s.trackLengthMs >= MIN_ROLLOVER_TRACK_MS) {
            raw.coerceAtMost(s.trackLengthMs)
        } else {
            raw
        }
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
                rollOverCompletedLoops(existing, nowMs, requests)
                finalizeSession(current ?: existing, nowMs)?.let { requests.add(it) }
            }
            current = createSession(nextKey, event, nowMs)
            return requests
        }

        // Same track: accrue time if currently playing
        accrueRunningTime(existing, nowMs)

        // Update metadata / artwork before any rollover so finalized plays keep best metadata
        mergeMetadata(existing, event)

        val pos = event.playbackPositionMs.coerceAtLeast(0L)
        val trackLen = existing.trackLengthMs

        // 1. Explicit replay detection: position jumped back near the start
        val positionDroppedFromProgress = event.isPlaying &&
            event.hasExplicitPosition &&
            pos <= REPLAY_START_WINDOW_MS &&
            existing.hasReportedNonZeroPosition &&
            existing.maxObservedPositionMs >= MIN_PROGRESS_FOR_REPLAY_MS &&
            (existing.maxObservedPositionMs - pos) >= MIN_DROP_FOR_REPLAY_MS &&
            existing.accumulatedPlayMs >= minScrobbleMs

        // 2. Boundary loop detection when player only sends position=0 at track start/loop
        val boundaryLoopNearEnd = event.isPlaying &&
            event.hasExplicitPosition &&
            pos <= REPLAY_START_WINDOW_MS &&
            trackLen >= MIN_ROLLOVER_TRACK_MS &&
            existing.accumulatedPlayMs >= (trackLen * BOUNDARY_LOOP_RATIO).toLong()

        if (positionDroppedFromProgress || boundaryLoopNearEnd) {
            // Clamp slight overshoot on loop to real track length
            if (trackLen >= MIN_ROLLOVER_TRACK_MS && existing.accumulatedPlayMs > trackLen) {
                existing.accumulatedPlayMs = trackLen
            }
            finalizeSession(existing, nowMs)?.let { requests.add(it) }
            val fresh = createSession(nextKey, event, nowMs).apply {
                if (coverArtPath.isNullOrBlank()) coverArtPath = existing.coverArtPath
                if (artistImagePath.isNullOrBlank()) artistImagePath = existing.artistImagePath
                if (genreTag.isNullOrBlank()) genreTag = existing.genreTag
                if (albumName == "Single" && existing.albumName != "Single") albumName = existing.albumName
                if (trackLengthMs <= 0L && existing.trackLengthMs > 0L) trackLengthMs = existing.trackLengthMs
            }
            current = fresh
            return requests
        }

        // 3. Silent repeat-one rollover if accumulated time passed full track length
        rollOverCompletedLoops(existing, nowMs, requests)
        val active = current ?: existing

        if (event.hasExplicitPosition) {
            recordObservedPosition(active, pos)
        }

        active.activePlayStartedAtMs = if (event.isPlaying) nowMs else null

        if (shouldPersist(active, forceOnPause = !event.isPlaying)) {
            requests.add(buildCommitRequest(active))
        }

        return requests
    }

    fun onHeartbeat(
        nowMs: Long,
        livePositionMs: Long? = null,
    ): List<SessionCommitRequest> {
        val s = current ?: return emptyList()
        if (s.activePlayStartedAtMs == null) return emptyList()
        val requests = mutableListOf<SessionCommitRequest>()

        accrueRunningTime(s, nowMs)
        s.activePlayStartedAtMs = nowMs

        // Detect replay caught directly by polling extrapolated PlaybackState position
        if (livePositionMs != null && livePositionMs >= 0L) {
            val wrappedBack = livePositionMs <= REPLAY_START_WINDOW_MS &&
                s.hasReportedNonZeroPosition &&
                s.maxObservedPositionMs >= MIN_PROGRESS_FOR_REPLAY_MS &&
                (s.maxObservedPositionMs - livePositionMs) >= MIN_DROP_FOR_REPLAY_MS &&
                s.accumulatedPlayMs >= minScrobbleMs

            val boundaryWrapped = livePositionMs <= REPLAY_START_WINDOW_MS &&
                s.trackLengthMs >= MIN_ROLLOVER_TRACK_MS &&
                s.accumulatedPlayMs >= (s.trackLengthMs * BOUNDARY_LOOP_RATIO).toLong()

            if (wrappedBack || boundaryWrapped) {
                val trackLen = s.trackLengthMs
                if (trackLen >= MIN_ROLLOVER_TRACK_MS && s.accumulatedPlayMs > trackLen) {
                    s.accumulatedPlayMs = trackLen
                }
                finalizeSession(s, nowMs)?.let { requests.add(it) }
                val restarted = cloneForNextLoop(s, startedAtMs = nowMs, carryOverMs = livePositionMs.coerceAtMost(REPLAY_START_WINDOW_MS))
                recordObservedPosition(restarted, livePositionMs)
                current = restarted
                return requests
            }
            recordObservedPosition(s, livePositionMs)
        }

        // Silent rollover when a track loops continuously past its full duration
        rollOverCompletedLoops(s, nowMs, requests)
        val active = current ?: return requests

        if (shouldPersist(active, forceOnPause = false)) {
            requests.add(buildCommitRequest(active))
        }
        return requests
    }

    fun onSessionCleared(nowMs: Long): List<SessionCommitRequest> {
        val s = current ?: return emptyList()
        val requests = mutableListOf<SessionCommitRequest>()
        accrueRunningTime(s, nowMs)
        rollOverCompletedLoops(s, nowMs, requests)
        val tail = current
        current = null
        if (tail != null) {
            finalizeSession(tail, nowMs)?.let { requests.add(it) }
        }
        return requests
    }

    fun attachPersistedRowId(sessionId: Long, rowId: Long, savedDurationMs: Long) {
        val s = current ?: return
        if (s.sessionId == sessionId) {
            s.persistedRowId = rowId
            s.lastPersistedDurationMs = maxOf(s.lastPersistedDurationMs, savedDurationMs)
        }
    }

    fun updateActiveArtwork(
        artistName: String,
        trackTitle: String,
        coverArtPath: String?,
        artistImagePath: String?,
    ) {
        val s = current ?: return
        if (s.artistName.equals(artistName, ignoreCase = true)) {
            if (!artistImagePath.isNullOrBlank()) {
                s.artistImagePath = artistImagePath
            }
            if (s.trackTitle.equals(trackTitle, ignoreCase = true) && !coverArtPath.isNullOrBlank()) {
                s.coverArtPath = coverArtPath
            }
        }
    }

    private fun rollOverCompletedLoops(
        session: ActiveSession,
        nowMs: Long,
        requests: MutableList<SessionCommitRequest>,
    ) {
        var active = session
        val trackLen = active.trackLengthMs
        if (trackLen < MIN_ROLLOVER_TRACK_MS) return

        var guard = 0
        while (active.accumulatedPlayMs >= trackLen + LOOP_OVERSHOOT_GRACE_MS && guard++ < 12) {
            val overflow = active.accumulatedPlayMs - trackLen
            active.accumulatedPlayMs = trackLen
            active.activePlayStartedAtMs = null
            finalizeSession(active, nowMs)?.let { requests.add(it) }

            val nextStart = (nowMs - overflow).coerceAtLeast(active.startedAtMs + trackLen)
            val next = cloneForNextLoop(active, startedAtMs = nextStart, carryOverMs = overflow)
            next.activePlayStartedAtMs = nowMs
            current = next
            active = next
        }
    }

    private fun cloneForNextLoop(
        previous: ActiveSession,
        startedAtMs: Long,
        carryOverMs: Long,
    ): ActiveSession {
        return ActiveSession(
            sessionId = nextSessionId++,
            key = previous.key,
            trackTitle = previous.trackTitle,
            artistName = previous.artistName,
            albumName = previous.albumName,
            trackLengthMs = previous.trackLengthMs,
            sourceApp = previous.sourceApp,
            sourcePackage = previous.sourcePackage,
            genreTag = previous.genreTag,
            coverArtPath = previous.coverArtPath,
            artistImagePath = previous.artistImagePath,
            startedAtMs = startedAtMs,
            accumulatedPlayMs = carryOverMs.coerceAtLeast(0L),
            activePlayStartedAtMs = startedAtMs + carryOverMs.coerceAtLeast(0L),
            lastPlaybackPositionMs = carryOverMs.coerceAtLeast(0L),
            maxObservedPositionMs = carryOverMs.coerceAtLeast(0L),
            hasReportedNonZeroPosition = carryOverMs > 0L,
            persistedRowId = null,
            lastPersistedDurationMs = 0L,
        )
    }

    private fun mergeMetadata(existing: ActiveSession, event: TrackedMediaEvent) {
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
    }

    private fun recordObservedPosition(session: ActiveSession, posMs: Long) {
        val clamped = if (session.trackLengthMs > 0L) {
            posMs.coerceIn(0L, session.trackLengthMs)
        } else {
            posMs.coerceAtLeast(0L)
        }
        session.lastPlaybackPositionMs = clamped
        if (clamped > 0L) {
            session.hasReportedNonZeroPosition = true
            if (clamped > session.maxObservedPositionMs) {
                session.maxObservedPositionMs = clamped
            }
        }
    }

    private fun finalizeSession(session: ActiveSession, nowMs: Long): SessionCommitRequest? {
        accrueRunningTime(session, nowMs)
        session.activePlayStartedAtMs = null
        if (session.trackLengthMs >= MIN_ROLLOVER_TRACK_MS &&
            session.accumulatedPlayMs > session.trackLengthMs
        ) {
            session.accumulatedPlayMs = session.trackLengthMs
        }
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
        val commitDuration = if (session.trackLengthMs >= MIN_ROLLOVER_TRACK_MS) {
            session.accumulatedPlayMs.coerceAtMost(session.trackLengthMs)
        } else {
            session.accumulatedPlayMs
        }
        session.lastPersistedDurationMs = commitDuration
        return SessionCommitRequest(
            sessionId = session.sessionId,
            existingRowId = session.persistedRowId,
            trackTitle = session.trackTitle,
            artistName = session.artistName,
            albumName = session.albumName,
            listenedDurationMs = commitDuration,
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
        val initialPos = event.playbackPositionMs.coerceAtLeast(0L)
        return ActiveSession(
            sessionId = nextSessionId++,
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
            lastPlaybackPositionMs = initialPos,
            maxObservedPositionMs = initialPos,
            hasReportedNonZeroPosition = event.hasExplicitPosition && initialPos > 0L,
        )
    }

    companion object {
        private const val REPLAY_START_WINDOW_MS = 12_000L
        private const val MIN_PROGRESS_FOR_REPLAY_MS = 25_000L
        private const val MIN_DROP_FOR_REPLAY_MS = 20_000L
        private const val MIN_ROLLOVER_TRACK_MS = 30_000L
        private const val LOOP_OVERSHOOT_GRACE_MS = 3_000L
        private const val BOUNDARY_LOOP_RATIO = 0.80

        fun buildKey(artistName: String, trackTitle: String, sourcePackage: String): String {
            return "${artistName.trim().lowercase(Locale.US)}|${trackTitle.trim().lowercase(Locale.US)}|${sourcePackage.trim().lowercase(Locale.US)}"
        }
    }
}
