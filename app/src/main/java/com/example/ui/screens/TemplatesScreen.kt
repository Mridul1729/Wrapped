package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhasesMediaUrls
import com.example.data.RecapTemplateId
import com.example.data.TemplateCategory
import com.example.data.WindowSnapshot
import com.example.ui.PhasesUiState
import com.example.ui.components.HourlyRhythmChart
import com.example.ui.components.PhasesGlassCard
import com.example.ui.components.PhasesRemoteImage
import com.example.ui.components.PhasesTopHeader
import com.example.ui.theme.LocalPhasesGlass
import com.example.ui.theme.MonoLargeTextStyle
import com.example.ui.theme.MonoSmallTextStyle

@Composable
fun TemplatesScreen(
    uiState: PhasesUiState,
    onSelectCategory: (TemplateCategory) -> Unit,
    onUseCard: (RecapTemplateId) -> Unit,
    onDismissPreview: () -> Unit,
    onShareCard: (RecapTemplateId) -> Unit,
    onOpenVault: () -> Unit,
    onToggleTheme: () -> Unit,
    onBackHome: () -> Unit,
    bottomDockPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBackHome)

    val colorScheme = MaterialTheme.colorScheme
    val snapshot = if (uiState.year2026Snapshot.hasData) {
        uiState.year2026Snapshot
    } else {
        uiState.snapshot
    }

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
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.templates_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.templates_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                TemplateFilterChipsRow(
                    selectedCategory = uiState.selectedTemplateCategory,
                    onSelectCategory = onSelectCategory,
                )
            }

            items(
                items = uiState.filteredTemplates,
                key = { it.name },
            ) { templateId ->
                RecapTemplateCard(
                    templateId = templateId,
                    snapshot = snapshot,
                    onUseCard = { onUseCard(templateId) },
                )
            }
        }
    }

    val previewTemplate = uiState.previewTemplate
    if (previewTemplate != null) {
        TemplatePreviewShareSheet(
            templateId = previewTemplate,
            snapshot = snapshot,
            onShare = { onShareCard(previewTemplate) },
            onDismiss = onDismissPreview,
        )
    }
}

