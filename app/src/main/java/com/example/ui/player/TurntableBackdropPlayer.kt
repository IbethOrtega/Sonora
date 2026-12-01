package com.example.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.R
import com.example.model.CanvasArtwork
import com.example.model.Track
import com.example.ui.components.upgradeArtworkUrl
import com.example.ui.theme.CoverGradientSpec
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.computeDynamicCanvasColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val TURNTABLE_FRAME_COPY_WIDTH = 180
internal const val TURNTABLE_FRAME_COPY_HEIGHT = 320
internal const val TURNTABLE_FRAME_COPY_INTERVAL_MS = 250L

/**
 * Abstract handle around the low-resolution second ExoPlayer so tests can verify
 * creation/release behavior and max-video resolution cleanly on JVM/Robolectric and devices.
 */
interface TurntableBackdropPlayerHandle {
    fun attachTextureView(textureView: TextureView)
    fun detachTextureView(textureView: TextureView)
    fun setPlaying(shouldPlay: Boolean)
    fun setCallbacks(onReady: () -> Unit, onError: () -> Unit)
    fun updateMaxVideoSize(maxWidth: Int, maxHeight: Int) {}
    fun release()
}

internal object TurntableBackdropPlayerProvider {
    @Volatile
    var factoryForTest: ((Context, String) -> TurntableBackdropPlayerHandle)? = null

    @Volatile
    var lastRequestedMaxVideoSize: Pair<Int, Int>? = null

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        streamUrl: String,
        maxWidth: Int = 720,
        maxHeight: Int = 1280
    ): TurntableBackdropPlayerHandle {
        lastRequestedMaxVideoSize = maxWidth to maxHeight
        factoryForTest?.let {
            val handle = it(context, streamUrl)
            handle.updateMaxVideoSize(maxWidth, maxHeight)
            return handle
        }

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(maxWidth, maxHeight)
                .setForceLowestBitrate(false)
                .build()
        }
        val cacheFactory = CanvasCache.getCacheDataSourceFactory(context)
        val exoPlayer = ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                val item = MediaItem.fromUri(streamUrl)
                setMediaItems(listOf(item, item))
                prepare()
            }

        return object : TurntableBackdropPlayerHandle {
            private var listener: Player.Listener? = null
            private var currentMaxSize = maxWidth to maxHeight

            override fun attachTextureView(textureView: TextureView) {
                exoPlayer.setVideoTextureView(textureView)
            }

            override fun detachTextureView(textureView: TextureView) {
                runCatching { exoPlayer.clearVideoTextureView(textureView) }
            }

            override fun setPlaying(shouldPlay: Boolean) {
                exoPlayer.playWhenReady = shouldPlay
            }

            override fun updateMaxVideoSize(maxWidth: Int, maxHeight: Int) {
                val target = maxWidth to maxHeight
                lastRequestedMaxVideoSize = target
                if (currentMaxSize == target) return
                currentMaxSize = target
                trackSelector.parameters = trackSelector.buildUponParameters()
                    .setMaxVideoSize(maxWidth, maxHeight)
                    .build()
            }

            override fun setCallbacks(onReady: () -> Unit, onError: () -> Unit) {
                listener?.let { exoPlayer.removeListener(it) }
                val newListener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            onReady()
                        }
                    }

                    override fun onRenderedFirstFrame() {
                        onReady()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        onError()
                    }
                }
                listener = newListener
                exoPlayer.addListener(newListener)
            }

            override fun release() {
                listener?.let { runCatching { exoPlayer.removeListener(it) } }
                listener = null
                runCatching { exoPlayer.release() }
            }
        }
    }
}

internal object TurntableBackdropFrameCopier {
    @Volatile
    var captureOverrideForTest: ((TextureView?, Int, Int) -> Bitmap?)? = null

    fun capture(
        textureView: TextureView?,
        width: Int = TURNTABLE_FRAME_COPY_WIDTH,
        height: Int = TURNTABLE_FRAME_COPY_HEIGHT
    ): Bitmap? {
        captureOverrideForTest?.let { return it(textureView, width, height) }
        val tv = textureView ?: return null
        if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return null
        return runCatching { tv.getBitmap(width, height) }.getOrNull()
    }
}

