package com.example.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BrowseCard
import com.example.model.HomeShelf
import com.example.model.Track
import com.example.ui.components.AnimatedEqualizer
import com.example.ui.components.BrowseCardItem
import com.example.ui.components.GlassCard
import com.example.ui.components.SonoraArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraPalette
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
internal fun SectionTitleHeader(
    eyebrow: String?,
    title: String
) {
    val palette = LocalSonoraPalette.current
    val accent = palette.accentOnSurface
    Column(
        modifier = Modifier.padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (!eyebrow.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.85f))
                )
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp
            ),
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "listen_again_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isPlayingCurrent) accent.copy(alpha = 0.75f) else palette.hairline,
        animationSpec = tween(220),
        label = "listen_again_border"
    )
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .width(146.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(palette.surface.copy(alpha = 0.72f))
            .border(BorderStroke(if (isPlayingCurrent) 1.dp else 0.65.dp, borderColor), cardShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMoreClick()
                }
            )
            .padding(6.dp)
            .testTag("recent_card_${track.videoId}")
    ) {
        Box(modifier = Modifier.size(134.dp)) {
            SonoraArtwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 12.dp
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.56f)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlayingCurrent) accent.copy(alpha = 0.92f)
                        else Color.Black.copy(alpha = 0.52f)
                    )
                    .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isPlayingCurrent) {
                    AnimatedEqualizer(isPlaying = true, color = Color.White, modifier = Modifier.size(13.dp))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isPlayingCurrent) palette.accentOnSurface else palette.textPrimary,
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
                    tint = palette.textSecondary,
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
    val refreshRotation = if (isRefreshing && !performanceMode) {
        val transition = rememberInfiniteTransition(label = "quick_picks_refresh")
        val deg by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "refresh_spin"
        )
        deg
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(palette.accentOnSurface.copy(alpha = 0.85f))
                )
                Text(
                    text = "PARA EMPEZAR RADIO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = palette.textSecondary
                )
            }
            Text(
                text = "Selección rápida",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = palette.textPrimary
            )
        }
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(palette.surface.copy(alpha = 0.85f))
                .border(0.6.dp, palette.hairline, CircleShape)
                .testTag("home_refresh_suggestions_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Actualizar sugerencias",
                tint = if (isRefreshing) palette.accentOnSurface else palette.textSecondary,
                modifier = Modifier.graphicsLayer { rotationZ = refreshRotation }
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("home_suggested_set_card"),
        shape = RoundedCornerShape(22.dp),
        borderWidth = 0.7.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = if (palette.isDark) 0.11f else 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.2f, 0f),
                            radius = size.width * 0.75f
                        )
                    )
                }
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val radioInteraction = remember { MutableInteractionSource() }
                    val radioPressed by radioInteraction.collectIsPressedAsState()
                    val radioScale by animateFloatAsState(
                        targetValue = if (radioPressed) 0.95f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "radio_btn_scale"
                    )
                    Surface(
                        onClick = { onPlayAll(tracks) },
                        interactionSource = radioInteraction,
                        shape = RoundedCornerShape(50),
                        color = palette.elevated,
                        border = BorderStroke(0.65.dp, palette.hairline),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = radioScale
                                scaleY = radioScale
                            }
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
                                tint = palette.accentOnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Iniciar radio (${tracks.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                        }
                    }

                    val autoMixInteraction = remember { MutableInteractionSource() }
                    val autoMixPressed by autoMixInteraction.collectIsPressedAsState()
                    val autoMixScale by animateFloatAsState(
                        targetValue = if (autoMixPressed) 0.95f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "automix_btn_scale"
                    )
                    val autoMixBg by animateColorAsState(
                        targetValue = if (autoMixEnabled) accent.copy(alpha = 0.24f) else palette.elevated,
                        animationSpec = tween(220),
                        label = "automix_btn_bg"
                    )
                    val autoMixBorder by animateColorAsState(
                        targetValue = if (autoMixEnabled) accent.copy(alpha = 0.55f) else palette.hairline,
                        animationSpec = tween(220),
                        label = "automix_btn_border"
                    )
                    Surface(
                        onClick = { onPlayAutoMixSet(tracks) },
                        interactionSource = autoMixInteraction,
                        shape = RoundedCornerShape(50),
                        color = autoMixBg,
                        border = BorderStroke(0.75.dp, autoMixBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = autoMixScale
                                scaleY = autoMixScale
                            }
                            .testTag("home_suggested_automix_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (autoMixEnabled) palette.accentOnSurface else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "AutoMix",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (autoMixEnabled) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (autoMixEnabled) palette.textPrimary else palette.textSecondary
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
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    val pillWidth by animateDpAsState(
                        targetValue = if (selected) 18.dp else 6.dp,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                        label = "pager_dot_width"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) accent else palette.controlFill,
                        animationSpec = tween(200),
                        label = "pager_dot_color"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = pillWidth, height = 6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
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
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.965f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "mix_card_scale"
                )
                val shape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier
                        .width(152.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(shape)
                        .background(palette.surface.copy(alpha = 0.72f))
                        .border(BorderStroke(0.65.dp, palette.hairline), shape)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = { onPlayMix(track) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTrackMore(track)
                            }
                        )
                        .padding(6.dp)
                        .testTag("home_mix_card_${track.videoId}")
                ) {
                    Box(modifier = Modifier.size(140.dp)) {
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
                                        0.2f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.76f)
                                    )
                                )
                        )
                        IconButton(
                            onClick = { onTrackMore(track) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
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
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.48f),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = "MIX",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(
                            text = "Mix de $artistLabel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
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
}

@Composable
internal fun ParaTiCarousel(
    suggestedSongSet: List<Track>,
    heroCards: List<BrowseCard>,
    accent: Color,
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit
) {
    val performanceMode = LocalPerformanceMode.current
    val carouselState = rememberLazyListState()
    val hasSuggested = suggestedSongSet.isNotEmpty()

    Column {
        SectionTitleHeader(
            eyebrow = "CURADO PARA HOY",
            title = "Para ti hoy"
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            state = carouselState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.testTag("home_hero_carousel")
        ) {
            if (hasSuggested) {
                item(key = "hero_mix_set", contentType = "hero_mix_card") {
                    val lead = suggestedSongSet.first()
                    val scrollScale by heroFocusScale(carouselState, 0, performanceMode)
                    ParaTiHeroArtCard(
                        artworkUrl = lead.artworkUrl,
                        eyebrow = "MIX DEL DÍA",
                        title = lead.title,
                        subtitle = "${suggestedSongSet.size} temas • Fundido listo",
                        eyebrowColor = accent,
                        focusFactor = scrollScale,
                        onClick = { onPlayAutoMixSet(suggestedSongSet) }
                    )
                }
            }
            itemsIndexed(
                items = heroCards,
                key = { _, card -> "hero_card_${card.id}" },
                contentType = { _, _ -> "hero_card" }
            ) { idx, card ->
                val listIndex = if (hasSuggested) idx + 1 else idx
                val scrollScale by heroFocusScale(carouselState, listIndex, performanceMode)
                ParaTiHeroArtCard(
                    artworkUrl = card.artworkUrl,
                    eyebrow = "DESTACADO",
                    title = card.title,
                    subtitle = card.subtitle,
                    eyebrowColor = Color.White.copy(alpha = 0.88f),
                    focusFactor = scrollScale,
                    onClick = { onOpenCard(card) }
                )
            }
        }
    }
}

@Composable
private fun heroFocusScale(
    listState: LazyListState,
    index: Int,
    performanceMode: Boolean
) = remember(listState, index, performanceMode) {
    derivedStateOf {
        if (performanceMode) {
            1f
        } else {
            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            if (itemInfo == null || layoutInfo.viewportSize.width == 0) {
                1f
            } else {
                val viewportCenter = layoutInfo.viewportStartOffset + layoutInfo.viewportSize.width / 2f
                val itemCenter = itemInfo.offset + itemInfo.size / 2f
                val dist = abs(viewportCenter - itemCenter) / (layoutInfo.viewportSize.width * 0.72f)
                (1f - dist.coerceIn(0f, 1f) * 0.05f).coerceIn(0.95f, 1f)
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
    focusFactor: Float = 1f,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "hero_card_scale"
    )
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .width(246.dp)
            .height(286.dp)
            .graphicsLayer {
                val totalScale = pressScale * focusFactor
                scaleX = totalScale
                scaleY = totalScale
                alpha = 0.85f + ((focusFactor - 0.95f) / 0.05f) * 0.15f
            }
            .clip(shape)
            .border(BorderStroke(0.85.dp, Color.White.copy(alpha = 0.22f)), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        SonoraArtwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 24.dp
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.18f),
                        0.45f to Color.Black.copy(alpha = 0.14f),
                        1.0f to Color.Black.copy(alpha = 0.88f)
                    )
                )
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.44f),
            border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = eyebrowColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 24.sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.40f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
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
                shape = RoundedCornerShape(22.dp),
                borderWidth = 0.65.dp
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
    val spotifyGreen = Color(0xFF1DB954)
    val greenTop = remember { lerp(spotifyGreen, Color.White, 0.22f) }
    val greenBottom = remember { lerp(spotifyGreen, Color.Black, 0.22f) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "spotify_banner_scale"
    )
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.surface)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            spotifyGreen.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.5f),
                        radius = size.width * 0.7f
                    )
                )
            }
            .border(BorderStroke(0.7.dp, palette.hairline), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onOpenSpotifyImport
            )
            .testTag("home_spotify_import_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(greenTop, spotifyGreen, greenBottom)))
                    .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryAdd,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Importar playlists de Spotify",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                Text(
                    text = "Trae tus playlists con un enlace y escúchalas sin anuncios",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.controlFill.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Abrir importador de Spotify",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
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