@Composable
private fun TemplateFilterChipsRow(
    selectedCategory: TemplateCategory,
    onSelectCategory: (TemplateCategory) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TemplateCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            val bg by animateColorAsState(
                targetValue = if (selected) colorScheme.primary else glass.glassCard,
                animationSpec = tween(durationMillis = 120),
                label = "filterChipBg",
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                animationSpec = tween(durationMillis = 120),
                label = "filterChipText",
            )
            val borderStroke = if (selected) null else BorderStroke(1.dp, glass.glassBorder)
            val tag = when (category) {
                TemplateCategory.ALL -> "filter_all"
                TemplateCategory.AURA -> "filter_aura"
                TemplateCategory.ORBIT -> "filter_orbit"
                TemplateCategory.TELEMETRY -> "filter_telemetry"
                TemplateCategory.RECEIPT -> "filter_receipt"
            }

            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(tag)
                    .clip(CircleShape)
                    .clickable { onSelectCategory(category) },
                shape = CircleShape,
                color = bg,
                border = borderStroke,
                shadowElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(category.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapTemplateCard(
    templateId: RecapTemplateId,
    snapshot: WindowSnapshot,
    onUseCard: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    val badgeColor = when (templateId) {
        RecapTemplateId.MOON_PHASE_AURA, RecapTemplateId.SOUND_CONSTELLATION -> colorScheme.primary
        RecapTemplateId.TOP_ARTISTS_ORBIT -> colorScheme.secondary
        RecapTemplateId.MIDNIGHT_TELEMETRY, RecapTemplateId.WRAPPED_RECEIPT -> colorScheme.tertiary
    }
    val rightTag = when (templateId) {
        RecapTemplateId.MOON_PHASE_AURA -> stringResource(R.string.template_1_year)
        RecapTemplateId.TOP_ARTISTS_ORBIT -> stringResource(R.string.template_2_tag)
        RecapTemplateId.MIDNIGHT_TELEMETRY -> stringResource(R.string.template_3_tag)
        RecapTemplateId.WRAPPED_RECEIPT -> stringResource(R.string.template_4_tag)
        RecapTemplateId.SOUND_CONSTELLATION -> stringResource(R.string.template_5_tag)
    }
    val useButtonTag = when (templateId) {
        RecapTemplateId.MOON_PHASE_AURA -> "use_card_aura"
        RecapTemplateId.TOP_ARTISTS_ORBIT -> "use_card_orbit"
        RecapTemplateId.MIDNIGHT_TELEMETRY -> "use_card_telemetry"
        RecapTemplateId.WRAPPED_RECEIPT -> "use_card_receipt"
        RecapTemplateId.SOUND_CONSTELLATION -> "use_card_constellation"
    }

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
                Text(
                    text = stringResource(templateId.badgeRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                )
                Text(
                    text = rightTag,
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            TemplateVisualPreview(templateId = templateId, snapshot = snapshot)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(templateId.footerTitleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )

                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(useButtonTag)
                        .clip(CircleShape)
                        .clickable(onClick = onUseCard),
                    shape = CircleShape,
                    color = glass.glassSubCard,
                    border = BorderStroke(1.dp, glass.glassBorder),
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_use_card),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TemplateVisualPreview(
    templateId: RecapTemplateId,
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    when (templateId) {
        RecapTemplateId.MOON_PHASE_AURA -> MoonPhaseAuraPreview(snapshot, modifier)
        RecapTemplateId.TOP_ARTISTS_ORBIT -> TopArtistsOrbitPreview(snapshot, modifier)
        RecapTemplateId.MIDNIGHT_TELEMETRY -> MidnightTelemetryPreview(snapshot, modifier)
        RecapTemplateId.WRAPPED_RECEIPT -> WrappedReceiptPreview(snapshot, modifier)
        RecapTemplateId.SOUND_CONSTELLATION -> SoundConstellationPreview(snapshot, modifier)
    }
}

@Composable
private fun MoonPhaseAuraPreview(
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    val glass = LocalPhasesGlass.current
    val previewImage = snapshot.rotation.firstOrNull()?.imageUrl ?: PhasesMediaUrls.MOON_ORB_URL

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = glass.templateAuraSurface,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(112.dp),
                shape = CircleShape,
                border = BorderStroke(1.5.dp, glass.templateAuraAccent.copy(alpha = 0.55f)),
                shadowElevation = 0.dp,
            ) {
                PhasesRemoteImage(
                    url = previewImage,
                    contentDescription = stringResource(R.string.cd_lunar_orb),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.template_1_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.templateAuraAccent,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (snapshot.hasData) snapshot.listenerArchetype else snapshot.lunarPhaseTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = glass.templateAuraTitle,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (snapshot.hasData) {
                        "${snapshot.totalHoursLabel} • ${snapshot.topGenreSummary}"
                    } else {
                        "Play music to unlock"
                    },
                    style = MonoSmallTextStyle,
                    color = glass.templateAuraSubtle,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TopArtistsOrbitPreview(
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val previewSurface = if (glass.isDark) {
        colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
    } else {
        colorScheme.surfaceContainerLowest
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = previewSurface,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = stringResource(R.string.template_2_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.template_2_vault),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.primary,
                )
            }

            if (snapshot.rotation.isEmpty()) {
                Text(
                    text = "Your top 5 artists will appear here once plays are captured.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.rotation.take(5).forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = item.rank,
                                style = MonoSmallTextStyle,
                                color = if (idx == 0) colorScheme.primary else colorScheme.onSurfaceVariant,
                            )
                            PhasesRemoteImage(
                                url = item.imageUrl,
                                contentDescription = item.name,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape),
                            )
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.minutesLabel,
                                style = MonoSmallTextStyle,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MidnightTelemetryPreview(
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = glass.templateTelemetrySurface,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.template_3_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSecondaryContainer,
                )
                Icon(
                    imageVector = Icons.Outlined.Nightlight,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = snapshot.nocturnalPeak,
                style = MonoLargeTextStyle,
                color = colorScheme.onSurface,
            )
            HourlyRhythmChart(
                hourlyDistribution = snapshot.hourlyDistribution,
                peakHourIndex = snapshot.peakHourIndex,
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.template_3_label_left),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${snapshot.moonrisePercent}% of plays",
                        style = MonoSmallTextStyle,
                        color = colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.template_3_label_right),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.template_3_val_right),
                        style = MonoSmallTextStyle,
                        color = colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedReceiptPreview(
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current
    val receiptBg = if (glass.isDark) colorScheme.surfaceContainerLowest else colorScheme.surfaceContainerLowest

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = receiptBg,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "PHASES VAULT RECEIPT",
                    style = MonoSmallTextStyle,
                    color = colorScheme.primary,
                )
                Text(
                    text = "2026",
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))
            if (snapshot.topTracks.isEmpty()) {
                Text(
                    text = "00 NO TRACKS LOGGED YET",
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                snapshot.topTracks.take(5).forEach { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${track.rank} ${track.title}",
                            style = MonoSmallTextStyle,
                            color = colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.minutesLabel,
                            style = MonoSmallTextStyle,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "TOTAL LOGGED",
                    style = MonoSmallTextStyle,
                    color = colorScheme.onSurfaceVariant,
                )
                Text(
                    text = snapshot.totalHoursLabel.uppercase(),
                    style = MonoSmallTextStyle,
                    color = colorScheme.secondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundConstellationPreview(
    snapshot: WindowSnapshot,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPhasesGlass.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = glass.glassSubCard,
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.template_5_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onSurface,
            )
            if (snapshot.genreBreakdown.isEmpty()) {
                Text(
                    text = "Genres unlock automatically as songs play.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    snapshot.genreBreakdown.forEachIndexed { idx, genre ->
                        val accent = if (idx % 2 == 0) colorScheme.primary else colorScheme.secondary
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, glass.glassBorder),
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = "${genre.name.substringBefore(" •")} • ${genre.percent}%",
                                style = MonoSmallTextStyle,
                                color = colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            Text(
                text = "${snapshot.uniqueArtistsCount} artists • ${snapshot.uniqueTracksCount} tracks",
                style = MonoSmallTextStyle,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplatePreviewShareSheet(
    templateId: RecapTemplateId,
    snapshot: WindowSnapshot,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(templateId.footerTitleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = stringResource(templateId.badgeRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.primary,
                )
            }

            TemplateVisualPreview(templateId = templateId, snapshot = snapshot)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_close))
                }
                Button(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_card_confirm"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share_card))
                }
            }
        }
    }
}