internal object TurntableBackdropBlurDebugRegistry {
    @Volatile
    var lastStaticRenderEffect: RenderEffect? = null

    @Volatile
    var lastVideoRenderEffect: RenderEffect? = null

    fun reset() {
        lastStaticRenderEffect = null
        lastVideoRenderEffect = null
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun createTurntableBlurRenderEffect(blurPercent: Int, blurPx: Float): RenderEffect? {
    if (blurPercent.coerceIn(0, 100) <= 0 || blurPx < 0.5f) return null
    return RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
}

internal fun isLowPowerForAnimatedBackdrop(
    isPowerSaveMode: Boolean,
    batteryLevel: Int,
    batteryScale: Int
): Boolean {
    if (isPowerSaveMode) return true
    if (batteryLevel >= 0 && batteryScale > 0) {
        val pct = (batteryLevel.toFloat() / batteryScale.toFloat()) * 100f
        if (pct < 15f) return true
    }
    return false
}

internal fun shouldActivateBackdropVideo(
    animatedBackdropSetting: Boolean,
    animatedArtworkEnabled: Boolean,
    isLowPowerDisabled: Boolean,
    streamUrl: String?,
    hasUnmeteredOrMobileAllowed: Boolean,
    isPlayerActive: Boolean,
    isLifecycleStarted: Boolean,
    hasVideoError: Boolean
): Boolean {
    return animatedBackdropSetting &&
        animatedArtworkEnabled &&
        !isLowPowerDisabled &&
        !streamUrl.isNullOrBlank() &&
        hasUnmeteredOrMobileAllowed &&
        isPlayerActive &&
        isLifecycleStarted &&
        !hasVideoError
}

@Composable
internal fun rememberLowPowerBackdropDisabled(context: Context): Boolean {
    fun readLowPowerNow(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = pm?.isPowerSaveMode == true
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            ?: bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return isLowPowerForAnimatedBackdrop(
            isPowerSaveMode = powerSave,
            batteryLevel = level,
            batteryScale = scale
        )
    }

    var disabled by remember(context) { mutableStateOf(readLowPowerNow()) }

    DisposableEffect(context) {
        disabled = readLowPowerNow()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                disabled = readLowPowerNow()
            }
        }
        val filter = IntentFilter().apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    return disabled
}

private data class BackdropTrackKey(
    val videoId: String,
    val artworkUrl: String
)

/**
 * Full-screen adjustable-blur turntable backdrop with:
 * - Solid dark cover-palette base underneath so Home never shows through.
 * - Adjustable blur (`0%..100%`, radius = `value * 0.4 dp`; `0%` = sharp without RenderEffect; `100%` = 40 dp).
 * - Optional muted looping video backdrop capped at `720x1280` when blur <= 30% else `360x640`,
 *   released immediately on close, lyrics/queue, ON_STOP, or battery saver / <15% battery.
 * - Optional [playerBackdrop] (`LayerBackdrop`) attachment + 4 fps (`250 ms`) `180x320` frame copy drawn behind
 *   the 60 fps `TextureView` so player Liquid Glass refracts live animated backdrop colors cleanly.
 * - 25% darkening scrim + top/bottom readability gradients + 2% monochrome fine noise.
 */
@Composable
fun TurntableBackdropView(
    track: Track,
    canvasArtwork: CanvasArtwork?,
    coverGradient: CoverGradientSpec,
    animatedArtworkEnabled: Boolean,
    allowMobileData: Boolean,
    animatedBackdropEnabled: Boolean,
    blurPercent: Int = 20,
    isPlaying: Boolean,
    isPlayerActive: Boolean,
    reducedMotion: Boolean,
    playerBackdrop: LayerBackdrop? = null,
    isPreviewMode: Boolean = false,
    previewHasAnimatedCover: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clampedBlurPercent = blurPercent.coerceIn(0, 100)
    val isLowPowerDisabled = if (isPreviewMode) false else rememberLowPowerBackdropDisabled(context)

    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    if (!isPreviewMode) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> isLifecycleStarted = true
                    Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    var isOnUnmeteredNetwork by remember(context) {
        mutableStateOf(if (isPreviewMode) true else checkBackdropUnmetered(context))
    }
    if (!isPreviewMode) {
        DisposableEffect(context, allowMobileData) {
            if (allowMobileData) {
                isOnUnmeteredNetwork = true
                return@DisposableEffect onDispose {}
            }
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                isOnUnmeteredNetwork = true
                return@DisposableEffect onDispose {}
            }
            isOnUnmeteredNetwork = checkBackdropUnmetered(context)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isOnUnmeteredNetwork = checkBackdropUnmetered(context)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    isOnUnmeteredNetwork = isBackdropUnmeteredCaps(caps)
                }

                override fun onLost(network: Network) {
                    isOnUnmeteredNetwork = checkBackdropUnmetered(context)
                }
            }
            runCatching { cm.registerDefaultNetworkCallback(callback) }
            onDispose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    val matchedCanvas = remember(canvasArtwork, track.title, track.artist, track.album) {
        canvasArtwork?.takeIf { it.matches(track.title, track.artist, track.album) }
    }
    val backdropStreamUrl = remember(matchedCanvas) {
        matchedCanvas?.primaryStreamUrl(preferPortrait = true)
    }

