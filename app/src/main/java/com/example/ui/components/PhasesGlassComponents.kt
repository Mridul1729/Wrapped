package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness3
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.service.LiveNowPlaying
import com.example.ui.DetectedAppOption
import com.example.ui.theme.LocalPhasesGlass
import com.example.ui.theme.MonoSmallTextStyle
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

object PhasesRoutes {
    const val HOME = "home"
    const val STORY = "story"
    const val TEMPLATES = "templates"
}

@Composable
fun PhasesAmbientBackground(
    modifier: Modifier = Modifier,
    isStory: Boolean = false,
) {
    val glass = LocalPhasesGlass.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val transition = rememberInfiniteTransition(label = "lunarNebula")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "nebulaDrift",
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val driftX = cos(phase) * (w * 0.045f)
        val driftY = sin(phase) * (h * 0.032f)

        if (isStory) {
            val c1 = Offset(w * 0.5f + driftX, h * 0.08f + driftY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientOrbPrimary, Color.Transparent),
                    center = c1,
                    radius = w * 0.74f,
                ),
                center = c1,
                radius = w * 0.74f,
            )
            val c2 = Offset(w * 0.12f - driftX, h * 0.84f - driftY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientOrbSecondary, Color.Transparent),
                    center = c2,
                    radius = w * 0.62f,
                ),
                center = c2,
                radius = w * 0.62f,
            )
        } else {
            val c1 = Offset(w * 0.90f + driftX, h * 0.07f + driftY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientOrbPrimary, Color.Transparent),
                    center = c1,
                    radius = w * 0.68f,
                ),
                center = c1,
                radius = w * 0.68f,
            )
            val c2 = Offset(w * 0.06f - driftX, h * 0.44f + driftY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientOrbSecondary, Color.Transparent),
                    center = c2,
                    radius = w * 0.60f,
                ),
                center = c2,
                radius = w * 0.60f,
            )
            val c3 = Offset(w * 0.84f + driftX, h * 0.82f - driftY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientOrbTertiary, Color.Transparent),
                    center = c3,
                    radius = w * 0.54f,
                ),
                center = c3,
                radius = w * 0.54f,
            )
        }
    }
}

@Composable
fun PhasesGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    backgroundColor: Color = LocalPhasesGlass.current.glassCard,
    borderColor: Color = LocalPhasesGlass.current.glassBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalPhasesGlass.current
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            glass.specularTop,
            borderColor,
            borderColor.copy(alpha = 0.30f),
            glass.specularTop.copy(alpha = 0.40f),
        ),
    )

    // shadowElevation = 0.dp prevents Android's hardware shadow from rendering gray mud behind translucent light-theme cards
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.1.dp, rimBrush),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.drawBehind {
                if (size.height > 1f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                glass.innerSheenTop,
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height * 0.28f,
                        ),
                    )
                }
            },
            content = content,
        )
    }
}

