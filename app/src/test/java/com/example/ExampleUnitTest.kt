package com.example

import com.example.data.ListeningWindow
import com.example.data.PhasesAnalytics
import com.example.data.RecapTemplateId
import com.example.data.TemplateCategory
import com.example.data.local.ListeningEventEntity
import com.example.data.local.SpotifyHistoryParser
import com.example.service.PlaybackSessionTracker
import com.example.service.TrackedMediaEvent
import com.example.ui.PhasesUiState
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun `real-life playback session skips under 15s, excludes pauses, saves artwork, and detects replay`() {
        val tracker = PlaybackSessionTracker(minScrobbleMs = 15_000L, persistStepMs = 10_000L)
        var t = 1_795_000_000_000L

        // 1. User plays Song A on Spotify and skips after 6 seconds -> must NOT be logged
        val songA = TrackedMediaEvent(
            trackTitle = "Quick Skip Song",
            artistName = "Artist A",
            albumName = "Album A",
            trackLengthMs = 200_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
            coverArtPath = "/data/user/0/com.example/files/phases_art/covers/a.jpg",
            artistImagePath = "/data/user/0/com.example/files/phases_art/artists/a.jpg",
        )
        assertTrue(tracker.onMediaUpdate(songA, t).isEmpty())
        t += 6_000L

        // 2. Switch to Song B ("After Hours") -> Song A (<15s) discarded cleanly
        val songB = TrackedMediaEvent(
            trackTitle = "After Hours",
            artistName = "The Weeknd",
            albumName = "After Hours",
            trackLengthMs = 360_000L,
            playbackPositionMs = 0L,
            isPlaying = true,
            sourceApp = "Spotify",
            sourcePackage = "com.spotify.music",
            coverArtPath = "/data/user/0/com.example/files/phases_art/covers/after_hours.jpg",
            artistImagePath = "/data/user/0/com.example/files/phases_art/artists/weeknd.jpg",
        )
        val switchCommits = tracker.onMediaUpdate(songB, t)
        assertTrue(switchCommits.isEmpty())

        // Listen for 25s -> heartbeat commits scrobble #1 with real 25s duration
        t += 25_000L
        val firstCommit = tracker.onHeartbeat(t)
        assertNotNull(firstCommit)
        assertTrue(firstCommit!!.isNewScrobble)
        assertEquals(25_000L, firstCommit.listenedDurationMs)
        assertEquals("/data/user/0/com.example/files/phases_art/covers/after_hours.jpg", firstCommit.coverArtPath)
        tracker.attachPersistedRowId(
            PlaybackSessionTracker.buildKey("The Weeknd", "After Hours", "com.spotify.music"),
            rowId = 101L,
            savedDurationMs = firstCommit.listenedDurationMs,
        )

        // Pause playback after +10s (total active = 35s), then stay paused for 60s
        t += 10_000L
        val pauseCommits = tracker.onMediaUpdate(songB.copy(isPlaying = false, playbackPositionMs = 35_000L), t)
        assertEquals(1, pauseCommits.size)
        assertEquals(35_000L, pauseCommits.first().listenedDurationMs)
        assertEquals(101L, pauseCommits.first().existingRowId)

        // 60 seconds pass while paused -> must NOT add 60s to duration
        t += 60_000L
        assertNull(tracker.onHeartbeat(t))

        // Resume and listen 25s more -> total active must be 60s (NOT 120s)
        tracker.onMediaUpdate(songB.copy(isPlaying = true, playbackPositionMs = 35_000L), t)
        t += 25_000L
        val afterResumeCommit = tracker.onHeartbeat(t)
        assertNotNull(afterResumeCommit)
        assertEquals(60_000L, afterResumeCommit!!.listenedDurationMs)

        // Listen 5s more and then replay song from start -> finalizes 65s listen & starts fresh session
        t += 5_000L
        val replayCommits = tracker.onMediaUpdate(songB.copy(isPlaying = true, playbackPositionMs = 2_000L), t)
        assertEquals(1, replayCommits.size)
        assertEquals(65_000L, replayCommits.first().listenedDurationMs)
        assertEquals(101L, replayCommits.first().existingRowId)

        // Listen 20s into replay -> commits brand-new scrobble row
        t += 20_000L
        val secondPlayCommit = tracker.onHeartbeat(t)
        assertNotNull(secondPlayCommit)
        assertTrue(secondPlayCommit!!.isNewScrobble)
        assertEquals(20_000L, secondPlayCommit.listenedDurationMs)
    }

    @Test
    fun `real-life Wrapped analytics computes top track, artist, apps, and nocturnal archetype`() {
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
                durationMs = 200_000L,
                trackLengthMs = 200_000L,
                playedAtMs = lateNight,
                playCount = 1,
                sourceApp = "Spotify",
                sourcePackage = "com.spotify.music",
                genreTag = "R&B • Soul",
                artworkUrl = "/tmp/blinding.jpg",
                artistImageUrl = "/tmp/weeknd.jpg",
            ),
            ListeningEventEntity(
                id = 2,
                trackTitle = "Blinding Lights",
                artistName = "The Weeknd",
                albumName = "After Hours",
                durationMs = 190_000L,
                trackLengthMs = 200_000L,
                playedAtMs = lateNightDay2,
                playCount = 1,
                sourceApp = "Spotify",
                sourcePackage = "com.spotify.music",
                genreTag = "R&B • Soul",
                artworkUrl = "/tmp/blinding.jpg",
                artistImageUrl = "/tmp/weeknd.jpg",
            ),
            ListeningEventEntity(
                id = 3,
                trackTitle = "Nights",
                artistName = "Frank Ocean",
                albumName = "Blonde",
                durationMs = 150_000L,
                trackLengthMs = 307_000L,
                playedAtMs = afternoon,
                playCount = 1,
                sourceApp = "YouTube Music",
                sourcePackage = "com.google.android.apps.youtube.music",
                genreTag = "R&B • Soul",
                artworkUrl = "/tmp/nights.jpg",
                artistImageUrl = "/tmp/frank.jpg",
            ),
        )

        val snap = PhasesAnalytics.computeSnapshot(realVault, ListeningWindow.YEAR_2026, nowMs = lateNightDay2)
        assertTrue(snap.hasData)
        assertEquals(3, snap.playsCount)
        assertEquals("3 plays", snap.playsLabel)
        assertEquals(540L, snap.totalSeconds)
        assertEquals("9m 0s", snap.minutesLogged)
        assertEquals("The Weeknd", snap.rotation.first().name)
        assertEquals("/tmp/weeknd.jpg", snap.rotation.first().imageUrl)
        assertEquals("Blinding Lights", snap.topTracks.first().title)
        assertEquals(2, snap.topTracks.first().playsCount)
        assertEquals(72, snap.moonrisePercent)
        assertEquals("Nocturnal Alchemist", snap.listenerArchetype)
        assertEquals("Spotify", snap.topSourceApp)
        assertEquals(2, snap.activeDaysCount)
        assertEquals(2, snap.longestStreakDays)
        assertEquals(3, snap.recentPlays.size)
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