    // Generate 2% fine noise tile once per composition to avoid color banding
    val noiseBrush = remember { createFineNoiseShaderBrush(tileSize = 128) }
    val backdropLayerMod = if (
        playerBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        Modifier.layerBackdrop(playerBackdrop)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(backdropLayerMod)
            .background(coverGradient.bottomColor)
            .clipToBounds()
            .testTag("turntable_backdrop")
    ) {
        // 600 ms crossfade between track backdrops
        Crossfade(
            targetState = BackdropTrackKey(track.videoId, track.artworkUrl),
            animationSpec = tween(durationMillis = if (reducedMotion) 120 else 600),
            label = "turntable_backdrop_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { key ->
            val isCurrentTrack = key.videoId == track.videoId
            var hasVideoError by remember(key.videoId, backdropStreamUrl) { mutableStateOf(false) }
            var capturedVideoFrame by remember(key.videoId, backdropStreamUrl) {
                mutableStateOf<ImageBitmap?>(null)
            }

            val canPlayBackdropVideo = !isPreviewMode &&
                isCurrentTrack &&
                shouldActivateBackdropVideo(
                    animatedBackdropSetting = animatedBackdropEnabled,
                    animatedArtworkEnabled = animatedArtworkEnabled,
                    isLowPowerDisabled = isLowPowerDisabled,
                    streamUrl = backdropStreamUrl,
                    hasUnmeteredOrMobileAllowed = allowMobileData || isOnUnmeteredNetwork,
                    isPlayerActive = isPlayerActive,
                    isLifecycleStarted = isLifecycleStarted,
                    hasVideoError = hasVideoError
                )

            LaunchedEffect(canPlayBackdropVideo) {
                if (!canPlayBackdropVideo) {
                    capturedVideoFrame = null
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Static artwork layer (with adjustable blur, or 0% sharp without RenderEffect)
                StaticBlurredArtworkLayer(
                    artworkUrl = key.artworkUrl,
                    blurPercent = clampedBlurPercent,
                    isPreviewMode = isPreviewMode,
                    previewHasAnimatedCover = previewHasAnimatedCover,
                    accentPreviewTint = coverGradient.activeStarTint,
                    modifier = Modifier.fillMaxSize()
                )

                // Low-res 4fps captured bitmap behind the 60fps TextureView for LayerBackdrop glass refraction
                val frameBmp = capturedVideoFrame
                if (canPlayBackdropVideo && frameBmp != null) {
                    CapturedVideoFrameLayer(
                        frameBitmap = frameBmp,
                        blurPercent = clampedBlurPercent,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // 60fps muted looping video backdrop when allowed & active
                if (canPlayBackdropVideo && !backdropStreamUrl.isNullOrBlank()) {
                    AnimatedBlurredVideoBackdropLayer(
                        streamUrl = backdropStreamUrl,
                        blurPercent = clampedBlurPercent,
                        isPlaying = isPlaying && !reducedMotion,
                        shouldCopyFrames = isPlaying && !reducedMotion && playerBackdrop != null,
                        onCapturedFrame = { bmp -> capturedVideoFrame = bmp },
                        onCaptureFailed = { capturedVideoFrame = null },
                        onError = { hasVideoError = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Light 25% black darkening + top & bottom readability gradients
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.44f),
                        0.24f to Color.Transparent,
                        0.55f to Color.Transparent,
                        0.78f to coverGradient.bottomColor.copy(alpha = 0.46f),
                        1.0f to coverGradient.bottomColor.copy(alpha = 0.86f)
                    )
                )
        )

        // Subtle 2% monochrome noise overlay to eliminate gradient banding
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(brush = noiseBrush)
        }
    }
}

@Composable
private fun StaticBlurredArtworkLayer(
    artworkUrl: String,
    blurPercent: Int,
    isPreviewMode: Boolean = false,
    previewHasAnimatedCover: Boolean = false,
    accentPreviewTint: Color = Color.Transparent,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val highResUrl = remember(artworkUrl) { upgradeArtworkUrl(artworkUrl) }
    val blurDp = turntableBackdropBlurDp(blurPercent)
    val blurPx = with(density) { blurDp.dp.toPx() }
    val scaleFactor = if (blurPercent > 0) 1.0f + (blurPercent / 100f) * 0.14f else 1.0f

    if (isPreviewMode) {
        val previewEffect = remember(blurPercent, blurPx) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                createTurntableBlurRenderEffect(blurPercent, blurPx)?.asComposeRenderEffect()
            } else null
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleFactor
                    scaleY = scaleFactor
                    renderEffect = previewEffect
                }
        ) {
            Image(
                painter = painterResource(R.drawable.img_album_fallback),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (previewHasAnimatedCover) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accentPreviewTint.copy(alpha = 0.36f),
                                    Color.Transparent,
                                    accentPreviewTint.copy(alpha = 0.24f)
                                )
                            )
                        )
                )
            }
        }
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val blurEffect = remember(blurPercent, blurPx) {
            createTurntableBlurRenderEffect(blurPercent, blurPx).also {
                TurntableBackdropBlurDebugRegistry.lastStaticRenderEffect = it
            }?.asComposeRenderEffect()
        }
        val imageRequest = remember(highResUrl, context) {
            if (highResUrl.isBlank()) null
            else ImageRequest.Builder(context)
                .data(highResUrl)
                .size(512, 512)
                .crossfade(false)
                .allowHardware(true)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            placeholder = painterResource(R.drawable.img_album_fallback),
            error = painterResource(R.drawable.img_album_fallback),
            fallback = painterResource(R.drawable.img_album_fallback),
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleFactor
                    scaleY = scaleFactor
                    renderEffect = blurEffect
                }
        )
    } else {
        if (blurPercent <= 0) {
            val imageRequest = remember(highResUrl, context) {
                if (highResUrl.isBlank()) null
                else ImageRequest.Builder(context)
                    .data(highResUrl)
                    .size(512, 512)
                    .crossfade(false)
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                placeholder = painterResource(R.drawable.img_album_fallback),
                error = painterResource(R.drawable.img_album_fallback),
                fallback = painterResource(R.drawable.img_album_fallback),
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize()
            )
        } else {
            // Pre-Android 12: downsample proportionally based on blurPercent and upscale with bilinear filtering
            val samplePx = (160 - (blurPercent / 100f) * 124f).roundToInt().coerceIn(36, 160)
            var upscaledBitmap by remember(highResUrl, samplePx) { mutableStateOf<ImageBitmap?>(null) }

            LaunchedEffect(highResUrl, samplePx, context) {
                if (highResUrl.isBlank()) {
                    upscaledBitmap = null
                    return@LaunchedEffect
                }
                upscaledBitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        val req = ImageRequest.Builder(context)
                            .data(highResUrl)
                            .size(samplePx, samplePx)
                            .allowHardware(false)
                            .build()
                        val result = context.imageLoader.execute(req) as? SuccessResult
                        val smallBmp = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                        val upscaled = Bitmap.createScaledBitmap(smallBmp, 384, 384, true)
                        upscaled.asImageBitmap()
                    }.getOrNull()
                }
            }

            val bmp = upscaledBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.img_album_fallback),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun CapturedVideoFrameLayer(
    frameBitmap: ImageBitmap,
    blurPercent: Int,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val blurDp = turntableBackdropBlurDp(blurPercent)
    val blurPx = with(density) { blurDp.dp.toPx() }
    val scaleFactor = if (blurPercent > 0) 1.0f + (blurPercent / 100f) * 0.14f else 1.0f
    val blurEffect = remember(blurPercent, blurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            createTurntableBlurRenderEffect(blurPercent, blurPx)?.asComposeRenderEffect()
        } else null
    }
    Image(
        bitmap = frameBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scaleFactor
                scaleY = scaleFactor
                renderEffect = blurEffect
            }
            .testTag("turntable_captured_backdrop_frame")
    )
}