@Composable
fun LiveEqualizerWaveform(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(560, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(380, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq3",
    )

    Canvas(modifier = modifier.size(width = 16.dp, height = 14.dp)) {
        val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.45f, 0.75f, 0.55f)
        val barWidth = size.width / 5f
        val gap = barWidth
        heights.forEachIndexed { idx, ratio ->
            val bh = size.height * ratio
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - bh),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun LunarOrbWithAura(
    imageUrl: String,
    contentDescription: String,
    orbSize: Dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val transition = rememberInfiniteTransition(label = "lunarOrbAura")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraPulse",
    )

    Box(
        modifier = modifier.size(orbSize + 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            if (radius <= 1f) return@Canvas
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.24f + pulse * 0.14f),
                        colorScheme.secondary.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                ),
                radius = radius,
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.80f),
                        colorScheme.secondary.copy(alpha = 0.70f),
                        Color.Transparent,
                        colorScheme.primary.copy(alpha = 0.80f),
                    ),
                ),
                startAngle = pulse * 36f,
                sweepAngle = 290f,
                useCenter = false,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Surface(
            modifier = Modifier.size(orbSize),
            shape = CircleShape,
            border = BorderStroke(1.dp, glass.glassBorder),
            shadowElevation = 0.dp,
        ) {
            PhasesRemoteImage(
                url = imageUrl,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun HourlyRhythmChart(
    hourlyDistribution: List<Float>,
    peakHourIndex: Int,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val bars = if (hourlyDistribution.size == 24) hourlyDistribution else List(24) { 0.08f }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            val count = bars.size
            val gap = 3.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            bars.forEachIndexed { hour, ratio ->
                val isMoonrise = hour >= 21 || hour <= 2
                val isPeak = hour == peakHourIndex
                val bh = (size.height * ratio.coerceIn(0.06f, 1f))
                val x = hour * (barW + gap)
                val barColor = when {
                    isPeak -> colorScheme.primary
                    isMoonrise -> colorScheme.secondary.copy(alpha = 0.85f)
                    else -> colorScheme.onSurfaceVariant.copy(alpha = if (glass.isDark) 0.30f else 0.28f)
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("12 AM", style = MonoSmallTextStyle, color = colorScheme.onSurfaceVariant)
            Text("12 PM", style = MonoSmallTextStyle, color = colorScheme.onSurfaceVariant)
            Text("9 PM+", style = MonoSmallTextStyle, color = colorScheme.secondary)
        }
    }
}

@Composable
fun PhasesTopHeader(
    isDarkTheme: Boolean,
    isLiveListenerEnabled: Boolean,
    onVaultClick: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalPhasesGlass.current
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.14f))
                    .border(1.dp, glass.glassBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Brightness3,
                    contentDescription = stringResource(R.string.cd_moon_logo),
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = stringResource(R.string.header_brand_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onSurface,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("on_device_chip")
                    .clip(CircleShape)
                    .clickable(onClick = onVaultClick),
                shape = CircleShape,
                color = glass.glassCard,
                border = BorderStroke(1.dp, glass.glassBorder),
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (isLiveListenerEnabled) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colorScheme.secondary),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = stringResource(R.string.cd_on_device_vault),
                            tint = colorScheme.secondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isLiveListenerEnabled) R.string.chip_listening_active else R.string.chip_on_device,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.secondary,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("theme_toggle_button")
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTheme),
                shape = CircleShape,
                color = glass.glassCard,
                border = BorderStroke(1.dp, glass.glassBorder),
                shadowElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PhasesFloatingNavDock(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalPhasesGlass.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 350.dp)
                .fillMaxWidth(),
            shape = CircleShape,
            color = glass.glassNav,
            border = BorderStroke(
                1.2.dp,
                Brush.linearGradient(listOf(glass.specularTop, glass.glassBorder)),
            ),
            shadowElevation = if (glass.isDark) 10.dp else 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DockNavItem(
                    label = stringResource(R.string.nav_home),
                    selected = currentRoute == PhasesRoutes.HOME,
                    selectedIcon = Icons.Filled.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    onClick = { onNavigate(PhasesRoutes.HOME) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_home"),
                )
                DockNavItem(
                    label = stringResource(R.string.nav_story),
                    selected = currentRoute == PhasesRoutes.STORY,
                    selectedIcon = Icons.Filled.AutoAwesome,
                    unselectedIcon = Icons.Outlined.AutoAwesome,
                    onClick = { onNavigate(PhasesRoutes.STORY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_story"),
                )
                DockNavItem(
                    label = stringResource(R.string.nav_templates),
                    selected = currentRoute == PhasesRoutes.TEMPLATES,
                    selectedIcon = Icons.Filled.Style,
                    unselectedIcon = Icons.Outlined.Style,
                    onClick = { onNavigate(PhasesRoutes.TEMPLATES) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_templates"),
                )
            }
        }
    }
}

