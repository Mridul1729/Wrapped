package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Brightness3
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhasesMediaUrls
import com.example.data.WindowSnapshot
import com.example.ui.PhasesUiState
import com.example.ui.components.HourlyRhythmChart
import com.example.ui.components.LunarOrbWithAura
import com.example.ui.components.PhasesGlassCard
import com.example.ui.components.PhasesRemoteImage
import com.example.ui.theme.LocalPhasesGlass
import com.example.ui.theme.MonoLargeTextStyle
import com.example.ui.theme.MonoSmallTextStyle
import com.example.ui.theme.SourceCodeProFontFamily
import kotlinx.coroutines.launch

@Composable
fun StoryScreen(
    uiState: PhasesUiState,
    onSlideChanged: (Int) -> Unit,
    onToggleTheme: () -> Unit,
    onCloseStory: () -> Unit,
    onChooseTemplate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCloseStory)

    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val storySnapshot = if (uiState.year2026Snapshot.hasData) {
        uiState.year2026Snapshot
    } else {
        uiState.snapshot
    }
    val pagerState = rememberPagerState(
        initialPage = uiState.currentStorySlide,
        pageCount = { uiState.totalStorySlides },
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            onSlideChanged(page)
        }
    }

    LaunchedEffect(uiState.currentStorySlide) {
        if (pagerState.currentPage != uiState.currentStorySlide) {
            pagerState.animateScrollToPage(uiState.currentStorySlide)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Story Top Chrome: 7 Progress Bars + Close & Theme Toggle
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(uiState.totalStorySlides) { idx ->
                    val filled = idx <= pagerState.currentPage
                    val barColor by animateColorAsState(
                        targetValue = if (filled) {
                            colorScheme.primary
                        } else {
                            colorScheme.outlineVariant.copy(alpha = 0.45f)
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "storyProgressBar",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(barColor)
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Brightness3,
                        contentDescription = stringResource(R.string.cd_moon_logo),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.story_header_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurface,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("story_theme_toggle")
                            .clip(CircleShape)
                            .clickable(onClick = onToggleTheme),
                        shape = CircleShape,
                        color = glass.glassCard,
                        border = BorderStroke(1.dp, glass.glassBorder),
                        shadowElevation = 0.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("story_close_button")
                            .clip(CircleShape)
                            .clickable(onClick = onCloseStory),
                        shape = CircleShape,
                        color = glass.glassCard,
                        border = BorderStroke(1.dp, glass.glassBorder),
                        shadowElevation = 0.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close_story),
                                tint = colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!storySnapshot.hasData) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                StoryEmptyCard(onBackHome = onCloseStory)
            }
        } else {
            // Interactive 7-Slide Spotify Wrapped Story
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                pageSpacing = 16.dp,
            ) { page ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (page) {
                        0 -> StorySlideLunarPhase(snapshot = storySnapshot)
                        1 -> StorySlideTopTrack(snapshot = storySnapshot)
                        2 -> StorySlideTopArtist(snapshot = storySnapshot)
                        3 -> StorySlideTopFiveOrbit(snapshot = storySnapshot)
                        4 -> StorySlideNocturnalPeak(snapshot = storySnapshot)
                        5 -> StorySlideSoundConstellation(snapshot = storySnapshot)
                        else -> StorySlideCardsReady(
                            snapshot = storySnapshot,
                            onChooseTemplate = onChooseTemplate,
                        )
                    }
                }
            }

            // Story Footer Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("story_prev_button")
                        .clip(CircleShape)
                        .clickable {
                            val prev = (pagerState.currentPage - 1 + uiState.totalStorySlides) % uiState.totalStorySlides
                            scope.launch { pagerState.animateScrollToPage(prev) }
                        },
                    shape = CircleShape,
                    color = glass.glassCard,
                    border = BorderStroke(1.dp, glass.glassBorder),
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.story_prev),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurface,
                        )
                    }
                }

                Text(
                    text = "${pagerState.currentPage + 1} / ${uiState.totalStorySlides}",
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("story_counter"),
                )

                Button(
                    onClick = {
                        val next = (pagerState.currentPage + 1) % uiState.totalStorySlides
                        scope.launch { pagerState.animateScrollToPage(next) }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("story_next_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.story_next),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StoryEmptyCard(onBackHome: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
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
                orbSize = 110.dp,
            )
            Text(
                text = stringResource(R.string.story_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.story_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onBackHome,
                modifier = Modifier.minimumInteractiveComponentSize(),
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.story_back_home))
            }
        }
    }
}

