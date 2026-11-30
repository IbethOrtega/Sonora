package com.example.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CanvasArtwork
import com.example.model.PlaybackOrigin
import com.example.model.SonoraSettings
import com.example.model.Track
import com.example.player.DjLiveState
import com.example.player.PlaybackUiState
import com.example.ui.components.formatTimeMs
import com.example.ui.components.sonoraLiquidGlassSurface
import com.example.ui.theme.CoverGradientSpec
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.TabularTimerTextStyle
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun TurntableNowPlayingContent(
    track: Track,
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    settings: SonoraSettings,
    turntableSettings: TurntableSettingsState,
    djLiveState: DjLiveState,
    isLiked: Boolean,
    isPlayerActive: Boolean,
    canvasArtwork: CanvasArtwork?,
    coverGradient: CoverGradientSpec,
    motionDirection: PlayerMotionDirection,
    reducedMotion: Boolean,
    dismissDragModifier: Modifier,
    onCollapse: () -> Unit,
    onNavigateToOrigin: (PlaybackOrigin) -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenVoiceDj: () -> Unit,
    onSwitchDjVibe: () -> Unit,
    onStopDjLive: () -> Unit,
    onRetry: () -> Unit,
    onActiveVideoStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalSonoraAccent.current
    val haptics = rememberPlayerHaptics()
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val crossfadeZoneFraction = remember(duration, settings.crossfadeSeconds, settings.autoMixEnabled) {
        when {
            settings.crossfadeSeconds > 0 -> ((settings.crossfadeSeconds * 1000f) / duration.toFloat()).coerceIn(0f, 0.28f)
            settings.crossfadeSeconds < 0 || settings.autoMixEnabled -> (6_000f / duration.toFloat()).coerceIn(0f, 0.25f)
            else -> 0f
        }
    }
    val adaptiveArtistColor = remember(coverGradient.artistTint) {
        lerp(Color(0xFFB6B8C2), coverGradient.artistTint, 0.45f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("turntable_now_playing_screen")
    ) {
        // Full-bleed blurred backdrop extending behind status & navigation bars
        TurntableBackdropView(
            track = track,
            canvasArtwork = canvasArtwork,
            coverGradient = coverGradient,
            animatedArtworkEnabled = settings.animatedArtworkEnabled,
            allowMobileData = settings.animatedArtworkMobileData,
            animatedBackdropEnabled = turntableSettings.animatedBackdropEnabled,
            isPlaying = playbackState.isPlaying,
            isPlayerActive = isPlayerActive,
            reducedMotion = reducedMotion,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Top bar: collapse button | "Reproduciendo desde [origen]" + album | 3-dots menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dismissDragModifier)
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        onCollapse()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_collapse_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .sonoraLiquidGlassSurface(
                                shape = CircleShape,
                                blurRadius = 8.dp,
                                refractionHeight = 6.dp,
                                refractionAmount = 10.dp,
                                surfaceAlpha = 0.42f
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimizar reproductor",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PlaybackOriginCaption(
                        origin = playbackState.playbackOrigin,
                        onClick = {
                            playbackState.playbackOrigin?.let { origin ->
                                onCollapse()
                                onNavigateToOrigin(origin)
                            }
                        }
                    )
                    val albumName = track.album
                    if (!albumName.isNullOrBlank()) {
                        Text(
                            text = albumName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenAlbum)
                                .padding(horizontal = 8.dp, vertical = 1.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptics.tick()
                        onOpenOptions()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_top_options_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .sonoraLiquidGlassSurface(
                                shape = CircleShape,
                                blurRadius = 8.dp,
                                refractionHeight = 6.dp,
                                refractionAmount = 10.dp,
                                surfaceAlpha = 0.42f
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "Más opciones",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // 2. Center vinyl turntable + circular label + progress ring + tonearm
            TurntableDiscView(
                track = track,
                canvasArtwork = canvasArtwork,
                positionMsFlow = positionMsFlow,
                durationMs = duration,
                coverGradient = coverGradient,
                isPlaying = playbackState.isPlaying,
                isPlayerActive = isPlayerActive,
                animatedArtworkEnabled = settings.animatedArtworkEnabled,
                allowMobileData = settings.animatedArtworkMobileData,
                spinVinylOnPlay = turntableSettings.spinVinylOnPlay,
                showTonearm = turntableSettings.showTonearm,
                motionDirection = motionDirection,
                reducedMotion = reducedMotion,
                onSeekTo = onSeekTo,
                onActiveVideoStateChanged = onActiveVideoStateChanged,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            )

            // Optional DJ / error banners
            if (djLiveState.isActive) {
                DjLivePlayerBanner(
                    djLiveState = djLiveState,
                    onOpenVoiceDj = onOpenVoiceDj,
                    onSwitchVibe = onSwitchDjVibe,
                    onStop = onStopDjLive
                )
            }
            if (playbackState.errorMessage != null) {
                ErrorBannerWithDetail(
                    errorMessage = playbackState.errorMessage,
                    errorDetail = playbackState.errorDetail,
                    accent = accent,
                    onRetry = onRetry
                )
            }

            // 3. Lower section: bold title + heart, adaptive artist, slider, glass transport, bottom pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dismissDragModifier),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SlidingSongInfo(
                        targetState = track,
                        direction = motionDirection,
                        reducedMotion = reducedMotion,
                        modifier = Modifier.weight(1f)
                    ) { infoTrack ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenAlbum)
                            ) {
                                MarqueeText(
                                    text = infoTrack.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.3).sp
                                    ),
                                    color = Color.White,
                                    startDelayMillis = 900L,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (infoTrack.isExplicit) {
                                    ExplicitBadge()
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenArtist)
                            ) {
                                MarqueeText(
                                    text = infoTrack.artist,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.15).sp
                                    ),
                                    color = adaptiveArtistColor,
                                    startDelayMillis = 1550L
                                )
                            }
                        }
                    }

                    TurntableHeartGlassButton(
                        isLiked = isLiked,
                        activeHeartTint = coverGradient.activeStarTint,
                        onToggleLike = {
                            haptics.confirm()
                            onToggleLike()
                        }
                    )
                }

                if (turntableSettings.wavyProgressBarEnabled) {
                    TurntableWavySlider(
                        positionMsFlow = positionMsFlow,
                        durationMs = duration,
                        crossfadeZoneFraction = crossfadeZoneFraction,
                        isPlaying = playbackState.isPlaying,
                        reducedMotion = reducedMotion,
                        accent = accent,
                        trackColor = coverGradient.trackBarTint,
                        activeProgressColor = coverGradient.progressTint,
                        onSeekTo = onSeekTo
                    )
                } else {
                    ThinSlider(
                        positionMsFlow = positionMsFlow,
                        durationMs = duration,
                        crossfadeZoneFraction = crossfadeZoneFraction,
                        codecBadgeText = "",
                        isPlaying = playbackState.isPlaying,
                        hasActiveAudioFx = false,
                        accent = accent,
                        onOpenAudioSheet = onOpenAudioSheet,
                        onSeekTo = onSeekTo,
                        trackColor = coverGradient.trackBarTint,
                        activeProgressColor = coverGradient.progressTint
                    )
                }

                TurntableGlassTransportRow(
                    isPlaying = playbackState.isPlaying,
                    isBuffering = playbackState.isBuffering,
                    glowTint = coverGradient.activeStarTint,
                    onSkipPrevious = {
                        haptics.tick()
                        onSkipPrevious()
                    },
                    onTogglePlayPause = {
                        haptics.tick()
                        onTogglePlayPause()
                    },
                    onSkipNext = {
                        haptics.tick()
                        onSkipNext()
                    }
                )

                TurntableBottomGlassPill(
                    tintColor = lerp(Color.White.copy(alpha = 0.90f), coverGradient.bottomIconTint, 0.35f),
                    onOpenLyrics = {
                        haptics.tick()
                        onOpenLyrics()
                    },
                    onAddToPlaylist = {
                        haptics.confirm()
                        onAddToPlaylist()
                    },
                    onOpenQueue = {
                        haptics.tick()
                        onOpenQueue()
                    }
                )
            }
        }
    }
}