@Composable
private fun DockNavItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bgColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 150),
        label = "dockItemBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 150),
        label = "dockItemContent",
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PhasesNavigationRail(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalPhasesGlass.current
    NavigationRail(
        modifier = modifier.border(1.dp, glass.glassBorder),
        containerColor = glass.glassNav,
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        NavigationRailItem(
            selected = currentRoute == PhasesRoutes.HOME,
            onClick = { onNavigate(PhasesRoutes.HOME) },
            icon = {
                Icon(
                    imageVector = if (currentRoute == PhasesRoutes.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                    contentDescription = stringResource(R.string.nav_home),
                )
            },
            label = { Text(stringResource(R.string.nav_home)) },
            modifier = Modifier.testTag("rail_home"),
        )
        NavigationRailItem(
            selected = currentRoute == PhasesRoutes.STORY,
            onClick = { onNavigate(PhasesRoutes.STORY) },
            icon = {
                Icon(
                    imageVector = if (currentRoute == PhasesRoutes.STORY) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                    contentDescription = stringResource(R.string.nav_story),
                )
            },
            label = { Text(stringResource(R.string.nav_story)) },
            modifier = Modifier.testTag("rail_story"),
        )
        NavigationRailItem(
            selected = currentRoute == PhasesRoutes.TEMPLATES,
            onClick = { onNavigate(PhasesRoutes.TEMPLATES) },
            icon = {
                Icon(
                    imageVector = if (currentRoute == PhasesRoutes.TEMPLATES) Icons.Filled.Style else Icons.Outlined.Style,
                    contentDescription = stringResource(R.string.nav_templates),
                )
            },
            label = { Text(stringResource(R.string.nav_templates)) },
            modifier = Modifier.testTag("rail_templates"),
        )
    }
}

@Composable
fun PhasesRemoteImage(
    url: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (url.isNullOrBlank()) {
        ArtworkFallbackBox(contentDescription = contentDescription, modifier = modifier)
        return
    }

    val modelData: Any = if (url.startsWith("/")) {
        val localFile = File(url)
        if (!localFile.exists() || localFile.length() <= 0L) {
            ArtworkFallbackBox(contentDescription = contentDescription, modifier = modifier)
            return
        }
        localFile
    } else {
        url
    }

    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(modelData)
            .crossfade(true)
            .build(),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                colorScheme.primaryContainer.copy(alpha = 0.45f),
                                colorScheme.secondaryContainer.copy(alpha = 0.40f),
                            ),
                        ),
                    ),
            )
        },
        error = {
            ArtworkFallbackBox(contentDescription = contentDescription, modifier = Modifier.fillMaxSize())
        },
    )
}

