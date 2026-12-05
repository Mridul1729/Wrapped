package com.example.data

import com.example.data.local.ListeningEventEntity
import com.example.service.MusicAppFilter
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

object PhasesAnalytics {

    private val numberFormatter: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)

    fun computeSnapshot(
        events: List<ListeningEventEntity>,
        window: ListeningWindow,
        nowMs: Long = System.currentTimeMillis(),
    ): WindowSnapshot {
        val nonMusicCount = events.count {
            MusicAppFilter.isBrowserOrNonMusicRecord(it.sourcePackage, it.sourceApp)
        }
        val filtered = filterByWindow(events, window, nowMs)
        if (filtered.isEmpty()) {
            return PhasesRepositoryData.emptySnapshot(window, nonMusicPlaysCount = nonMusicCount)
        }

        val totalMs = filtered.sumOf { it.durationMs.coerceAtLeast(1_000L) }
        val totalSeconds = totalMs / 1_000L
        val totalMinutes = (totalMs / 60_000L).toInt()
        val totalPlays = filtered.sumOf { it.playCount.coerceAtLeast(1) }

        val cal = Calendar.getInstance()
        val hourBuckets = LongArray(24)
        val dayKeys = mutableSetOf<Int>()
        var moonriseMs = 0L

        filtered.forEach { ev ->
            cal.timeInMillis = ev.playedAtMs
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            hourBuckets[hour] += ev.durationMs
            if (hour >= 21 || hour <= 2) {
                moonriseMs += ev.durationMs
            }
            val dayKey = cal.get(Calendar.YEAR) * 1_000 + cal.get(Calendar.DAY_OF_YEAR)
            dayKeys.add(dayKey)
        }

        val activeDays = dayKeys.size.coerceAtLeast(1)
        val longestStreak = computeLongestStreak(dayKeys)
        val maxBucket = hourBuckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val hourlyNormalized = hourBuckets.map { bucket ->
            if (bucket == 0L) 0.04f else (bucket.toFloat() / maxBucket.toFloat()).coerceIn(0.10f, 1f)
        }
        val peakHour = hourBuckets.indices.maxByOrNull { hourBuckets[it] } ?: 23

        val moonrisePct = ((moonriseMs.toDouble() / totalMs.coerceAtLeast(1L).toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)

        val nocturnalPeakLabel = formatHourAmPm(peakHour)

        // Artist aggregation (prefers verified artist portrait, then fallback artist photo, then cover art)
        val byArtist = filtered.groupBy { it.artistName }
        val topArtists = byArtist.entries
            .map { (artist, list) ->
                val ms = list.sumOf { it.durationMs.coerceAtLeast(1_000L) }
                val mins = (ms / 60_000L).toInt()
                val artistPlays = list.sumOf { it.playCount.coerceAtLeast(1) }
                val primaryTrackGroup = list.groupBy { it.trackTitle }
                    .maxByOrNull { (_, tList) -> tList.sumOf { it.durationMs } }
                val topTrackName = primaryTrackGroup?.key ?: list.first().trackTitle
                val topTrackPlays = primaryTrackGroup?.value?.sumOf { it.playCount.coerceAtLeast(1) } ?: 1
                val topTrackCover = primaryTrackGroup?.value?.firstNotNullOfOrNull { it.artworkUrl }
                    ?: list.firstNotNullOfOrNull { it.artworkUrl }
                val artUrl = list.firstNotNullOfOrNull { ev ->
                    ev.artistImageUrl?.takeIf { it.contains("/portrait_") }
                }
                    ?: list.firstNotNullOfOrNull { it.artistImageUrl }
                    ?: topTrackCover
                val bestGenre = list.firstOrNull {
                    it.genreTag.isNotBlank() && !it.genreTag.equals("Late-Night Mix", ignoreCase = true)
                }?.genreTag ?: list.first().genreTag
                ArtistAggregate(
                    name = artist,
                    genre = bestGenre,
                    durationMs = ms,
                    minutes = mins,
                    playsCount = artistPlays,
                    topTrack = topTrackName,
                    topTrackPlays = topTrackPlays,
                    topTrackCoverUrl = topTrackCover,
                    imageUrl = artUrl,
                )
            }
            .sortedByDescending { it.durationMs }
            .take(5)
            .mapIndexed { idx, agg ->
                val sharePct = ((agg.durationMs.toDouble() / totalMs.toDouble()) * 100.0)
                    .roundToInt()
                    .coerceIn(1, 100)
                val shortLabel = formatDurationShort(agg.durationMs)
                ArtistRotationItem(
                    rank = String.format(Locale.US, "%02d", idx + 1),
                    name = agg.name,
                    genre = agg.genre,
                    minutesValue = agg.minutes.coerceAtLeast(1),
                    durationMs = agg.durationMs,
                    minutesLabel = shortLabel,
                    orbitMinutesLabel = if (agg.minutes >= 1) "${numberFormatter.format(agg.minutes)}m" else shortLabel,
                    playsCount = agg.playsCount,
                    topTrack = agg.topTrack,
                    topTrackPlays = agg.topTrackPlays,
                    topTrackCoverUrl = agg.topTrackCoverUrl,
                    sharePercent = sharePct,
                    imageUrl = agg.imageUrl,
                )
            }

        // Track aggregation
        val byTrack = filtered.groupBy { it.trackTitle to it.artistName }
        val topTracks = byTrack.entries
            .map { (key, list) ->
                val ms = list.sumOf { it.durationMs.coerceAtLeast(1_000L) }
                val mins = (ms / 60_000L).toInt()
                val plays = list.sumOf { it.playCount.coerceAtLeast(1) }
                val artUrl = list.firstNotNullOfOrNull { it.artworkUrl }
                    ?: list.firstNotNullOfOrNull { it.artistImageUrl }
                val firstItem = list.first()
                val bestAlbum = list.firstOrNull {
                    it.albumName.isNotBlank() && !it.albumName.equals("Single", ignoreCase = true)
                }?.albumName ?: firstItem.albumName
                TrackAggregate(
                    title = key.first,
                    artistName = key.second,
                    albumName = bestAlbum,
                    sourceApp = firstItem.sourceApp,
                    durationMs = ms,
                    minutes = mins,
                    plays = plays,
                    imageUrl = artUrl,
                )
            }
            .sortedByDescending { it.durationMs }
            .take(5)
            .mapIndexed { idx, agg ->
                TrackRotationItem(
                    rank = String.format(Locale.US, "%02d", idx + 1),
                    title = agg.title,
                    artistName = agg.artistName,
                    albumName = agg.albumName,
                    sourceApp = agg.sourceApp,
                    minutesValue = agg.minutes.coerceAtLeast(1),
                    durationMs = agg.durationMs,
                    minutesLabel = formatDurationShort(agg.durationMs),
                    playsCount = agg.plays,
                    imageUrl = agg.imageUrl,
                )
            }

        // Genre breakdown
        val byGenre = filtered.groupBy { it.genreTag }
        val genreBreakdown = byGenre.entries
            .map { (genre, list) ->
                val ms = list.sumOf { it.durationMs }
                val pct = ((ms.toDouble() / totalMs.coerceAtLeast(1L).toDouble()) * 100.0)
                    .roundToInt()
                    .coerceAtLeast(1)
                GenreShare(name = genre, percent = pct)
            }
            .sortedByDescending { it.percent }
            .take(5)

        // Source app breakdown
        val byApp = filtered.groupBy { it.sourceApp }
        val sourceBreakdown = byApp.entries
            .map { (app, list) ->
                val ms = list.sumOf { it.durationMs }
                val pct = ((ms.toDouble() / totalMs.coerceAtLeast(1L).toDouble()) * 100.0)
                    .roundToInt()
                    .coerceAtLeast(1)
                SourceAppShare(
                    appName = app,
                    percent = pct,
                    playsCount = list.sumOf { it.playCount.coerceAtLeast(1) },
                )
            }
            .sortedByDescending { it.percent }
            .take(4)

        val recentPlays = filtered
            .sortedByDescending { it.playedAtMs }
            .take(15)
            .map { ev ->
                RecentPlayItem(
                    id = ev.id,
                    trackTitle = ev.trackTitle,
                    artistName = ev.artistName,
                    albumName = ev.albumName,
                    sourceApp = ev.sourceApp,
                    durationLabel = formatDurationShort(ev.durationMs),
                    playedAtMs = ev.playedAtMs,
                    artworkUrl = ev.artworkUrl ?: ev.artistImageUrl,
                )
            }

        val lunarTitle = when {
            moonrisePct >= 60 -> "Waxing Gibbous"
            moonrisePct >= 40 -> "First Quarter"
            totalMinutes >= 600 -> "Full Blood Moon"
            else -> "New Crescent"
        }

        val topArtistShare = topArtists.firstOrNull()?.sharePercent ?: 0
        val (archetype, archetypeSummary) = computeArchetype(
            moonrisePct = moonrisePct,
            peakHour = peakHour,
            uniqueArtists = byArtist.size,
            topArtistShare = topArtistShare,
            topTrackPlays = topTracks.firstOrNull()?.playsCount ?: 1,
        )

        val illumination = (36 + (moonrisePct * 0.56f)).roundToInt().coerceIn(18, 99)
        val minutesLoggedDisplay = when {
            totalMinutes >= 10 -> numberFormatter.format(totalMinutes)
            totalMinutes >= 1 -> {
                val remSecs = totalSeconds % 60L
                if (remSecs == 0L) "${totalMinutes}m" else "${totalMinutes}m ${remSecs}s"
            }
            else -> "${totalSeconds}s"
        }
        val hoursDisplay = if (totalMinutes >= 60) {
            String.format(Locale.US, "%.1f hrs", totalMinutes / 60f)
        } else {
            formatDurationShort(totalMs)
        }
        val playsWord = if (totalPlays == 1) "play" else "plays"

        val topGenreSummary = genreBreakdown
            .take(2)
            .joinToString(" & ") { it.name.substringBefore(" •") }
            .ifBlank { "On-Device Vault" }

        return WindowSnapshot(
            window = window,
            hasData = true,
            lunarPhaseTitle = lunarTitle,
            listenerArchetype = archetype,
            listenerArchetypeSummary = archetypeSummary,
            illuminationPercent = illumination,
            phaseLabel = "$lunarTitle • $illumination%",
            playsCount = totalPlays,
            playsLabel = "${numberFormatter.format(totalPlays)} $playsWord",
            totalMinutes = totalMinutes,
            totalSeconds = totalSeconds,
            minutesLogged = minutesLoggedDisplay,
            totalHoursLabel = hoursDisplay,
            minutesSubtext = "$activeDays ${if (activeDays == 1) "day" else "days"} • ${byArtist.size} artists",
            nocturnalPeak = nocturnalPeakLabel,
            moonrisePercent = moonrisePct,
            moonriseShare = "$moonrisePct% moonrise",
            activeDaysCount = activeDays,
            longestStreakDays = longestStreak,
            uniqueArtistsCount = byArtist.size,
            uniqueTracksCount = byTrack.size,
            topSourceApp = sourceBreakdown.firstOrNull()?.appName ?: "Music App",
            sourceBreakdown = sourceBreakdown,
            hourlyDistribution = hourlyNormalized,
            peakHourIndex = peakHour,
            rotation = topArtists,
            topTracks = topTracks,
            recentPlays = recentPlays,
            genreBreakdown = genreBreakdown,
            topGenreSummary = topGenreSummary,
            nonMusicPlaysCount = nonMusicCount,
        )
    }

    private fun computeArchetype(
        moonrisePct: Int,
        peakHour: Int,
        uniqueArtists: Int,
        topArtistShare: Int,
        topTrackPlays: Int,
    ): Pair<String, String> {
        return when {
            moonrisePct >= 60 -> "Nocturnal Alchemist" to
                "Your headphones awaken after dusk—$moonrisePct% of your soundscape happens under moonlight."
            peakHour in 5..10 -> "Dawn Voyager" to
                "You set the tone early, peaking at ${formatHourAmPm(peakHour)} before the rest of the world catches up."
            topArtistShare >= 45 || topTrackPlays >= 8 -> "Lunar Devotee" to
                "When a track locks into your orbit, you replay it until every lyric feels weightless."
            uniqueArtists >= 8 -> "Velvet Explorer" to
                "Across $uniqueArtists distinct artists, you keep your rotation moving through shifting moods."
            else -> "Eclipse Curated" to
                "Intimate, intentional sessions saved locally—your own private sonic constellation."
        }
    }

    private fun computeLongestStreak(dayKeys: Set<Int>): Int {
        if (dayKeys.isEmpty()) return 0
        val sorted = dayKeys.sorted()
        var best = 1
        var current = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1] + 1) {
                current += 1
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    private fun filterByWindow(
        events: List<ListeningEventEntity>,
        window: ListeningWindow,
        nowMs: Long,
    ): List<ListeningEventEntity> {
        return when (window) {
            ListeningWindow.THIS_CYCLE -> {
                val cutoff = nowMs - 28L * 86_400_000L
                events.filter { it.playedAtMs >= cutoff }
            }
            ListeningWindow.YEAR_2026 -> {
                val cal = Calendar.getInstance()
                val currentYear = cal.get(Calendar.YEAR)
                events.filter {
                    cal.timeInMillis = it.playedAtMs
                    val yr = cal.get(Calendar.YEAR)
                    yr == 2026 || yr == currentYear
                }
            }
            ListeningWindow.ALL_TIME -> events
        }
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalSec = (durationMs / 1_000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return when {
            mins >= 60 -> {
                val hrs = mins / 60L
                val remMin = mins % 60L
                if (remMin == 0L) "${hrs}h" else "${hrs}h ${remMin}m"
            }
            mins >= 1 -> if (secs == 0L) "${mins}m" else "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    private fun formatHourAmPm(hour24: Int): String {
        val h = hour24 % 24
        val period = if (h < 12) "AM" else "PM"
        val h12 = when (h % 12) {
            0 -> 12
            else -> h % 12
        }
        return "$h12:00 $period"
    }

    private data class ArtistAggregate(
        val name: String,
        val genre: String,
        val durationMs: Long,
        val minutes: Int,
        val playsCount: Int,
        val topTrack: String,
        val topTrackPlays: Int,
        val topTrackCoverUrl: String?,
        val imageUrl: String?,
    )

    private data class TrackAggregate(
        val title: String,
        val artistName: String,
        val albumName: String,
        val sourceApp: String,
        val durationMs: Long,
        val minutes: Int,
        val plays: Int,
        val imageUrl: String?,
    )
}
