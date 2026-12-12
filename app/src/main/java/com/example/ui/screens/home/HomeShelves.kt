package com.example.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BrowseCard
import com.example.model.HomeShelf
import com.example.model.Track
import com.example.ui.components.BrowseCardItem
import com.example.ui.components.GlassCard
import com.example.ui.components.SonoraArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraPalette
import kotlinx.coroutines.delay

@Composable
internal fun SectionTitleHeader(
    eyebrow: String?,
    title: String
) {
    val palette = LocalSonoraPalette.current
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        if (!eyebrow.isNullOrBlank()) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListenAgainTile(
    track: Track,
    isPlayingCurrent: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSonoraPalette.current
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMoreClick()
                }
            )
            .padding(2.dp)
            .testTag("recent_card_${track.videoId}")
    ) {
        SonoraArtwork(
            url = track.artworkUrl,
            contentDescription = track.title,
            modifier = Modifier.size(138.dp),
            cornerRadius = 11.dp
        )
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isPlayingCurrent) accent else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recent_card_more_${track.videoId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Más opciones para ${track.title}",
                    tint = SonoraTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun QuickPicksSection(
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaybackPlaying: Boolean,
    accent: Color,
    autoMixEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val performanceMode = LocalPerformanceMode.current
    val palette = LocalSonoraPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "PARA EMPEZAR RADIO",
                style = MaterialTheme.typography.labelSmall,
                color = SonoraTextSecondary
            )
            Text(
                text = "Selección rápida",
                style = MaterialTheme.typography.headlineMedium,
                color = SonoraTextPrimary
            )
        }
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_refresh_suggestions_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Actualizar sugerencias",
                tint = SonoraTextSecondary
            )
        }
    }

    Spacer(Modifier.height(6.dp))
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("home_suggested_set_card"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val palette = LocalSonoraPalette.current
                Surface(
                    onClick = { onPlayAll(tracks) },
                    shape = RoundedCornerShape(50),
                    color = palette.elevated,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("play_suggested_set_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Iniciar radio (${tracks.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SonoraTextPrimary
                        )
                    }
                }

                Surface(
                    onClick = { onPlayAutoMixSet(tracks) },
                    shape = RoundedCornerShape(50),
                    color = if (autoMixEnabled) accent.copy(alpha = 0.22f) else palette.elevated,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("home_suggested_automix_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (autoMixEnabled) accent else SonoraTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "AutoMix",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (autoMixEnabled) Color.White else SonoraTextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            val limitedTracks = remember(tracks) { tracks.take(16) }
            if (performanceMode) {
                YtmMultiColumnTrackPager(
                    tracks = limitedTracks,
                    activeTrackId = activeTrackId,
                    isPlaybackPlaying = isPlaybackPlaying,
                    accent = accent,
                    onPlayTrack = { track -> onPlayTrack(track, limitedTracks) },
                    onTrackMore = onTrackMore
                )
            } else {
                AnimatedContent(
                    targetState = limitedTracks,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                    contentKey = { list -> list.joinToString(",") { it.videoId } },
                    label = "quick_picks_content"
                ) { currentTracks ->
                    YtmMultiColumnTrackPager(
                        tracks = currentTracks,
                        activeTrackId = activeTrackId,
                        isPlaybackPlaying = isPlaybackPlaying,
                        accent = accent,
                        onPlayTrack = { track -> onPlayTrack(track, currentTracks) },
                        onTrackMore = onTrackMore
                    )
                }
            }
        }
    }
}