@Composable
private fun ArtworkFallbackBox(
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val initials = extractMonogramInitials(contentDescription)
    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(
                    colorScheme.primary.copy(alpha = 0.52f),
                    colorScheme.primaryContainer,
                ),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (initials != null) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = contentDescription,
                tint = colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun extractMonogramInitials(label: String): String? {
    val words = label
        .trim()
        .split(Regex("[\\s\\-_]+"))
        .map { word -> word.filter { it.isLetterOrDigit() } }
        .filter { it.isNotBlank() }
    if (words.isEmpty()) return null
    val joined = words.joinToString(" ").lowercase(Locale.US)
    if (joined == "top track" || joined == "top artist" || joined == "glowing lunar eclipse orb") {
        return null
    }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        words[0].length >= 2 -> words[0].take(2).uppercase(Locale.US)
        else -> words[0].take(1).uppercase(Locale.US)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnDeviceVaultSheet(
    isDarkTheme: Boolean,
    isLiveListenerEnabled: Boolean,
    liveNowPlaying: LiveNowPlaying?,
    playsLabel: String,
    minutesLogged: String,
    importStatusMessage: String?,
    autoFetchArtwork: Boolean = true,
    detectedApps: List<DetectedAppOption> = emptyList(),
    nonMusicPlaysCount: Int = 0,
    isRefreshingMetadata: Boolean = false,
    onToggleAutoFetchArtwork: (Boolean) -> Unit = {},
    onTogglePackageTracking: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshArtworkAndInfo: () -> Unit = {},
    onCleanNonMusicPlays: () -> Unit = {},
    onOpenListenerSettings: () -> Unit,
    onImportSpotifyJson: () -> Unit,
    onClearVault: () -> Unit,
    onSelectTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = colorScheme.secondary,
                )
                Text(
                    text = stringResource(R.string.vault_sheet_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.vault_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )

            // Vault Metrics Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = glass.glassSubCard,
                border = BorderStroke(1.dp, glass.glassBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.metric_minutes_logged),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = minutesLogged,
                            style = MonoSmallTextStyle,
                            color = colorScheme.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.template_3_label_right),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = playsLabel,
                            style = MonoSmallTextStyle,
                            color = colorScheme.secondary,
                        )
                    }
                }
            }

            // Live Media Listener Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = glass.glassSubCard,
                border = BorderStroke(1.dp, glass.glassBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (isLiveListenerEnabled) colorScheme.secondary else colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.vault_live_scrobble_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = if (isLiveListenerEnabled) {
                            liveNowPlaying?.let {
                                "${it.trackTitle} — ${it.artistName} (${it.sourceApp})"
                            } ?: stringResource(R.string.vault_live_enabled)
                        } else {
                            stringResource(R.string.vault_live_disabled)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenListenerSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("vault_listener_settings_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiveListenerEnabled) colorScheme.secondary else colorScheme.primary,
                            contentColor = if (isLiveListenerEnabled) colorScheme.onSecondary else colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                if (isLiveListenerEnabled) R.string.vault_listener_settings else R.string.vault_enable_listener,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Tracked Music Apps Filter Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = glass.glassSubCard,
                border = BorderStroke(1.dp, glass.glassBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.vault_tracked_apps_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = stringResource(R.string.vault_tracked_apps_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    if (detectedApps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.vault_tracked_apps_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        )
                    } else {
                        detectedApps.forEachIndexed { idx, app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (app.isDefaultBlocked) R.string.vault_app_ignored_tag else R.string.vault_app_music_tag,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (app.isDefaultBlocked && !app.isAllowed) {
                                            colorScheme.onSurfaceVariant
                                        } else {
                                            colorScheme.secondary
                                        },
                                    )
                                }
                                Switch(
                                    checked = app.isAllowed,
                                    onCheckedChange = { checked ->
                                        onTogglePackageTracking(app.packageName, checked)
                                    },
                                    modifier = Modifier.testTag("vault_app_toggle_${app.packageName}"),
                                )
                            }
                            if (idx < detectedApps.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = colorScheme.outlineVariant.copy(alpha = 0.3f),
                                )
                            }
                        }
                    }

                    if (nonMusicPlaysCount > 0) {
                        OutlinedButton(
                            onClick = onCleanNonMusicPlays,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("vault_clean_non_music_button"),
                            border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.55f)),
                        ) {
                            Icon(
                                Icons.Outlined.CleaningServices,
                                contentDescription = null,
                                tint = colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.vault_clean_non_music, nonMusicPlaysCount),
                                color = colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Artwork & Track Info Enrichment Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = glass.glassSubCard,
                border = BorderStroke(1.dp, glass.glassBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ImageSearch,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.vault_artwork_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = stringResource(R.string.vault_autofetch_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.vault_autofetch_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoFetchArtwork,
                            onCheckedChange = onToggleAutoFetchArtwork,
                            modifier = Modifier.testTag("vault_autofetch_switch"),
                        )
                    }
                    OutlinedButton(
                        onClick = onRefreshArtworkAndInfo,
                        enabled = !isRefreshingMetadata,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("vault_refresh_artwork_button"),
                    ) {
                        if (isRefreshingMetadata) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.vault_refreshing_artwork))
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.vault_refresh_artwork))
                        }
                    }
                }
            }

            // Spotify / Local JSON Importer & Clear Vault
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onImportSpotifyJson,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("vault_import_json_button"),
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.vault_import_json),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                TextButton(
                    onClick = onClearVault,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_clear_button"),
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.vault_clear_all),
                        color = colorScheme.error,
                    )
                }
            }

            if (importStatusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.secondaryContainer.copy(alpha = 0.75f),
                ) {
                    Text(
                        text = importStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            Text(
                text = stringResource(R.string.vault_sheet_theme_label),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!isDarkTheme) {
                    Button(
                        onClick = { onSelectTheme(false) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                    ) {
                        Icon(Icons.Outlined.LightMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_theme_white_moon))
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSelectTheme(false) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                    ) {
                        Icon(Icons.Outlined.LightMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_theme_white_moon))
                    }
                }

                if (isDarkTheme) {
                    Button(
                        onClick = { onSelectTheme(true) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp),
                    ) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_theme_blood_moon))
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSelectTheme(true) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                    ) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_theme_blood_moon))
                    }
                }
            }
        }
    }
}
