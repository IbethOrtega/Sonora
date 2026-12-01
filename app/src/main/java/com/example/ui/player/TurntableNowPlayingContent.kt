package com.example.ui.player

import android.graphics.drawable.BitmapDrawable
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.model.CanvasArtwork
import com.example.model.PlaybackOrigin
import com.example.model.RepeatMode as SonoraRepeatMode
import com.example.model.SonoraSettings
import com.example.model.Track
import com.example.player.DjLiveState
import com.example.player.PlaybackUiState
import com.example.ui.components.formatTimeMs
import com.example.ui.components.sonoraPlayerLiquidGlassSurface
import com.example.ui.components.upgradeArtworkUrl
import com.example.ui.theme.CoverGradientSpec
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.TabularTimerTextStyle
import com.example.ui.theme.computeDynamicCanvasColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

@Immutable
internal data class TurntableCoverPalette(
    val dominantColor: Color,
    val vibrantColor: Color,
    val isLightCover: Boolean
)

@Composable
private fun rememberTurntableCoverPalette(
    artworkUrl: String,
    coverGradient: CoverGradientSpec,
    isPreviewMode: Boolean = false
): TurntableCoverPalette {
    val context = LocalContext.current
    val fallbackDominant = coverGradient.midColor
    val fallbackVibrant = ensureVibrantVisibleColor(coverGradient.activeStarTint)

    var extractedDominant by remember(artworkUrl) { mutableStateOf<Color?>(null) }
    var extractedVibrant by remember(artworkUrl) { mutableStateOf<Color?>(null) }
    var extractedIsLight by remember(artworkUrl) { mutableStateOf(false) }

    if (!isPreviewMode) {
        LaunchedEffect(artworkUrl, context) {
            if (artworkUrl.isBlank()) {
                extractedDominant = null
                extractedVibrant = null
                extractedIsLight = false
                return@LaunchedEffect
            }
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(upgradeArtworkUrl(artworkUrl))
                        .size(64, 64)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(req) as? SuccessResult
                    val bmp = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                    val palette = Palette.from(bmp).maximumColorCount(12).generate()
                    val domRgb = palette.dominantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                    val vibRgb = palette.vibrantSwatch?.rgb
                        ?: palette.lightVibrantSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                        ?: domRgb
                    val lum = domRgb?.let { ColorUtils.calculateLuminance(it) } ?: 0.2
                    Triple(
                        domRgb?.let { Color(it) },
                        vibRgb?.let { ensureVibrantVisibleColor(Color(it)) },
                        lum > 0.46
                    )
                }.getOrNull()
            }
            extractedDominant = parsed?.first
            extractedVibrant = parsed?.second
            extractedIsLight = parsed?.third ?: false
        }
    }

    val dominantAnim by animateColorAsState(
        targetValue = extractedDominant ?: fallbackDominant,
        animationSpec = tween(420),
        label = "turntable_cover_dom"
    )
    val vibrantAnim by animateColorAsState(
        targetValue = extractedVibrant ?: fallbackVibrant,
        animationSpec = tween(420),
        label = "turntable_cover_vib"
    )

    return TurntableCoverPalette(
        dominantColor = dominantAnim,
        vibrantColor = vibrantAnim,
        isLightCover = extractedIsLight
    )
}