@Composable
private fun StorySlideLunarPhase(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = stringResource(R.string.story_slide_0_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.secondary,
                textAlign = TextAlign.Center,
            )

            LunarOrbWithAura(
                imageUrl = PhasesMediaUrls.MOON_ORB_URL,
                contentDescription = stringResource(R.string.cd_lunar_orb),
                orbSize = 156.dp,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = snapshot.lunarPhaseTitle,
                    style = MaterialTheme.typography.displayLarge,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = buildAnnotatedString {
                        append("You listened for ")
                        withStyle(
                            SpanStyle(
                                fontFamily = SourceCodeProFontFamily,
                                color = colorScheme.onSurface,
                                fontFeatureSettings = "tnum",
                            ),
                        ) {
                            append(snapshot.totalHoursLabel)
                        }
                        append(" across ${snapshot.playsLabel} on ${snapshot.topSourceApp}.")
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StorySlideTopTrack(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val topTrack = snapshot.topTracks.firstOrNull()

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = stringResource(R.string.story_slide_top_track_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.secondary,
                textAlign = TextAlign.Center,
            )

            Surface(
                modifier = Modifier.size(168.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, glass.glassBorder),
                shadowElevation = 0.dp,
            ) {
                PhasesRemoteImage(
                    url = topTrack?.imageUrl,
                    contentDescription = topTrack?.title ?: "Top Track",
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = topTrack?.title ?: "Unknown Track",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = topTrack?.artistName ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
                if (topTrack != null &&
                    topTrack.albumName.isNotBlank() &&
                    !topTrack.albumName.equals("Single", ignoreCase = true)
                ) {
                    Text(
                        text = topTrack.albumName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (topTrack != null) {
                    val playWord = if (topTrack.playsCount == 1) "play" else "plays"
                    Text(
                        text = "${topTrack.minutesLabel} • ${topTrack.playsCount} $playWord on ${topTrack.sourceApp}",
                        style = MonoSmallTextStyle,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorySlideTopArtist(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val topArtist = snapshot.rotation.firstOrNull()

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = stringResource(R.string.story_slide_1_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
            )

            Surface(
                modifier = Modifier.size(168.dp),
                shape = CircleShape,
                border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.45f)),
                shadowElevation = 0.dp,
            ) {
                PhasesRemoteImage(
                    url = topArtist?.imageUrl,
                    contentDescription = topArtist?.name ?: "Top Artist",
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = topArtist?.name ?: "Phases Vault",
                    style = MaterialTheme.typography.displayLarge,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (topArtist != null) {
                    Text(
                        text = "${topArtist.minutesLabel} • ${topArtist.sharePercent}% of your listening",
                        style = MonoSmallTextStyle,
                        color = colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Top track: ${topArtist.topTrack} (${topArtist.topTrackPlays}x)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorySlideTopFiveOrbit(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val maxMs = snapshot.rotation.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.story_slide_top5_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.story_slide_top5_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                )
            }

            snapshot.rotation.take(5).forEachIndexed { idx, artist ->
                val ratio = (artist.durationMs.toFloat() / maxMs.toFloat()).coerceIn(0.15f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = artist.rank,
                            style = MonoSmallTextStyle,
                            color = if (idx == 0) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                        PhasesRemoteImage(
                            url = artist.imageUrl,
                            contentDescription = artist.name,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = artist.minutesLabel,
                            style = MonoSmallTextStyle,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colorScheme.outlineVariant.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (idx == 0) colorScheme.primary else colorScheme.secondary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorySlideNocturnalPeak(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = stringResource(R.string.story_slide_2_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.secondary,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colorScheme.secondaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = snapshot.nocturnalPeak,
                    style = MonoLargeTextStyle,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.story_slide_2_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "${snapshot.moonrisePercent}% of your local listening happened between 9 PM and 2 AM.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            HourlyRhythmChart(
                hourlyDistribution = snapshot.hourlyDistribution,
                peakHourIndex = snapshot.peakHourIndex,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorySlideSoundConstellation(snapshot: WindowSnapshot) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = stringResource(R.string.story_slide_genres_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.story_slide_genres_title),
                style = MaterialTheme.typography.displayLarge,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                snapshot.genreBreakdown.forEachIndexed { idx, genre ->
                    val container = when (idx % 3) {
                        0 -> colorScheme.primary.copy(alpha = 0.16f)
                        1 -> colorScheme.secondary.copy(alpha = 0.16f)
                        else -> colorScheme.tertiary.copy(alpha = 0.16f)
                    }
                    val content = when (idx % 3) {
                        0 -> colorScheme.primary
                        1 -> colorScheme.secondary
                        else -> colorScheme.tertiary
                    }
                    Surface(
                        shape = CircleShape,
                        color = container,
                        border = BorderStroke(1.dp, glass.glassBorder),
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = genre.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "${genre.percent}%",
                                style = MonoSmallTextStyle,
                                color = content,
                            )
                        }
                    }
                }
            }

            if (snapshot.sourceBreakdown.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    snapshot.sourceBreakdown.forEach { app ->
                        Surface(
                            shape = CircleShape,
                            color = glass.glassSubCard,
                            border = BorderStroke(1.dp, glass.glassBorder),
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = "${app.appName} • ${app.percent}%",
                                style = MonoSmallTextStyle,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = "${snapshot.uniqueArtistsCount} artists across ${snapshot.uniqueTracksCount} tracks saved locally.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StorySlideCardsReady(
    snapshot: WindowSnapshot,
    onChooseTemplate: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    PhasesGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        backgroundColor = glass.glassCard,
        borderColor = glass.glassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.story_slide_3_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = snapshot.listenerArchetype,
                style = MaterialTheme.typography.displayLarge,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = snapshot.listenerArchetypeSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "${snapshot.playsLabel} • ${snapshot.totalHoursLabel} • ${snapshot.longestStreakDays}d streak",
                style = MonoSmallTextStyle,
                color = colorScheme.secondary,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onChooseTemplate,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("choose_template_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.story_choose_template),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