@Composable
private fun AnimatedBlurredVideoBackdropLayer(
    streamUrl: String,
    blurPercent: Int,
    isPlaying: Boolean,
    shouldCopyFrames: Boolean,
    onCapturedFrame: (ImageBitmap) -> Unit,
    onCaptureFailed: () -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestOnError by rememberUpdatedState(onError)
    val latestOnCapturedFrame by rememberUpdatedState(onCapturedFrame)
    val latestOnCaptureFailed by rememberUpdatedState(onCaptureFailed)
    val blurDp = turntableBackdropBlurDp(blurPercent)
    val blurPx = with(density) { blurDp.dp.toPx() }
    val (maxW, maxH) = turntableBackdropMaxVideoSize(blurPercent)
    val scaleFactor = if (blurPercent > 0) 1.0f + (blurPercent / 100f) * 0.14f else 1.0f

    var isReady by remember(streamUrl) { mutableStateOf(false) }
    var textureViewRef by remember(streamUrl) { mutableStateOf<TextureView?>(null) }
    val videoAlpha by animateFloatAsState(
        targetValue = if (isReady) 1f else 0f,
        animationSpec = tween(durationMillis = 420),
        label = "turntable_backdrop_video_alpha"
    )

    val playerHandle = remember(context, streamUrl) {
        TurntableBackdropPlayerProvider.create(
            context = context,
            streamUrl = streamUrl,
            maxWidth = maxW,
            maxHeight = maxH
        )
    }

    LaunchedEffect(playerHandle, maxW, maxH) {
        TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize = maxW to maxH
        playerHandle.updateMaxVideoSize(maxW, maxH)
    }

    DisposableEffect(playerHandle) {
        playerHandle.setCallbacks(
            onReady = { isReady = true },
            onError = { latestOnError() }
        )
        onDispose {
            playerHandle.release()
        }
    }

    LaunchedEffect(playerHandle, isPlaying) {
        playerHandle.setPlaying(isPlaying)
    }

    // 4 fps (250 ms) 180x320 off-main-thread TextureView frame copy for LayerBackdrop Liquid Glass
    LaunchedEffect(textureViewRef, isReady, shouldCopyFrames) {
        val tv = textureViewRef ?: return@LaunchedEffect
        if (!isReady || !shouldCopyFrames) return@LaunchedEffect
        while (isActive) {
            val captured = withContext(Dispatchers.Default) {
                TurntableBackdropFrameCopier.capture(
                    textureView = tv,
                    width = TURNTABLE_FRAME_COPY_WIDTH,
                    height = TURNTABLE_FRAME_COPY_HEIGHT
                )?.asImageBitmap()
            }
            if (captured != null) {
                latestOnCapturedFrame(captured)
            } else {
                latestOnCaptureFailed()
            }
            delay(TURNTABLE_FRAME_COPY_INTERVAL_MS)
        }
    }

    AndroidView(
        factory = { ctx ->
            val tv = TextureView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleX = scaleFactor
                scaleY = scaleFactor
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val effect = createTurntableBlurRenderEffect(blurPercent, blurPx)
                    TurntableBackdropBlurDebugRegistry.lastVideoRenderEffect = effect
                    setRenderEffect(effect)
                } else {
                    alpha = if (blurPercent > 0) 0.72f else 1.0f
                }
            }
            textureViewRef = tv
            FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                clipChildren = true
                addView(tv)
                playerHandle.attachTextureView(tv)
            }
        },
        update = { container ->
            val tv = container.getChildAt(0) as? TextureView
            if (tv != null) {
                textureViewRef = tv
                tv.scaleX = scaleFactor
                tv.scaleY = scaleFactor
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val effect = createTurntableBlurRenderEffect(blurPercent, blurPx)
                    TurntableBackdropBlurDebugRegistry.lastVideoRenderEffect = effect
                    tv.setRenderEffect(effect)
                } else {
                    tv.alpha = if (blurPercent > 0) 0.72f else 1.0f
                }
                playerHandle.attachTextureView(tv)
            }
        },
        onRelease = { container ->
            val tv = container.getChildAt(0) as? TextureView
            if (tv != null) {
                playerHandle.detachTextureView(tv)
            }
            textureViewRef = null
        },
        modifier = modifier
            .fillMaxSize()
            .alpha(videoAlpha)
            .testTag("turntable_animated_backdrop_video")
    )
}