@Composable
internal fun YtmMultiColumnTrackPager(
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaybackPlaying: Boolean,
    accent: Color = LocalSonoraAccent.current,
    onPlayTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val palette = LocalSonoraPalette.current
    val pages = remember(tracks) { tracks.chunked(4) }
    if (pages.size <= 1) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            tracks.forEachIndexed { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlayingCurrent = activeTrackId == track.videoId,
                    isActuallyPlaying = isPlaybackPlaying,
                    indexLabel = "${idx + 1}",
                    showDivider = idx < tracks.lastIndex,
                    onClick = { onPlayTrack(track) },
                    onMoreClick = { onTrackMore(track) }
                )
            }
        }
    } else {
        val pagerState = rememberPagerState(pageCount = { pages.size })
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 6.dp),
                pageSpacing = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_picks_horizontal_pager")
            ) { pageIndex ->
                val pageTracks = pages[pageIndex]
                Column(modifier = Modifier.fillMaxWidth()) {
                    pageTracks.forEachIndexed { rowIdx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingCurrent = activeTrackId == track.videoId,
                            isActuallyPlaying = isPlaybackPlaying,
                            showDivider = rowIdx < pageTracks.lastIndex,
                            onClick = { onPlayTrack(track) },
                            onMoreClick = { onTrackMore(track) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (selected) 14.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent else palette.controlFill)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MixesParaTiShelf(
    shelf: HomeShelf,
    onPlayMix: (Track) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val palette = LocalSonoraPalette.current
    val haptics = LocalHapticFeedback.current
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        SectionTitleHeader(
            eyebrow = shelf.subtitle,
            title = shelf.title
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(shelf.tracks, key = { "artist_mix_${it.videoId}" }, contentType = { "artist_mix" }) { track ->
                val artistLabel = track.artist.substringBefore(",").trim().ifBlank { track.title }
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onPlayMix(track) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTrackMore(track)
                            }
                        )
                        .padding(2.dp)
                        .testTag("home_mix_card_${track.videoId}")
                ) {
                    Box(modifier = Modifier.size(142.dp)) {
                        SonoraArtwork(
                            url = track.artworkUrl,
                            contentDescription = "Mix de $artistLabel",
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 14.dp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        )
                        IconButton(
                            onClick = { onTrackMore(track) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("home_mix_card_more_${track.videoId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Más opciones para Mix de $artistLabel",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "MIX",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "Mix de $artistLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Radio personalizada",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun ParaTiCarousel(
    suggestedSongSet: List<Track>,
    heroCards: List<BrowseCard>,
    accent: Color,
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit
) {
    Column {
        SectionTitleHeader(
            eyebrow = "CURADO PARA HOY",
            title = "Para ti hoy"
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.testTag("home_hero_carousel")
        ) {
            if (suggestedSongSet.isNotEmpty()) {
                item(key = "hero_mix_set", contentType = "hero_mix_card") {
                    val lead = suggestedSongSet.first()
                    ParaTiHeroArtCard(
                        artworkUrl = lead.artworkUrl,
                        eyebrow = "MIX DEL DÍA",
                        title = lead.title,
                        subtitle = "${suggestedSongSet.size} temas • Fundido listo",
                        eyebrowColor = accent,
                        onClick = { onPlayAutoMixSet(suggestedSongSet) }
                    )
                }
            }
            items(heroCards, key = { "hero_card_${it.id}" }, contentType = { "hero_card" }) { card ->
                ParaTiHeroArtCard(
                    artworkUrl = card.artworkUrl,
                    eyebrow = "DESTACADO",
                    title = card.title,
                    subtitle = card.subtitle,
                    eyebrowColor = Color.White.copy(alpha = 0.78f),
                    onClick = { onOpenCard(card) }
                )
            }
        }
    }
}

@Composable
private fun ParaTiHeroArtCard(
    artworkUrl: String,
    eyebrow: String,
    title: String,
    subtitle: String,
    eyebrowColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(236.dp)
            .height(276.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        SonoraArtwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 20.dp
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.16f),
                        1.0f to Color.Black.copy(alpha = 0.86f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = eyebrowColor,
                maxLines = 1
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun YtmShelfBlock(
    shelf: HomeShelf,
    activeTrackId: String?,
    isPlaybackPlaying: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val performanceMode = LocalPerformanceMode.current
    Column(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .heightIn(min = 180.dp)
    ) {
        SectionTitleHeader(
            eyebrow = shelf.subtitle,
            title = shelf.title
        )
        Spacer(Modifier.height(8.dp))

        if (shelf.tracks.isNotEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                val limitedTracks = remember(shelf.tracks) { shelf.tracks.take(16) }
                if (performanceMode) {
                    ShelfTracksContent(
                        displayTracks = limitedTracks,
                        allShelfTracks = shelf.tracks,
                        isQuickPicks = shelf.isQuickPicks,
                        activeTrackId = activeTrackId,
                        isPlaybackPlaying = isPlaybackPlaying,
                        onPlayTrack = onPlayTrack,
                        onTrackMore = onTrackMore
                    )
                } else {
                    AnimatedContent(
                        targetState = limitedTracks,
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                        contentKey = { list -> list.joinToString(",") { it.videoId } },
                        label = "shelf_tracks_${shelf.title}"
                    ) { displayTracks ->
                        ShelfTracksContent(
                            displayTracks = displayTracks,
                            allShelfTracks = shelf.tracks,
                            isQuickPicks = shelf.isQuickPicks,
                            activeTrackId = activeTrackId,
                            isPlaybackPlaying = isPlaybackPlaying,
                            onPlayTrack = onPlayTrack,
                            onTrackMore = onTrackMore
                        )
                    }
                }
            }
        }

        if (shelf.items.isNotEmpty()) {
            if (shelf.tracks.isNotEmpty()) Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = shelf.items,
                    key = { "${shelf.title}_${it.id}" },
                    contentType = { "browse_card" }
                ) { card ->
                    BrowseCardItem(
                        card = card,
                        onClick = { onOpenCard(card) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfTracksContent(
    displayTracks: List<Track>,
    allShelfTracks: List<Track>,
    isQuickPicks: Boolean,
    activeTrackId: String?,
    isPlaybackPlaying: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    Box(modifier = Modifier.padding(vertical = 6.dp)) {
        if (displayTracks.size >= 5 || isQuickPicks) {
            YtmMultiColumnTrackPager(
                tracks = displayTracks,
                activeTrackId = activeTrackId,
                isPlaybackPlaying = isPlaybackPlaying,
                onPlayTrack = { track -> onPlayTrack(track, allShelfTracks) },
                onTrackMore = onTrackMore
            )
        } else {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                displayTracks.forEachIndexed { idx, track ->
                    TrackRowItem(
                        track = track,
                        isPlayingCurrent = activeTrackId == track.videoId,
                        isActuallyPlaying = isPlaybackPlaying,
                        showDivider = idx < displayTracks.lastIndex,
                        onClick = { onPlayTrack(track, allShelfTracks) },
                        onMoreClick = { onTrackMore(track) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpotifyImportHomeBanner(
    onOpenSpotifyImport: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .heightIn(min = 48.dp)
            .testTag("home_spotify_import_banner"),
        shape = RoundedCornerShape(18.dp),
        onClick = onOpenSpotifyImport
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryAdd,
                contentDescription = null,
                tint = Color(0xFF1DB954),
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Importar playlists de Spotify",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "Trae tus playlists con un enlace y escúchalas sin anuncios",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun <T> rememberThrottledShelfState(
    value: T,
    minIntervalMs: Long = 2000L,
    isEmptyValue: (T) -> Boolean
): T {
    var displayed by remember { mutableStateOf(value) }
    var lastCommitMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(value) {
        if (displayed == value) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val isInitialReveal = isEmptyValue(displayed) && !isEmptyValue(value)
        val elapsed = now - lastCommitMs
        if (isInitialReveal || lastCommitMs == 0L || elapsed >= minIntervalMs) {
            displayed = value
            lastCommitMs = now
        } else {
            delay((minIntervalMs - elapsed).coerceAtLeast(16L))
            displayed = value
            lastCommitMs = System.currentTimeMillis()
        }
    }
    return displayed
}

@Composable
internal fun HomeFeedSkeletonPlaceholder(modifier: Modifier = Modifier) {
    val palette = LocalSonoraPalette.current
    val performanceMode = LocalPerformanceMode.current
    val shimmerBrush = if (performanceMode) {
        Brush.linearGradient(listOf(palette.surface.copy(alpha = 0.72f), palette.surface.copy(alpha = 0.72f)))
    } else {
        val transition = rememberInfiniteTransition(label = "home_skeleton_shimmer")
        val shift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_shift"
        )
        Brush.linearGradient(
            colors = listOf(
                palette.elevated.copy(alpha = 0.72f),
                if (palette.isDark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.80f),
                palette.elevated.copy(alpha = 0.72f)
            ),
            start = Offset(shift - 260f, 0f),
            end = Offset(shift + 260f, 220f)
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_skeleton_placeholder"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(shimmerBrush)
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerBrush)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(modifier = Modifier.width(136.dp)) {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(shimmerBrush)
                        )
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height(13.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(shimmerBrush)
                            )
                        }
                    }
                }
            }
        }
    }
}
