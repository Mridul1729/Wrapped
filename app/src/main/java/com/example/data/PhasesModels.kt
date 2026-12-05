package com.example.data

import androidx.annotation.StringRes
import com.example.R

object PhasesMediaUrls {
    // Static UI lunar moon orb artwork from Stitch design bundle
    const val MOON_ORB_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrDMWjSTRaiI9ufCGsCS5Zr2vBv81qM_un2mGCLErY3-YHj3lENBAC-uhCeOxIF7u8YyeMWBqNKJCRyqMsZsv7i-I7F7rhhqpAQN-bvjWqgZItghlgzn3d0J7hCwuQNGdDSkQKuqxSnL_yDDmDQDpguspTB0hJdjQriBS7mN8WlqVOn7vWBLBY9cnjWjCwA9uSPJEiSHuzXOal6PzUD9OizCsRlBVm6oyGaDtfwqm1kf76v3zUPzhAlkyQ"
}

enum class ListeningWindow(@StringRes val labelRes: Int) {
    THIS_CYCLE(R.string.tab_this_cycle),
    YEAR_2026(R.string.tab_year_2026),
    ALL_TIME(R.string.tab_all_time),
}

enum class RotationDisplayMode {
    ARTISTS,
    TRACKS,
}

enum class TemplateCategory(@StringRes val labelRes: Int) {
    ALL(R.string.filter_all_cards),
    AURA(R.string.filter_lunar_aura),
    ORBIT(R.string.filter_top_orbit),
    TELEMETRY(R.string.filter_nocturnal),
    RECEIPT(R.string.filter_receipt),
}

enum class RecapTemplateId(
    val category: TemplateCategory,
    @StringRes val badgeRes: Int,
    @StringRes val footerTitleRes: Int,
) {
    MOON_PHASE_AURA(
        category = TemplateCategory.AURA,
        badgeRes = R.string.template_1_badge,
        footerTitleRes = R.string.template_1_footer,
    ),
    TOP_ARTISTS_ORBIT(
        category = TemplateCategory.ORBIT,
        badgeRes = R.string.template_2_badge,
        footerTitleRes = R.string.template_2_footer,
    ),
    MIDNIGHT_TELEMETRY(
        category = TemplateCategory.TELEMETRY,
        badgeRes = R.string.template_3_badge,
        footerTitleRes = R.string.template_3_footer,
    ),
    WRAPPED_RECEIPT(
        category = TemplateCategory.RECEIPT,
        badgeRes = R.string.template_4_badge,
        footerTitleRes = R.string.template_4_footer,
    ),
    SOUND_CONSTELLATION(
        category = TemplateCategory.AURA,
        badgeRes = R.string.template_5_badge,
        footerTitleRes = R.string.template_5_footer,
    ),
}

data class ArtistRotationItem(
    val rank: String,
    val name: String,
    val genre: String,
    val minutesValue: Int,
    val durationMs: Long,
    val minutesLabel: String,
    val orbitMinutesLabel: String,
    val playsCount: Int = 1,
    val topTrack: String,
    val topTrackPlays: Int,
    val topTrackCoverUrl: String? = null,
    val sharePercent: Int,
    val imageUrl: String?,
)

data class TrackRotationItem(
    val rank: String,
    val title: String,
    val artistName: String,
    val albumName: String,
    val sourceApp: String,
    val minutesValue: Int,
    val durationMs: Long,
    val minutesLabel: String,
    val playsCount: Int,
    val imageUrl: String?,
)

data class RecentPlayItem(
    val id: Long,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val sourceApp: String,
    val durationLabel: String,
    val playedAtMs: Long,
    val artworkUrl: String?,
)

data class GenreShare(
    val name: String,
    val percent: Int,
)

data class SourceAppShare(
    val appName: String,
    val percent: Int,
    val playsCount: Int,
)

data class WindowSnapshot(
    val window: ListeningWindow,
    val hasData: Boolean,
    val lunarPhaseTitle: String,
    val listenerArchetype: String,
    val listenerArchetypeSummary: String,
    val illuminationPercent: Int,
    val phaseLabel: String,
    val playsCount: Int,
    val playsLabel: String,
    val totalMinutes: Int,
    val totalSeconds: Long,
    val minutesLogged: String,
    val totalHoursLabel: String,
    val minutesSubtext: String,
    val nocturnalPeak: String,
    val moonrisePercent: Int,
    val moonriseShare: String,
    val activeDaysCount: Int,
    val longestStreakDays: Int,
    val uniqueArtistsCount: Int,
    val uniqueTracksCount: Int,
    val topSourceApp: String,
    val sourceBreakdown: List<SourceAppShare>,
    val hourlyDistribution: List<Float>,
    val peakHourIndex: Int,
    val rotation: List<ArtistRotationItem>,
    val topTracks: List<TrackRotationItem>,
    val recentPlays: List<RecentPlayItem>,
    val genreBreakdown: List<GenreShare>,
    val topGenreSummary: String,
    val nonMusicPlaysCount: Int = 0,
)

object PhasesRepositoryData {
    fun emptySnapshot(window: ListeningWindow, nonMusicPlaysCount: Int = 0): WindowSnapshot = WindowSnapshot(
        window = window,
        hasData = false,
        lunarPhaseTitle = "New Crescent",
        listenerArchetype = "Awaiting Signal",
        listenerArchetypeSummary = "Play any song on Spotify, YouTube Music, or your local player to begin mapping your phase.",
        illuminationPercent = 0,
        phaseLabel = "New Crescent • 0%",
        playsCount = 0,
        playsLabel = "0 plays",
        totalMinutes = 0,
        totalSeconds = 0L,
        minutesLogged = "0m",
        totalHoursLabel = "0 min",
        minutesSubtext = "Enable listener or import JSON",
        nocturnalPeak = "--:--",
        moonrisePercent = 0,
        moonriseShare = "0% moonrise",
        activeDaysCount = 0,
        longestStreakDays = 0,
        uniqueArtistsCount = 0,
        uniqueTracksCount = 0,
        topSourceApp = "On-Device",
        sourceBreakdown = emptyList(),
        hourlyDistribution = List(24) { 0f },
        peakHourIndex = 23,
        rotation = emptyList(),
        topTracks = emptyList(),
        recentPlays = emptyList(),
        genreBreakdown = emptyList(),
        topGenreSummary = "No Genres Yet",
        nonMusicPlaysCount = nonMusicPlaysCount,
    )
}