private fun ensureVibrantVisibleColor(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtLeast(0.45f)
    hsl[2] = hsl[2].coerceIn(0.52f, 0.76f)
    return Color(ColorUtils.HSLToColor(hsl))
}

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
    onOpenAudioOutput: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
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
    modifier: Modifier = Modifier,
    isPreviewMode: Boolean = false,
    previewHasAnimatedCover: Boolean = false
) {
    val accent = LocalSonoraAccent.current
    val haptics = rememberPlayerHaptics()
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val livePosMs by positionMsFlow.collectAsStateWithLifecycle()
    val liveFraction = (livePosMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = if (playbackState.isBuffering) {
        (liveFraction + 0.12f).coerceAtMost(1f)
    } else {
        0f
    }

    // Dedicated LayerBackdrop owned by the Tocadiscos player (never LocalSonoraBackdrop)
    val playerBackdrop = rememberLayerBackdrop {
        drawRect(coverGradient.bottomColor)
        drawContent()
    }
    val coverPalette = rememberTurntableCoverPalette(
        artworkUrl = track.artworkUrl,
        coverGradient = coverGradient,
        isPreviewMode = isPreviewMode
    )
    val glassEnabled = turntableSettings.liquidGlassInPlayerEnabled

    val adaptiveArtistColor = remember(coverGradient.artistTint) {
        lerp(Color(0xFFB6B8C2), coverGradient.artistTint, 0.45f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("turntable_now_playing_screen")
    ) {
        val isCompactHeight = maxHeight < 580.dp
        val outerVerticalPad = if (isCompactHeight) 4.dp else 8.dp
        val topButtonSize = if (isCompactHeight) 36.dp else 40.dp
        val lowerSpacing = if (isCompactHeight) 6.dp else 12.dp
        val auxButtonSize = if (isCompactHeight) 36.dp else 42.dp
        val skipButtonSize = if (isCompactHeight) 44.dp else 52.dp
        val playButtonSize = if (isCompactHeight) 56.dp else 72.dp

        // Full-bleed adjustable-blur backdrop captured directly into playerBackdrop
        TurntableBackdropView(
            track = track,
            canvasArtwork = canvasArtwork,
            coverGradient = coverGradient,
            animatedArtworkEnabled = settings.animatedArtworkEnabled,
            allowMobileData = settings.animatedArtworkMobileData,
            animatedBackdropEnabled = turntableSettings.animatedBackdropEnabled,
            blurPercent = turntableSettings.backdropBlurPercent,
            isPlaying = playbackState.isPlaying,
            isPlayerActive = isPlayerActive,
            reducedMotion = reducedMotion,
            playerBackdrop = playerBackdrop,
            isPreviewMode = isPreviewMode,
            previewHasAnimatedCover = previewHasAnimatedCover,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = outerVerticalPad),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Top bar: collapse glass circle | "Reproduciendo desde [origen]" + album | 3-dots glass circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dismissDragModifier)
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TurntableGlassCircleButton(
                    size = topButtonSize,
                    playerBackdrop = playerBackdrop,
                    coverPalette = coverPalette,
                    glassEnabled = glassEnabled,
                    onClick = {
                        haptics.tick()
                        onCollapse()
                    },
                    modifier = Modifier.testTag("now_playing_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimizar reproductor",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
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

                TurntableGlassCircleButton(
                    size = topButtonSize,
                    playerBackdrop = playerBackdrop,
                    coverPalette = coverPalette,
                    glassEnabled = glassEnabled,
                    onClick = {
                        haptics.tick()
                        onOpenOptions()
                    },
                    modifier = Modifier.testTag("now_playing_top_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Más opciones",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // 2. Center full-cover disc + rotating subtle grooves/sheen + outer progress ring + tonearm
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
                isPreviewMode = isPreviewMode,
                previewHasAnimatedCover = previewHasAnimatedCover,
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

            // 3. Lower section: bold title + heart, adaptive artist, slider, 5-button glass transport, 4-segment bottom pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dismissDragModifier),
                verticalArrangement = Arrangement.spacedBy(lowerSpacing)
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
                        playerBackdrop = playerBackdrop,
                        coverPalette = coverPalette,
                        glassEnabled = glassEnabled,
                        onToggleLike = {
                            haptics.confirm()
                            onToggleLike()
                        }
                    )
                }

                // Progress bar without right-end cyan crossfade blob: vibrant fill + 30% white track + 40% white buffer
                val unplayedTrackColor = Color.White.copy(alpha = 0.30f)
                val bufferTrackColor = Color.White.copy(alpha = 0.40f)
                if (turntableSettings.wavyProgressBarEnabled) {
                    TurntableWavySlider(
                        positionMsFlow = positionMsFlow,
                        durationMs = duration,
                        isPlaying = playbackState.isPlaying && isPlayerActive,
                        reducedMotion = reducedMotion,
                        trackColor = unplayedTrackColor,
                        bufferColor = bufferTrackColor,
                        bufferedFraction = bufferedFraction,
                        activeProgressColor = coverPalette.vibrantColor,
                        onSeekTo = onSeekTo
                    )
                } else {
                    ThinSlider(
                        positionMsFlow = positionMsFlow,
                        durationMs = duration,
                        crossfadeZoneFraction = 0f,
                        codecBadgeText = "",
                        isPlaying = playbackState.isPlaying,
                        hasActiveAudioFx = false,
                        accent = accent,
                        onOpenAudioSheet = onOpenAudioSheet,
                        onSeekTo = onSeekTo,
                        trackColor = unplayedTrackColor,
                        activeProgressColor = coverPalette.vibrantColor,
                        bufferedFraction = bufferedFraction,
                        bufferColor = bufferTrackColor
                    )
                }

                TurntableGlassTransportRow(
                    shuffleEnabled = playbackState.shuffleEnabled,
                    repeatMode = playbackState.repeatMode,
                    isPlaying = playbackState.isPlaying,
                    isBuffering = playbackState.isBuffering,
                    playerBackdrop = playerBackdrop,
                    coverPalette = coverPalette,
                    glassEnabled = glassEnabled,
                    auxButtonSize = auxButtonSize,
                    skipButtonSize = skipButtonSize,
                    playButtonSize = playButtonSize,
                    onToggleShuffle = {
                        haptics.tick()
                        onToggleShuffle()
                    },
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
                    },
                    onCycleRepeat = {
                        haptics.tick()
                        onCycleRepeat()
                    }
                )

                TurntableBottomGlassPill(
                    playerBackdrop = playerBackdrop,
                    coverPalette = coverPalette,
                    glassEnabled = glassEnabled,
                    tintColor = lerp(Color.White.copy(alpha = 0.92f), coverGradient.bottomIconTint, 0.25f),
                    onOpenLyrics = {
                        haptics.tick()
                        onOpenLyrics()
                    },
                    onAddToPlaylist = {
                        haptics.confirm()
                        onAddToPlaylist()
                    },
                    onOpenAudioOutput = {
                        haptics.tick()
                        onOpenAudioOutput()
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
private fun TurntableGlassCircleButton(
    size: Dp,
    playerBackdrop: LayerBackdrop?,
    coverPalette: TurntableCoverPalette,
    glassEnabled: Boolean,
    isActiveToggle: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "turntable_glass_press_scale"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(pressScale)
            .size(size)
            .sonoraPlayerLiquidGlassSurface(
                playerBackdrop = playerBackdrop,
                shape = CircleShape,
                dominantColor = coverPalette.dominantColor,
                vibrantColor = coverPalette.vibrantColor,
                isLightCover = coverPalette.isLightCover,
                isPressed = isPressed,
                isActiveToggle = isActiveToggle,
                enabled = glassEnabled,
                blurRadius = 10.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun TurntableHeartGlassButton(
    isLiked: Boolean,
    playerBackdrop: LayerBackdrop?,
    coverPalette: TurntableCoverPalette,
    glassEnabled: Boolean,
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
        targetValue = if (isLiked) coverPalette.vibrantColor else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(220),
        label = "turntable_heart_tint"
    )

    TurntableGlassCircleButton(
        size = 42.dp,
        playerBackdrop = playerBackdrop,
        coverPalette = coverPalette,
        glassEnabled = glassEnabled,
        isActiveToggle = isLiked,
        onClick = onToggleLike,
        modifier = Modifier.testTag("now_playing_like_button")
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

@Composable
private fun TurntableGlassTransportRow(
    shuffleEnabled: Boolean,
    repeatMode: SonoraRepeatMode,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playerBackdrop: LayerBackdrop?,
    coverPalette: TurntableCoverPalette,
    glassEnabled: Boolean,
    auxButtonSize: Dp = 42.dp,
    skipButtonSize: Dp = 52.dp,
    playButtonSize: Dp = 72.dp,
    onToggleShuffle: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val repeatActive = repeatMode != SonoraRepeatMode.OFF
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shuffle (left small glass circle)
        TurntableGlassCircleButton(
            size = auxButtonSize,
            playerBackdrop = playerBackdrop,
            coverPalette = coverPalette,
            glassEnabled = glassEnabled,
            isActiveToggle = shuffleEnabled,
            onClick = onToggleShuffle,
            modifier = Modifier.testTag("now_playing_shuffle_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = if (shuffleEnabled) "Aleatorio activado" else "Activar aleatorio",
                tint = if (shuffleEnabled) coverPalette.vibrantColor else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp)
            )
        }

        // Previous
        TurntableGlassCircleButton(
            size = skipButtonSize,
            playerBackdrop = playerBackdrop,
            coverPalette = coverPalette,
            glassEnabled = glassEnabled,
            onClick = onSkipPrevious,
            modifier = Modifier.testTag("now_playing_prev_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Anterior",
                tint = Color.White,
                modifier = Modifier.size(29.dp)
            )
        }

        // Play / Pause (72 dp central glass circle on normal viewports)
        TurntableGlassCircleButton(
            size = playButtonSize,
            playerBackdrop = playerBackdrop,
            coverPalette = coverPalette,
            glassEnabled = glassEnabled,
            onClick = onTogglePlayPause,
            modifier = Modifier.testTag("now_playing_play_pause_button")
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        // Next
        TurntableGlassCircleButton(
            size = skipButtonSize,
            playerBackdrop = playerBackdrop,
            coverPalette = coverPalette,
            glassEnabled = glassEnabled,
            onClick = onSkipNext,
            modifier = Modifier.testTag("now_playing_next_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Siguiente",
                tint = Color.White,
                modifier = Modifier.size(29.dp)
            )
        }

        // Repeat (right small glass circle)
        TurntableGlassCircleButton(
            size = auxButtonSize,
            playerBackdrop = playerBackdrop,
            coverPalette = coverPalette,
            glassEnabled = glassEnabled,
            isActiveToggle = repeatActive,
            onClick = onCycleRepeat,
            modifier = Modifier.testTag("now_playing_repeat_button")
        ) {
            Icon(
                imageVector = if (repeatMode == SonoraRepeatMode.ONE) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                },
                contentDescription = when (repeatMode) {
                    SonoraRepeatMode.OFF -> "Repetir desactivado"
                    SonoraRepeatMode.ALL -> "Repetir todo"
                    SonoraRepeatMode.ONE -> "Repetir canción"
                },
                tint = if (repeatActive) coverPalette.vibrantColor else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TurntableBottomGlassPill(
    playerBackdrop: LayerBackdrop?,
    coverPalette: TurntableCoverPalette,
    glassEnabled: Boolean,
    tintColor: Color,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenAudioOutput: () -> Unit,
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
                .fillMaxWidth()
                .sonoraPlayerLiquidGlassSurface(
                    playerBackdrop = playerBackdrop,
                    shape = RoundedCornerShape(50),
                    dominantColor = coverPalette.dominantColor,
                    vibrantColor = coverPalette.vibrantColor,
                    isLightCover = coverPalette.isLightCover,
                    enabled = glassEnabled,
                    blurRadius = 10.dp
                )
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("turntable_bottom_pill"),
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
            TurntablePillDivider()
            TurntablePillItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Playlist",
                tint = tintColor,
                tag = "turntable_add_to_playlist_button",
                onClick = onAddToPlaylist,
                modifier = Modifier.weight(1f)
            )
            TurntablePillDivider()
            TurntablePillItem(
                icon = Icons.Rounded.Headphones,
                label = "Salida de audio",
                tint = tintColor,
                tag = "np_audio_output_button",
                onClick = onOpenAudioOutput,
                modifier = Modifier.weight(1f)
            )
            TurntablePillDivider()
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
private fun TurntablePillDivider() {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(24.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "turntable_pill_item_scale"
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(pressScale)
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                lineHeight = 13.sp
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
    isPlaying: Boolean,
    reducedMotion: Boolean,
    trackColor: Color,
    bufferColor: Color,
    bufferedFraction: Float,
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

                // Unplayed track (30% white)
                drawLine(
                    color = trackColor,
                    start = Offset(progressX, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )

                // Buffer lead segment (40% white)
                val bufferX = (size.width * bufferedFraction.coerceIn(0f, 1f)).coerceIn(progressX, size.width)
                if (bufferX > progressX + 2f) {
                    drawLine(
                        color = bufferColor,
                        start = Offset(progressX, cy),
                        end = Offset(bufferX, cy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }

                // Active wavy path up to progressX (vibrant cover color)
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

@Composable
private fun TurntableFullPreviewHelper(
    blurPercent: Int,
    hasAnimatedCover: Boolean
) {
    SonoraTheme {
        val sampleTrack = Track(
            videoId = "prev_$blurPercent",
            title = "Style (Taylor's Version)",
            artist = "Taylor Swift",
            album = "1989 (Taylor's Version)",
            durationMs = 231_000L
        )
        val pos = remember { MutableStateFlow(156_000L) }
        val gradient = remember { computeDynamicCanvasColors(0xFF3E6C9C.toInt()) }
        TurntableNowPlayingContent(
            track = sampleTrack,
            playbackState = PlaybackUiState(
                currentTrack = sampleTrack,
                isPlaying = true,
                shuffleEnabled = true,
                repeatMode = SonoraRepeatMode.ALL,
                durationMs = 231_000L,
                playbackOrigin = PlaybackOrigin(label = "1989 (Taylor's Version)")
            ),
            positionMsFlow = pos,
            settings = SonoraSettings(animatedArtworkEnabled = hasAnimatedCover),
            turntableSettings = TurntableSettingsState(
                playerStyle = PlayerStylePreference.TURNTABLE,
                animatedBackdropEnabled = hasAnimatedCover,
                backdropBlurPercent = blurPercent
            ),
            djLiveState = DjLiveState(),
            isLiked = true,
            isPlayerActive = true,
            canvasArtwork = null,
            coverGradient = gradient,
            motionDirection = PlayerMotionDirection.NEXT,
            reducedMotion = true,
            dismissDragModifier = Modifier,
            onCollapse = {},
            onNavigateToOrigin = {},
            onOpenAlbum = {},
            onOpenArtist = {},
            onToggleLike = {},
            onOpenOptions = {},
            onOpenAudioSheet = {},
            onSeekTo = {},
            onSkipPrevious = {},
            onTogglePlayPause = {},
            onSkipNext = {},
            onOpenLyrics = {},
            onAddToPlaylist = {},
            onOpenQueue = {},
            onOpenVoiceDj = {},
            onSwitchDjVibe = {},
            onStopDjLive = {},
            onRetry = {},
            onActiveVideoStateChanged = {},
            isPreviewMode = true,
            previewHasAnimatedCover = hasAnimatedCover
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TurntableFullStaticBlur0Preview() {
    TurntableFullPreviewHelper(blurPercent = 0, hasAnimatedCover = false)
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TurntableFullStaticBlur20Preview() {
    TurntableFullPreviewHelper(blurPercent = 20, hasAnimatedCover = false)
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TurntableFullAnimatedBlur20Preview() {
    TurntableFullPreviewHelper(blurPercent = 20, hasAnimatedCover = true)
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TurntableFullAnimatedBlur100Preview() {
    TurntableFullPreviewHelper(blurPercent = 100, hasAnimatedCover = true)
}
