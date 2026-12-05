package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ArtistRotationItem
import com.example.data.GenreShare
import com.example.data.ListeningWindow
import com.example.data.PhasesAnalytics
import com.example.data.PhasesMediaUrls
import com.example.data.RecentPlayItem
import com.example.data.RotationDisplayMode
import com.example.data.TrackRotationItem
import com.example.service.LiveNowPlaying
import com.example.ui.PhasesUiState
import com.example.ui.components.HourlyRhythmChart
import com.example.ui.components.LiveEqualizerWaveform
import com.example.ui.components.LunarOrbWithAura
import com.example.ui.components.PhasesGlassCard
import com.example.ui.components.PhasesRemoteImage
import com.example.ui.components.PhasesTopHeader
import com.example.ui.theme.LocalPhasesGlass
import com.example.ui.theme.MonoLargeTextStyle
import com.example.ui.theme.MonoSmallTextStyle

@Composable
fun HomeScreen(
    uiState: PhasesUiState,
    onSelectWindow: (ListeningWindow) -> Unit,
    onSelectRotationMode: (RotationDisplayMode) -> Unit,
    onSelectArtist: (Int) -> Unit,
    onOpenRecapStory: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onImportSpotifyJson: () -> Unit,
    onDeletePlay: (Long) -> Unit,
    onToggleTheme: () -> Unit,
    bottomDockPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val snapshot = uiState.snapshot

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhasesTopHeader(
            isDarkTheme = uiState.isDarkTheme,
            isLiveListenerEnabled = uiState.isLiveListenerEnabled,
            onVaultClick = onOpenVault,
            onToggleTheme = onToggleTheme,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = bottomDockPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Time-Range Segmented Glass Tabs
            item {
                SegmentedWindowTabs(
                    selectedWindow = uiState.selectedWindow,
                    onSelectWindow = onSelectWindow,
                )
            }

            if (!snapshot.hasData && uiState.liveNowPlaying == null) {
                // Real First-Run Onboarding (Zero Dummy Data)
                item {
                    EmptyVaultOnboardingCard(
                        isLiveListenerEnabled = uiState.isLiveListenerEnabled,
                        onOpenListenerSettings = onOpenListenerSettings,
                        onImportSpotifyJson = onImportSpotifyJson,
                    )
                }
            } else {
                // 2. Hero Lunar Phase & Live Tracking Glass Card
                item {
                    HeroListeningPhaseCard(
                        phaseLabel = snapshot.phaseLabel,
                        playsLabel = snapshot.playsLabel,
                        archetype = snapshot.listenerArchetype,
                        activeArtist = uiState.activeArtist,
                        liveNowPlaying = uiState.liveNowPlaying,
                        hasData = snapshot.hasData,
                        onStripClick = onOpenVault,
                        onOpenRecapStory = onOpenRecapStory,
                    )
                }

                // 3. Quick Wrapped Highlights Strip
                if (snapshot.hasData) {
                    item {
                        WrappedHighlightsStrip(
                            activeDays = snapshot.activeDaysCount,
                            streakDays = snapshot.longestStreakDays,
                            topSourceApp = snapshot.topSourceApp,
                        )
                    }
                }

                // 4. 2-Column Telemetry Bento
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TelemetryBentoCard(
                            title = stringResource(R.string.metric_minutes_logged),
                            value = snapshot.minutesLogged,
                            subtitle = snapshot.minutesSubtext,
                            subtitleColor = colorScheme.secondary,
                            icon = Icons.Outlined.Schedule,
                            iconTint = colorScheme.primary,
                            valueTestTag = "stat_minutes",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        TelemetryBentoCard(
                            title = stringResource(R.string.metric_nocturnal_peak),
                            value = snapshot.nocturnalPeak,
                            subtitle = snapshot.moonriseShare,
                            subtitleColor = colorScheme.onSurfaceVariant,
                            icon = Icons.Outlined.Bedtime,
                            iconTint = colorScheme.secondary,
                            valueTestTag = "stat_nocturnal_peak",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }

                // 5. Spotify-Wrapped 24h Lunar Rhythm & Sound Aura Glass Card
                if (snapshot.hasData) {
                    item {
                        LunarRhythmAndAuraCard(
                            hourlyDistribution = snapshot.hourlyDistribution,
                            peakHourIndex = snapshot.peakHourIndex,
                            genres = snapshot.genreBreakdown,
                        )
                    }
                }

                // 6. Top Rotation Glass List (Artists / Tracks switcher)
                if (snapshot.rotation.isNotEmpty() || snapshot.topTracks.isNotEmpty()) {
                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.section_top_rotation),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colorScheme.onSurface,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    RotationModeToggle(
                                        mode = uiState.rotationDisplayMode,
                                        onSelectMode = onSelectRotationMode,
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = colorScheme.primary.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, glass.glassBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("recap_cards_link")
                                            .clip(CircleShape)
                                            .clickable(onClick = onOpenTemplates),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_recap_cards),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }

                            PhasesGlassCard(
                                shape = RoundedCornerShape(24.dp),
                                backgroundColor = glass.glassCard,
                                borderColor = glass.glassBorder,
                            ) {
                                if (uiState.rotationDisplayMode == RotationDisplayMode.ARTISTS) {
                                    val maxMs = snapshot.rotation.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
                                    snapshot.rotation.take(5).forEachIndexed { index, item ->
                                        TopRotationRow(
                                            item = item,
                                            isFirst = index == 0,
                                            isSelected = index == uiState.activeArtistIndex,
                                            barFraction = item.durationMs.toFloat() / maxMs.toFloat(),
                                            onClick = { onSelectArtist(index) },
                                            modifier = Modifier.testTag("rotation_row_$index"),
                                        )
                                        if (index < snapshot.rotation.take(5).lastIndex) {
                                            HorizontalDivider(
                                                thickness = 1.dp,
                                                color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            )
                                        }
                                    }
                                } else {
                                    val maxMs = snapshot.topTracks.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
                                    snapshot.topTracks.take(5).forEachIndexed { index, track ->
                                        TopTrackRow(
                                            item = track,
                                            isFirst = index == 0,
                                            barFraction = track.durationMs.toFloat() / maxMs.toFloat(),
                                        )
                                        if (index < snapshot.topTracks.take(5).lastIndex) {
                                            HorizontalDivider(
                                                thickness = 1.dp,
                                                color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. Recent Scrobbles Log (Extracted Cover Art + Exact Played Time + Source App)
                if (snapshot.recentPlays.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = stringResource(R.string.section_recent_plays),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colorScheme.onSurface,
                            )
                            PhasesGlassCard(
                                shape = RoundedCornerShape(24.dp),
                                backgroundColor = glass.glassCard,
                                borderColor = glass.glassBorder,
                            ) {
                                snapshot.recentPlays.take(6).forEachIndexed { idx, play ->
                                    RecentPlayRow(
                                        item = play,
                                        onDelete = { onDeletePlay(play.id) },
                                    )
                                    if (idx < snapshot.recentPlays.take(6).lastIndex) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultOnboardingCard(
    isLiveListenerEnabled: Boolean,
    onOpenListenerSettings: () -> Unit,
    onImportSpotifyJson: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LunarOrbWithAura(
                imageUrl = PhasesMediaUrls.MOON_ORB_URL,
                contentDescription = stringResource(R.string.cd_lunar_orb),
                orbSize = 96.dp,
            )

            if (isLiveListenerEnabled) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, glass.glassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LiveEqualizerWaveform(isPlaying = true, color = colorScheme.secondary)
                        Text(
                            text = stringResource(R.string.chip_listening_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.secondary,
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        if (isLiveListenerEnabled) R.string.empty_listener_ready_title else R.string.empty_vault_title,
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(
                        if (isLiveListenerEnabled) R.string.empty_listener_ready_body else R.string.empty_vault_body,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Button(
                onClick = onOpenListenerSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_enable_listener"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLiveListenerEnabled) colorScheme.secondary else colorScheme.primary,
                    contentColor = if (isLiveListenerEnabled) colorScheme.onSecondary else colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isLiveListenerEnabled) R.string.vault_listener_settings else R.string.vault_enable_listener,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            OutlinedButton(
                onClick = onImportSpotifyJson,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_import_json"),
                shape = CircleShape,
            ) {
                Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.vault_import_json),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SegmentedWindowTabs(
    selectedWindow: ListeningWindow,
    onSelectWindow: (ListeningWindow) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = glass.glassCard,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
        ) {
            ListeningWindow.entries.forEach { window ->
                val selected = window == selectedWindow
                val bg by animateColorAsState(
                    targetValue = if (selected) colorScheme.primary else Color.Transparent,
                    animationSpec = tween(durationMillis = 120),
                    label = "windowTabBg",
                )
                val textColor by animateColorAsState(
                    targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 120),
                    label = "windowTabText",
                )
                val tag = when (window) {
                    ListeningWindow.THIS_CYCLE -> "tab_this_cycle"
                    ListeningWindow.YEAR_2026 -> "tab_2026"
                    ListeningWindow.ALL_TIME -> "tab_all_time"
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag(tag)
                        .clip(CircleShape)
                        .background(bg)
                        .clickable { onSelectWindow(window) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(window.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroListeningPhaseCard(
    phaseLabel: String,
    playsLabel: String,
    archetype: String,
    activeArtist: ArtistRotationItem?,
    liveNowPlaying: LiveNowPlaying?,
    hasData: Boolean,
    onStripClick: () -> Unit,
    onOpenRecapStory: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    val stripTitle = liveNowPlaying?.trackTitle ?: activeArtist?.topTrack ?: "Waiting for playback"
    val stripArtist = liveNowPlaying?.artistName ?: activeArtist?.name ?: "Play music in any app"
    val stripBadge = if (liveNowPlaying != null) {
        val elapsed = PhasesAnalytics.formatDurationShort(liveNowPlaying.listenedMs)
        val base = stringResource(
            if (liveNowPlaying.isPlaying) R.string.hero_listening_live else R.string.hero_listening_paused,
            liveNowPlaying.sourceApp,
        )
        "$base • $elapsed"
    } else {
        stringResource(R.string.hero_listening_now)
    }
    val stripArtUrl = liveNowPlaying?.coverArtPath
        ?: liveNowPlaying?.artistImagePath
        ?: activeArtist?.topTrackCoverUrl
        ?: activeArtist?.imageUrl

    PhasesGlassCard(
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (hasData) "$phaseLabel • $archetype" else phaseLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.hero_listening_phase),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colorScheme.onSurface,
                    )
                }

                LunarOrbWithAura(
                    imageUrl = PhasesMediaUrls.MOON_ORB_URL,
                    contentDescription = stringResource(R.string.cd_lunar_orb),
                    orbSize = 62.dp,
                )
            }

            // Live Scrobble / Local Listener Strip
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onStripClick),
                shape = RoundedCornerShape(24.dp),
                color = glass.glassSubCard,
                border = BorderStroke(1.dp, glass.glassBorder),
                shadowElevation = 0.dp,
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PhasesRemoteImage(
                            url = stripArtUrl,
                            contentDescription = stripArtist,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                LiveEqualizerWaveform(
                                    isPlaying = liveNowPlaying?.isPlaying ?: false,
                                    color = colorScheme.secondary,
                                )
                                Text(
                                    text = stripBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = stripTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stripArtist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (liveNowPlaying != null && liveNowPlaying.durationMs > 0L) {
                        val progress = (liveNowPlaying.listenedMs.toFloat() / liveNowPlaying.durationMs.toFloat())
                            .coerceIn(0.04f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(colorScheme.outlineVariant.copy(alpha = 0.25f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(3.dp)
                                    .background(colorScheme.secondary),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = playsLabel,
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onOpenRecapStory,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_recap_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hero_open_recap),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedHighlightsStrip(
    activeDays: Int,
    streakDays: Int,
    topSourceApp: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HighlightPill(
            label = "$activeDays ${if (activeDays == 1) "day" else "days"} active",
            accent = colorScheme.primary,
            glassBorder = glass.glassBorder,
            glassBg = glass.glassCard,
        )
        HighlightPill(
            label = "${streakDays}d streak",
            accent = colorScheme.secondary,
            glassBorder = glass.glassBorder,
            glassBg = glass.glassCard,
        )
        HighlightPill(
            label = "Top app: $topSourceApp",
            accent = colorScheme.tertiary,
            glassBorder = glass.glassBorder,
            glassBg = glass.glassCard,
        )
    }
}

@Composable
private fun HighlightPill(
    label: String,
    accent: Color,
    glassBorder: Color,
    glassBg: Color,
) {
    Surface(
        shape = CircleShape,
        color = glassBg,
        border = BorderStroke(1.dp, glassBorder),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TelemetryBentoCard(
    title: String,
    value: String,
    subtitle: String,
    subtitleColor: Color,
    icon: ImageVector,
    iconTint: Color,
    valueTestTag: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MonoLargeTextStyle,
                    color = colorScheme.onSurface,
                    modifier = Modifier.testTag(valueTestTag),
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                )
            }
        }
    }
}

@Composable
private fun LunarRhythmAndAuraCard(
    hourlyDistribution: List<Float>,
    peakHourIndex: Int,
    genres: List<GenreShare>,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        shape = RoundedCornerShape(24.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_listening_rhythm),
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = colorScheme.secondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.section_sound_aura),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.secondary,
                    )
                }
            }

            HourlyRhythmChart(
                hourlyDistribution = hourlyDistribution,
                peakHourIndex = peakHourIndex,
            )

            if (genres.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    genres.forEachIndexed { idx, genre ->
                        val tint = when (idx % 3) {
                            0 -> colorScheme.primary.copy(alpha = 0.14f)
                            1 -> colorScheme.secondary.copy(alpha = 0.14f)
                            else -> colorScheme.tertiary.copy(alpha = 0.14f)
                        }
                        val textTint = when (idx % 3) {
                            0 -> colorScheme.primary
                            1 -> colorScheme.secondary
                            else -> colorScheme.tertiary
                        }
                        Surface(
                            shape = CircleShape,
                            color = tint,
                            border = BorderStroke(1.dp, glass.glassBorder),
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = "${genre.name.substringBefore(" •")} ${genre.percent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = textTint,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RotationModeToggle(
    mode: RotationDisplayMode,
    onSelectMode: (RotationDisplayMode) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    Surface(
        shape = CircleShape,
        color = glass.glassCard,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            listOf(
                RotationDisplayMode.ARTISTS to R.string.toggle_artists,
                RotationDisplayMode.TRACKS to R.string.toggle_tracks,
            ).forEach { (itemMode, labelRes) ->
                val selected = mode == itemMode
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) colorScheme.primary else Color.Transparent)
                        .clickable { onSelectMode(itemMode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopRotationRow(
    item: ArtistRotationItem,
    isFirst: Boolean,
    isSelected: Boolean,
    barFraction: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val rowTint = if (isSelected) colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .background(rowTint)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(barFraction.coerceIn(0.10f, 1f))
                .height(3.dp)
                .align(Alignment.BottomStart)
                .background(
                    (if (isFirst) colorScheme.primary else colorScheme.secondary).copy(alpha = 0.42f),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = item.rank,
                style = MonoSmallTextStyle,
                color = if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            PhasesRemoteImage(
                url = item.imageUrl,
                contentDescription = item.name,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.4f),
                        shape = CircleShape,
                    ),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val playsText = "${item.playsCount} ${if (item.playsCount == 1) "play" else "plays"}"
                Text(
                    text = "$playsText • ${item.genre.substringBefore(" •")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = item.minutesLabel,
                style = MonoSmallTextStyle,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TopTrackRow(
    item: TrackRotationItem,
    isFirst: Boolean,
    barFraction: Float,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(barFraction.coerceIn(0.10f, 1f))
                .height(3.dp)
                .align(Alignment.BottomStart)
                .background(
                    (if (isFirst) colorScheme.primary else colorScheme.secondary).copy(alpha = 0.42f),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = item.rank,
                style = MonoSmallTextStyle,
                color = if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            PhasesRemoteImage(
                url = item.imageUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val trackPlaysText = "${item.playsCount} ${if (item.playsCount == 1) "play" else "plays"}"
                Text(
                    text = "${item.artistName} • $trackPlaysText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = item.minutesLabel,
                style = MonoSmallTextStyle,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentPlayRow(
    item: RecentPlayItem,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhasesRemoteImage(
            url = item.artworkUrl,
            contentDescription = item.trackTitle,
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.trackTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.artistName} • ${item.sourceApp}",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = item.durationLabel,
            style = MonoSmallTextStyle,
            color = colorScheme.secondary,
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Remove play",
                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
