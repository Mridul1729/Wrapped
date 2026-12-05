package com.example

import com.example.data.ListeningWindow
import com.example.data.PhasesAnalytics
import com.example.data.RecapTemplateId
import com.example.data.TemplateCategory
import com.example.data.local.ListeningEventEntity
import com.example.data.local.SpotifyHistoryParser
import com.example.service.MediaMetadataSanitizer
import com.example.service.MusicAppFilter
import com.example.service.PlaybackSessionTracker
import com.example.service.TrackedMediaEvent
import com.example.ui.PhasesUiState
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `empty vault returns clean zero-data snapshot without dummy seed`() {
        val snap = PhasesAnalytics.computeSnapshot(emptyList(), ListeningWindow.THIS_CYCLE)
        assertFalse(snap.hasData)
        assertEquals(0, snap.playsCount)
        assertEquals("0 plays", snap.playsLabel)
        assertTrue(snap.rotation.isEmpty())
        assertTrue(snap.topTracks.isEmpty())
        assertTrue(snap.recentPlays.isEmpty())
    }

    @Test
    fun `three-minute song played twice silently on repeat-one counts as two 3m plays not one 6m play`() {
        val tracker = PlaybackSessionTracker(minScrobbleMs = 15_000L, persistStepMs = 10_000L)
        var t = 1_795_000_000_000L
        var nextRowId = 1L
        val savedRows = linkedMapOf<Long, Long>() // rowId -> durationMs

        fun applyCommits(commits: List<com.example.service.SessionCommitRequest>) {
            commits.forEach { c ->
                val rowId = c.existingRowId ?: (nextRowId++)
                savedRows[rowId] = c.listenedDurationMs
                tracker.attachPersistedRowId(c.sessionId, rowId, c.listenedDurationMs)
            }
        }

        val song = TrackedMediaEvent(
            trackTitle = "Starboy",
            artistName = "The Weeknd",
            albumName = "Starboy",
            trackLengthMs = 180_000L, // 3:00
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
        )
        applyCommits(tracker.onMediaUpdate(song, t))

        // Simulate 360 seconds (2 full loops of a 3-min track) in 5s heartbeats with NO position callback
        repeat(72) {
            t += 5_000L
            applyCommits(tracker.onHeartbeat(t, livePositionMs = null))
        }
        // Finalize when playback stops
        applyCommits(tracker.onSessionCleared(t))

        assertEquals("Expected 2 separate play rows, not 1 merged 6m row", 2, savedRows.size)
        val durations = savedRows.values.toList()
        assertEquals(180_000L, durations[0])
        assertEquals(180_000L, durations[1])
    }

    @Test
    fun `late async attachPersistedRowId for play 1 cannot overwrite play 2 session rowId`() {
        val tracker = PlaybackSessionTracker(minScrobbleMs = 15_000L, persistStepMs = 10_000L)
        var t = 1_795_000_000_000L

        val song = TrackedMediaEvent(
            trackTitle = "After Hours",
            artistName = "The Weeknd",
            albumName = "After Hours",
            trackLengthMs = 180_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
        )
        assertTrue(tracker.onMediaUpdate(song, t).isEmpty())

        // Listen 30s -> play #1 inserted as row 10
        t += 30_000L
        val play1Insert = tracker.onHeartbeat(t, livePositionMs = 30_000L).single()
        assertTrue(play1Insert.isNewScrobble)
        tracker.attachPersistedRowId(play1Insert.sessionId, rowId = 10L, savedDurationMs = 30_000L)

        // Continue to 175s, then restart to 0s -> finalizes play #1, starts play #2
        t += 145_000L
        val replayCommits = tracker.onMediaUpdate(song.copy(playbackPositionMs = 0L), t)
        assertEquals(1, replayCommits.size)
        val play1Final = replayCommits.single()
        assertEquals(10L, play1Final.existingRowId)

        // Simulate LATE async DB completion for play #1 arriving AFTER play #2 already started
        tracker.attachPersistedRowId(play1Final.sessionId, rowId = 10L, savedDurationMs = play1Final.listenedDurationMs)

        // Play #2 listens 25s -> MUST insert a brand-new row (existingRowId == null, different sessionId)
        t += 25_000L
        val play2Insert = tracker.onHeartbeat(t, livePositionMs = 25_000L).single()
        assertNotEquals(play1Insert.sessionId, play2Insert.sessionId)
        assertNull("Play #2 must not inherit Play #1 rowId", play2Insert.existingRowId)
        assertTrue(play2Insert.isNewScrobble)
        assertEquals(25_000L, play2Insert.listenedDurationMs)
    }

    @Test
    fun `mid-song restart detected via polled livePositionMs heartbeat starts a second play`() {
        val tracker = PlaybackSessionTracker(minScrobbleMs = 15_000L, persistStepMs = 10_000L)
        var t = 1_795_000_000_000L
        val song = TrackedMediaEvent(
            trackTitle = "Nights",
            artistName = "Frank Ocean",
            albumName = "Blonde",
            trackLengthMs = 300_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "YouTube Music",
            sourcePackage = "com.google.android.apps.youtube.music",
        )
        tracker.onMediaUpdate(song, t)

        // Advance to 90s via heartbeat livePositionMs
        t += 90_000L
        val first = tracker.onHeartbeat(t, livePositionMs = 90_000L).single()
        tracker.attachPersistedRowId(first.sessionId, rowId = 55L, savedDurationMs = first.listenedDurationMs)

        // User hits restart button; next heartbeat sees position dropped to 2s
        t += 5_000L
        val wrapCommits = tracker.onHeartbeat(t, livePositionMs = 2_000L)
        assertEquals(1, wrapCommits.size)
        assertEquals(55L, wrapCommits.single().existingRowId)
        assertEquals(95_000L, wrapCommits.single().listenedDurationMs)

        // Listen 20s into restarted play -> new scrobble
        t += 20_000L
        val second = tracker.onHeartbeat(t, livePositionMs = 22_000L).single()
        assertTrue(second.isNewScrobble)
        assertNull(second.existingRowId)
    }

    @Test
    fun `real-life playback session skips under 15s and excludes paused duration`() {
        val tracker = PlaybackSessionTracker(minScrobbleMs = 15_000L, persistStepMs = 10_000L)
        var t = 1_795_000_000_000L

        val songA = TrackedMediaEvent(
            trackTitle = "Quick Skip Song",
            artistName = "Artist A",
            albumName = "Album A",
            trackLengthMs = 200_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
        )
        assertTrue(tracker.onMediaUpdate(songA, t).isEmpty())
        t += 6_000L

        val songB = TrackedMediaEvent(
            trackTitle = "After Hours",
            artistName = "The Weeknd",
            albumName = "After Hours",
            trackLengthMs = 360_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
            coverArtPath = "/tmp/cover_after_hours_abc.jpg",
            artistImagePath = "/tmp/portrait_weeknd_xyz.jpg",
        )
        assertTrue(tracker.onMediaUpdate(songB, t).isEmpty())

        t += 25_000L
        val firstCommit = tracker.onHeartbeat(t, livePositionMs = 25_000L).single()
        assertTrue(firstCommit.isNewScrobble)
        assertEquals(25_000L, firstCommit.listenedDurationMs)
        tracker.attachPersistedRowId(firstCommit.sessionId, rowId = 101L, savedDurationMs = 25_000L)

        // Pause after +10s (35s total active)
        t += 10_000L
        val pauseCommit = tracker.onMediaUpdate(songB.copy(isPlaying = false, playbackPositionMs = 35_000L), t).single()
        assertEquals(35_000L, pauseCommit.listenedDurationMs)
        assertEquals(101L, pauseCommit.existingRowId)

        // Stay paused 60s -> no commits, no accrued time
        t += 60_000L
        assertTrue(tracker.onHeartbeat(t).isEmpty())

        // Resume and listen 25s more -> total active must be 60s (NOT 120s)
        tracker.onMediaUpdate(songB.copy(isPlaying = true, playbackPositionMs = 35_000L), t)
        t += 25_000L
        val afterResume = tracker.onHeartbeat(t, livePositionMs = 60_000L).single()
        assertEquals(60_000L, afterResume.listenedDurationMs)
    }

    @Test
    fun `music app filter blocks Chrome browsers and non-music apps while allowing music players and user overrides`() {
        // Blocked by default
        assertFalse(MusicAppFilter.isPackageAllowed("com.android.chrome"))
        assertFalse(MusicAppFilter.isPackageAllowed("com.chrome.beta"))
        assertFalse(MusicAppFilter.isPackageAllowed("org.mozilla.firefox"))
        assertFalse(MusicAppFilter.isPackageAllowed("com.brave.browser"))
        assertFalse(MusicAppFilter.isPackageAllowed("com.instagram.android"))
        assertFalse(MusicAppFilter.isPackageAllowed("com.whatsapp"))
        assertFalse(MusicAppFilter.isPackageAllowed("com.google.android.youtube"))
        assertTrue(MusicAppFilter.isBrowserOrNonMusicRecord("com.android.chrome", "Chrome"))

        // Allowed by default
        assertTrue(MusicAppFilter.isPackageAllowed("com.spotify.music"))
        assertTrue(MusicAppFilter.isPackageAllowed("com.google.android.apps.youtube.music"))
        assertTrue(MusicAppFilter.isPackageAllowed("com.apple.android.music"))
        assertTrue(MusicAppFilter.isPackageAllowed("com.jio.media.jiobeats"))
        assertTrue(MusicAppFilter.isPackageAllowed("com.maxmpz.audioplayer"))
        assertTrue(MusicAppFilter.isPackageAllowed("in.krosbits.musicolet"))
        assertTrue(MusicAppFilter.isPackageAllowed("com.custom.unlisted.player", isAndroidAudioCategory = true))

        // Explicit user overrides always win
        assertTrue(
            MusicAppFilter.isPackageAllowed(
                packageName = "com.google.android.youtube",
                userAllowedPackages = setOf("com.google.android.youtube"),
            ),
        )
        assertFalse(
            MusicAppFilter.isPackageAllowed(
                packageName = "com.spotify.music",
                userBlockedPackages = setOf("com.spotify.music"),
            ),
        )

        // Ads, URLs, voice notes rejected
        assertTrue(MusicAppFilter.isLikelyNonSong("Advertisement", "Spotify"))
        assertTrue(MusicAppFilter.isLikelyNonSong("https://example.com/audio.mp3", "Chrome"))
        assertTrue(MusicAppFilter.isLikelyNonSong("PTT-20261205-WA0001", "WhatsApp"))
        assertFalse(MusicAppFilter.isLikelyNonSong("Blinding Lights", "The Weeknd"))
    }

    @Test
    fun `metadata sanitizer cleans noisy notification strings and guards stale notification covers`() {
        val ytTopic = MediaMetadataSanitizer.clean(
            rawTitle = "After Hours (Official Music Video)",
            rawArtist = "The Weeknd - Topic",
            rawAlbum = "After Hours",
        )
        assertEquals("After Hours", ytTopic.trackTitle)
        assertEquals("The Weeknd", ytTopic.artistName)
        assertEquals("After Hours", ytTopic.albumName)

        val localFile = MediaMetadataSanitizer.clean(
            rawTitle = "Frank Ocean - Nights.mp3",
            rawArtist = "<unknown>",
            rawAlbum = null,
        )
        assertEquals("Nights", localFile.trackTitle)
        assertEquals("Frank Ocean", localFile.artistName)
        assertEquals("Single", localFile.albumName)

        val bulletPacked = MediaMetadataSanitizer.clean(
            rawTitle = "EARFQUAKE",
            rawArtist = "Tyler, The Creator • IGOR",
            rawAlbum = "",
        )
        assertEquals("Tyler, The Creator", bulletPacked.artistName)
        assertEquals("IGOR", bulletPacked.albumName)

        val featSplit = MediaMetadataSanitizer.clean(
            rawTitle = "Starboy",
            rawArtist = "The Weeknd feat. Daft Punk",
            rawAlbum = "Starboy",
        )
        assertEquals("The Weeknd", featSplit.artistName)

        assertTrue(MediaMetadataSanitizer.titlesMatch("After Hours", "After Hours (Official Audio)"))
        assertFalse(MediaMetadataSanitizer.titlesMatch("Blinding Lights", "Starboy"))
    }

    @Test
    fun `Wrapped analytics formats exact minutes cleanly and prefers verified artist portrait over cover`() {
        val lateNight = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 4, 23, 15, 0)
        }.timeInMillis
        val lateNightDay2 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 5, 22, 40, 0)
        }.timeInMillis
        val afternoon = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 5, 14, 0, 0)
        }.timeInMillis

        val realVault = listOf(
            ListeningEventEntity(
                id = 1,
                trackTitle = "Blinding Lights",
                artistName = "The Weeknd",
                albumName = "After Hours",
                durationMs = 180_000L,
                trackLengthMs = 180_000L,
                playedAtMs = lateNight,
                playCount = 1,
                sourceApp = "Spotify",
                sourcePackage = "com.spotify.music",
                genreTag = "R&B • Soul",
                artworkUrl = "/tmp/cover_blinding_111.jpg",
                artistImageUrl = "/tmp/artist_weeknd_fallback.jpg",
            ),
            ListeningEventEntity(
                id = 2,
                trackTitle = "Blinding Lights",
                artistName = "The Weeknd",
                albumName = "After Hours",
                durationMs = 180_000L,
                trackLengthMs = 180_000L,
                playedAtMs = lateNightDay2,
                playCount = 1,
                sourceApp = "Spotify",
                sourcePackage = "com.spotify.music",
                genreTag = "R&B • Soul",
                artworkUrl = "/tmp/cover_blinding_111.jpg",
                artistImageUrl = "/tmp/portrait_weeknd_verified.jpg",
            ),
            ListeningEventEntity(
                id = 3,
                trackTitle = "Random Tab Audio",
                artistName = "Website",
                albumName = "Single",
                durationMs = 180_000L,
                trackLengthMs = 180_000L,
                playedAtMs = afternoon,
                playCount = 1,
                sourceApp = "Chrome",
                sourcePackage = "com.android.chrome",
                genreTag = "Late-Night Mix",
                artworkUrl = null,
                artistImageUrl = null,
            ),
        )

        val snap = PhasesAnalytics.computeSnapshot(realVault, ListeningWindow.YEAR_2026, nowMs = lateNightDay2)
        assertTrue(snap.hasData)
        assertEquals(3, snap.playsCount)
        assertEquals("9m", snap.minutesLogged)
        assertEquals("6m", snap.rotation.first().minutesLabel)
        assertEquals(2, snap.rotation.first().playsCount)
        assertEquals("/tmp/portrait_weeknd_verified.jpg", snap.rotation.first().imageUrl)
        assertEquals("/tmp/cover_blinding_111.jpg", snap.rotation.first().topTrackCoverUrl)
        assertEquals("Blinding Lights", snap.topTracks.first().title)
        assertEquals(2, snap.topTracks.first().playsCount)
        assertEquals(1, snap.nonMusicPlaysCount)
    }

    @Test
    fun `genre inference and empty json handling work accurately across artists`() {
        assertTrue(SpotifyHistoryParser.parseJson("   ").isEmpty())
        assertEquals("R&B • Soul", SpotifyHistoryParser.inferGenre("The Weeknd", "After Hours"))
        assertEquals("Electronic • Dance", SpotifyHistoryParser.inferGenre("Fred again..", "delilah"))
        assertEquals("Desi Indie • Pop", SpotifyHistoryParser.inferGenre("Diljit Dosanjh", "Lover"))
        assertEquals("Hip-Hop • Rap", SpotifyHistoryParser.inferGenre("Kendrick Lamar", "N95"))
    }

    @Test
    fun `template category filters narrow five recap cards`() {
        val all = PhasesUiState(selectedTemplateCategory = TemplateCategory.ALL).filteredTemplates
        assertEquals(5, all.size)

        val aura = PhasesUiState(selectedTemplateCategory = TemplateCategory.AURA).filteredTemplates
        assertTrue(aura.contains(RecapTemplateId.MOON_PHASE_AURA))
        assertTrue(aura.contains(RecapTemplateId.SOUND_CONSTELLATION))

        val orbit = PhasesUiState(selectedTemplateCategory = TemplateCategory.ORBIT).filteredTemplates
        assertEquals(listOf(RecapTemplateId.TOP_ARTISTS_ORBIT), orbit)

        val telemetry = PhasesUiState(selectedTemplateCategory = TemplateCategory.TELEMETRY).filteredTemplates
        assertEquals(listOf(RecapTemplateId.MIDNIGHT_TELEMETRY), telemetry)

        val receipt = PhasesUiState(selectedTemplateCategory = TemplateCategory.RECEIPT).filteredTemplates
        assertEquals(listOf(RecapTemplateId.WRAPPED_RECEIPT), receipt)
    }
}