@Composable
private fun TurntableHeartGlassButton(
    isLiked: Boolean,
    activeHeartTint: Color,
    onToggleLike: () -> Unit
) {
    val heartScale by animateFloatAsState(
        targetValue = if (isLiked) 1.14f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "turntable_heart_scale"
    )
    val heartTint by animateColorAsState(
        targetValue = if (isLiked) activeHeartTint else Color.White.copy(alpha = 0.92f),
        animationSpec = tween(220),
        label = "turntable_heart_tint"
    )
    IconButton(
        onClick = onToggleLike,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("now_playing_like_button")
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .sonoraLiquidGlassSurface(
                    shape = CircleShape,
                    blurRadius = 8.dp,
                    refractionHeight = 6.dp,
                    refractionAmount = 10.dp,
                    surfaceAlpha = if (isLiked) 0.50f else 0.40f
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isLiked) "Quitar me gusta" else "Me gusta",
                tint = heartTint,
                modifier = Modifier
                    .size(21.dp)
                    .scale(heartScale)
            )
        }
    }
}

@Composable
private fun TurntableGlassTransportRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    glowTint: Color,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(56.dp)
                .sonoraLiquidGlassSurface(
                    shape = CircleShape,
                    blurRadius = 8.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 10.dp,
                    surfaceAlpha = 0.42f
                )
                .clickable(onClick = onSkipPrevious)
                .testTag("now_playing_prev_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Anterior",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(76.dp)
                .sonoraLiquidGlassSurface(
                    shape = CircleShape,
                    blurRadius = 10.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 12.dp,
                    surfaceAlpha = 0.54f
                )
                .border(
                    width = 1.dp,
                    color = lerp(Color.White.copy(alpha = 0.34f), glowTint.copy(alpha = 0.55f), 0.35f),
                    shape = CircleShape
                )
                .clickable(onClick = onTogglePlayPause)
                .testTag("now_playing_play_pause_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(56.dp)
                .sonoraLiquidGlassSurface(
                    shape = CircleShape,
                    blurRadius = 8.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 10.dp,
                    surfaceAlpha = 0.42f
                )
                .clickable(onClick = onSkipNext)
                .testTag("now_playing_next_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Siguiente",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun TurntableBottomGlassPill(
    tintColor: Color,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .sonoraLiquidGlassSurface(
                    shape = RoundedCornerShape(50),
                    blurRadius = 10.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 10.dp,
                    surfaceAlpha = 0.44f
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TurntablePillItem(
                icon = Icons.Rounded.Lyrics,
                label = "Letras",
                tint = tintColor,
                tag = "tab_lyrics_button",
                onClick = onOpenLyrics,
                modifier = Modifier.weight(1f)
            )
            TurntablePillItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Playlist",
                tint = tintColor,
                tag = "turntable_add_to_playlist_button",
                onClick = onAddToPlaylist,
                modifier = Modifier.weight(1f)
            )
            TurntablePillItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "Cola",
                tint = tintColor,
                tag = "tab_queue_button",
                onClick = onOpenQueue,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TurntablePillItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TurntableWavySlider(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    crossfadeZoneFraction: Float,
    isPlaying: Boolean,
    reducedMotion: Boolean,
    accent: Color,
    trackColor: Color,
    activeProgressColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val livePosMs by positionMsFlow.collectAsStateWithLifecycle()
    val safeDuration = durationMs.coerceAtLeast(1L)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(1) }

    val haptics = rememberPlayerHaptics()
    val liveFraction = (livePosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val fraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else livePosMs

    val wavePhase = if (isPlaying && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "turntable_wavy_progress")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "turntable_wavy_phase"
        )
        anim
    } else {
        0f
    }
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (isPlaying && !reducedMotion) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "turntable_wavy_amp"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        haptics.tick()
                        val f = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((f * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            haptics.tick()
                            isScrubbing = true
                            scrubFraction = (startOffset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            scrubFraction = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            haptics.tick()
                            onSeekTo((scrubFraction * safeDuration).toLong())
                            isScrubbing = false
                        },
                        onDragCancel = {
                            isScrubbing = false
                        }
                    )
                }
                .testTag("now_playing_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val cy = size.height / 2f
                val strokeW = if (isScrubbing) 4.5.dp.toPx() else 3.2.dp.toPx()
                val progressX = (size.width * fraction.coerceIn(0f, 1f)).coerceIn(0f, size.width)

                // Unplayed flat track
                drawLine(
                    color = trackColor,
                    start = Offset(progressX, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )

                if (crossfadeZoneFraction > 0.005f) {
                    val zoneW = size.width * crossfadeZoneFraction.coerceIn(0f, 0.3f)
                    drawLine(
                        color = accent.copy(alpha = 0.40f),
                        start = Offset((size.width - zoneW).coerceAtLeast(progressX), cy),
                        end = Offset(size.width, cy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }

                // Active wavy path up to progressX
                if (progressX > 1f) {
                    val amp = 3.2.dp.toPx() * waveAmplitudeFactor
                    val wavelengthPx = 22.dp.toPx().coerceAtLeast(12f)
                    val path = Path()
                    val stepPx = 4f
                    var x = 0f
                    path.moveTo(0f, cy + sin(wavePhase.toDouble()).toFloat() * amp)
                    while (x < progressX) {
                        x = (x + stepPx).coerceAtMost(progressX)
                        val theta = (x / wavelengthPx) * (2f * PI).toFloat() + wavePhase
                        val taper = ((progressX - x) / 10f).coerceIn(0f, 1f)
                        val y = cy + sin(theta.toDouble()).toFloat() * amp * taper
                        path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = activeProgressColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = activeProgressColor,
                        radius = if (isScrubbing) 6.dp.toPx() else 4.5.dp.toPx(),
                        center = Offset(progressX, cy)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTimeMs(displayPosMs),
                style = TabularTimerTextStyle,
                color = if (isScrubbing) Color.White else Color.White.copy(alpha = 0.64f)
            )
            Text(
                text = "-${formatTimeMs((safeDuration - displayPosMs).coerceAtLeast(0L))}",
                style = TabularTimerTextStyle,
                color = if (isScrubbing) Color.White else Color.White.copy(alpha = 0.64f)
            )
        }
    }
}