private fun createFineNoiseShaderBrush(tileSize: Int = 128): ShaderBrush {
    val bmp = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(tileSize * tileSize)
    var seed = 0x51A7F391
    for (i in pixels.indices) {
        // Deterministic fast xorshift32 monochrome grain (~2% max alpha = 5/255)
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        val lum = (seed and 0xFF)
        val alpha = ((seed ushr 8) and 0x05) // 0..5 (~2% alpha)
        pixels[i] = (alpha shl 24) or (lum shl 16) or (lum shl 8) or lum
    }
    bmp.setPixels(pixels, 0, tileSize, 0, 0, tileSize, tileSize)
    val shader = ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)
    return ShaderBrush(shader)
}

private fun checkBackdropUnmetered(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return isBackdropUnmeteredCaps(caps)
}

private fun isBackdropUnmeteredCaps(caps: NetworkCapabilities): Boolean {
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

@Preview(showBackground = true, widthDp = 390, heightDp = 640)
@Composable
private fun TurntableBackdropBlur0Preview() {
    SonoraTheme {
        val gradient = remember { computeDynamicCanvasColors(0xFF3E6C9C.toInt()) }
        TurntableBackdropView(
            track = Track(videoId = "b0", title = "Style", artist = "Taylor Swift"),
            canvasArtwork = null,
            coverGradient = gradient,
            animatedArtworkEnabled = false,
            allowMobileData = true,
            animatedBackdropEnabled = false,
            blurPercent = 0,
            isPlaying = true,
            isPlayerActive = true,
            reducedMotion = true,
            isPreviewMode = true
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 640)
@Composable
private fun TurntableBackdropBlur20Preview() {
    SonoraTheme {
        val gradient = remember { computeDynamicCanvasColors(0xFF3E6C9C.toInt()) }
        TurntableBackdropView(
            track = Track(videoId = "b20", title = "Style", artist = "Taylor Swift"),
            canvasArtwork = null,
            coverGradient = gradient,
            animatedArtworkEnabled = false,
            allowMobileData = true,
            animatedBackdropEnabled = false,
            blurPercent = 20,
            isPlaying = true,
            isPlayerActive = true,
            reducedMotion = true,
            isPreviewMode = true
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 640)
@Composable
private fun TurntableBackdropBlur100Preview() {
    SonoraTheme {
        val gradient = remember { computeDynamicCanvasColors(0xFF3E6C9C.toInt()) }
        TurntableBackdropView(
            track = Track(videoId = "b100", title = "Style", artist = "Taylor Swift"),
            canvasArtwork = null,
            coverGradient = gradient,
            animatedArtworkEnabled = false,
            allowMobileData = true,
            animatedBackdropEnabled = false,
            blurPercent = 100,
            isPlaying = true,
            isPlayerActive = true,
            reducedMotion = true,
            isPreviewMode = true
        )
    }
}
