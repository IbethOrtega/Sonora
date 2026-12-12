package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.HourlyListeningStat
import com.example.model.StatsPeriod
import com.example.model.Track
import com.example.player.PlaybackUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackRowItem
import com.example.ui.components.sonoraLiquidGlassSurface
import com.example.ui.screens.settings.SettingsGroupCard
import com.example.ui.screens.settings.SettingsHairlineDivider
import com.example.ui.screens.settings.SettingsSectionTitle
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraAccentSecondary
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.SonoraViewModel
import java.util.Locale

@Composable
fun StatsScreen(
    viewModel: SonoraViewModel,
    playbackState: PlaybackUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val accent = LocalSonoraAccent.current
    val accentSecondary = LocalSonoraAccentSecondary.current
    val palette = LocalSonoraPalette.current
    val period by viewModel.detailedStatsPeriod.collectAsStateWithLifecycle()
    val stats by viewModel.detailedStats.collectAsStateWithLifecycle()

    val hours = stats.estimatedMinutes / 60L
    val mins = stats.estimatedMinutes % 60L
    val totalTimeLabel = if (hours > 0L) "${hours}h ${mins}m" else "${mins} min"
    val peakHourEntry = remember(stats.hourlyDistribution) {
        stats.hourlyDistribution.maxByOrNull { it.playCount }?.takeIf { it.playCount > 0 }
    }
    val peakHourLabel = peakHourEntry?.let { String.format(Locale.getDefault(), "%02d:00", it.hour) } ?: "--"
    val downloadSizeLabel = remember(stats.downloadedBytes) {
        val mb = stats.downloadedBytes / (1024f * 1024f)
        if (mb >= 1024f) {
            String.format(Locale("es", "ES"), "%.2f GB", mb / 1024f)
        } else {
            String.format(Locale("es", "ES"), "%.1f MB", mb)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("stats_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .sonoraLiquidGlassSurface(
                        shape = CircleShape,
                        blurRadius = 10.dp,
                        refractionHeight = 6.dp,
                        refractionAmount = 10.dp,
                        surfaceAlpha = 0.44f
                    )
                    .minimumInteractiveComponentSize()
                    .testTag("stats_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = palette.textPrimary
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Estadísticas",
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tu actividad real calculada desde tu biblioteca",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stats_history_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "Abrir historial",
                    tint = palette.textPrimary
                )
            }
        }

        // Period Filter Chips: Hoy, Semana, Mes, Año, Todo
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StatsPeriod.entries, key = { it.name }) { item ->
                val selected = item == period
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setDetailedStatsPeriod(item) },
                    label = { Text(item.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.25f),
                        selectedLabelColor = palette.textPrimary,
                        containerColor = palette.surface,
                        labelColor = palette.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = palette.hairline,
                        selectedBorderColor = accent.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("stats_period_${item.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            // Hero Listening Time Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    accent.copy(alpha = if (palette.isDark) 0.34f else 0.16f),
                                    accentSecondary.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                                    palette.surface
                                )
                            )
                        )
                        .border(0.5.dp, palette.hairline, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                        .testTag("stats_hero_card")
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = palette.controlFill
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BarChart,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = period.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary
                                    )
                                }
                            }
                            Text(
                                text = String.format(Locale("es", "ES"), "%.1f h", stats.estimatedMinutes / 60f),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = accent
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = totalTimeLabel,
                            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${stats.totalPlays} reproducciones • ${stats.uniqueTracks} canciones distintas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // 2x2 Summary KPI Grid (Streak, Discovered this month, Downloads & Size, Peak Hour)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_streak_card"),
                            icon = Icons.Rounded.LocalFireDepartment,
                            iconTint = Color(0xFFFF9F0A),
                            title = "Racha consecutiva",
                            value = "${stats.currentStreakDays} día(s)",
                            subtitle = "Mejor: ${stats.longestStreakDays} día(s)"
                        )
                        StatsKpiCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_discovered_card"),
                            icon = Icons.Rounded.AutoAwesome,
                            iconTint = accent,
                            title = "Nuevas este mes",
                            value = "${stats.newTracksDiscoveredThisMonth}",
                            subtitle = "Canciones descubiertas"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_downloads_card"),
                            icon = Icons.Rounded.DownloadDone,
                            iconTint = Color(0xFF64D2FF),
                            title = "Descargadas",
                            value = "${stats.downloadedTracksCount} pista(s)",
                            subtitle = downloadSizeLabel
                        )
                        StatsKpiCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_peak_hour_card"),
                            icon = Icons.Rounded.Schedule,
                            iconTint = Color(0xFF30D158),
                            title = "Hora más activa",
                            value = peakHourLabel,
                            subtitle = peakHourEntry?.let { "${it.playCount} reproducciones" } ?: "Sin datos aún"
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            if (stats.totalPlays == 0) {
                item {
                    SettingsGroupCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Aún no hay reproducciones en «${period.label}»",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Escucha algunas canciones para ver tus horas pico, géneros y artistas favoritos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = onOpenHistory,
                                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("stats_empty_history_button")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = accent)
                                Spacer(Modifier.width(6.dp))
                                Text("Ver historial completo", color = palette.textPrimary)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            } else {
                // Hourly Bar Chart (Pure Jetpack Compose Canvas 0..23h)
                item {
                    SettingsSectionTitle("Actividad por hora del día")
                    HourlyDistributionChartCard(
                        hours = stats.hourlyDistribution,
                        accent = accent,
                        accentSecondary = accentSecondary
                    )
                    Spacer(Modifier.height(18.dp))
                }

                // Top Genres
                if (stats.topGenres.isNotEmpty()) {
                    item {
                        SettingsSectionTitle("Top géneros")
                        SettingsGroupCard(modifier = Modifier.testTag("stats_genres_card")) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                stats.topGenres.forEach { genreStat ->
                                    val pct = (genreStat.shareFraction * 100f).toInt().coerceIn(1, 100)
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Explore,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = genreStat.genre,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                    color = palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "$pct% • ${genreStat.totalPlays}×",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.textSecondary
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(palette.elevated)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(genreStat.shareFraction.coerceIn(0.06f, 1f))
                                                    .height(7.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(accent, accent.copy(alpha = 0.65f))
                                                        )
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }

                // Top Artists
                if (stats.topArtists.isNotEmpty()) {
                    item {
                        SettingsSectionTitle("Top artistas")
                        SettingsGroupCard(modifier = Modifier.testTag("stats_top_artists_card")) {
                            stats.topArtists.forEachIndexed { idx, artistStat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (idx == 0) accent.copy(alpha = 0.22f) else palette.elevated
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (idx == 0) accent else palette.textSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .width(28.dp)
                                                .padding(vertical = 4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = artistStat.artist,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${artistStat.totalPlays}× • ${artistStat.estimatedMinutes} min",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary
                                    )
                                }
                                if (idx < stats.topArtists.lastIndex) {
                                    SettingsHairlineDivider(56.dp)
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }

                // Top Tracks
                if (stats.topTracks.isNotEmpty()) {
                    val topQueue = stats.topTracks.map { it.track }
                    item {
                        SettingsSectionTitle("Top canciones")
                    }
                    items(
                        count = stats.topTracks.size,
                        key = { idx -> "stats_top_track_${stats.topTracks[idx].track.videoId}_$idx" }
                    ) { idx ->
                        val stat = stats.topTracks[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                TrackRowItem(
                                    track = stat.track,
                                    indexLabel = "${idx + 1}",
                                    isPlayingCurrent = playbackState.currentTrack?.videoId == stat.track.videoId,
                                    isActuallyPlaying = playbackState.isPlaying,
                                    showDivider = idx < stats.topTracks.lastIndex,
                                    onClick = { onPlayQueue(topQueue, idx) },
                                    onMoreClick = { onTrackMore(stat.track) }
                                )
                            }
                            Text(
                                text = "${stat.playCount}×",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                                modifier = Modifier.padding(end = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsKpiCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    value: String,
    subtitle: String
) {
    val palette = LocalSonoraPalette.current
    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        borderWidth = 0.5.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconTint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HourlyDistributionChartCard(
    hours: List<HourlyListeningStat>,
    accent: Color,
    accentSecondary: Color
) {
    val palette = LocalSonoraPalette.current
    val maxPlays = remember(hours) {
        hours.maxOfOrNull { it.playCount }?.coerceAtLeast(1) ?: 1
    }
    val peakHour = remember(hours) {
        hours.maxByOrNull { it.playCount }?.takeIf { it.playCount > 0 }?.hour
    }

    SettingsGroupCard(modifier = Modifier.testTag("stats_hourly_chart")) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Distribución horaria (24 h)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                if (peakHour != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = String.format(Locale.getDefault(), "Pico %02d:00", peakHour),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
            ) {
                val guideColor = palette.hairline
                listOf(0.25f, 0.5f, 0.75f, 1f).forEach { level ->
                    val y = size.height * (1f - level)
                    drawLine(
                        color = guideColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val count = hours.size.coerceAtLeast(24)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.60f).coerceIn(4.dp.toPx(), 14.dp.toPx())
                val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                val activeBrush = Brush.verticalGradient(
                    colors = listOf(accent, accentSecondary.copy(alpha = 0.80f))
                )
                val mutedBrush = Brush.verticalGradient(
                    colors = listOf(palette.controlFill, palette.hairline)
                )

                hours.forEachIndexed { idx, bucket ->
                    val ratio = (bucket.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0f, 1f)
                    val barHeight = if (bucket.playCount > 0) {
                        (size.height * ratio).coerceAtLeast(6.dp.toPx())
                    } else {
                        3.dp.toPx()
                    }
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight
                    drawRoundRect(
                        brush = if (bucket.playCount > 0) activeBrush else mutedBrush,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("0h", "6h", "12h", "18h", "23h").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary
                    )
                }
            }
        }
    }
}
