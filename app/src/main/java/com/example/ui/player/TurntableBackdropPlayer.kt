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
import androidx.compose.ui.graphics.Paint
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Abstract handle around the low-resolution second ExoPlayer so tests can verify
 * creation/release behavior cleanly on JVM/Robolectric as well as real devices.
 */
interface TurntableBackdropPlayerHandle {
    fun attachTextureView(textureView: TextureView)
    fun detachTextureView(textureView: TextureView)
    fun setPlaying(shouldPlay: Boolean)
    fun setCallbacks(onReady: () -> Unit, onError: () -> Unit)
    fun release()
}

internal object TurntableBackdropPlayerProvider {
    @Volatile
    var factoryForTest: ((Context, String) -> TurntableBackdropPlayerHandle)? = null

    @OptIn(UnstableApi::class)
    fun create(context: Context, streamUrl: String): TurntableBackdropPlayerHandle {
        factoryForTest?.let { return it(context, streamUrl) }

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(360, 640)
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

            override fun attachTextureView(textureView: TextureView) {
                exoPlayer.setVideoTextureView(textureView)
            }

            override fun detachTextureView(textureView: TextureView) {
                runCatching { exoPlayer.clearVideoTextureView(textureView) }
            }

            override fun setPlaying(shouldPlay: Boolean) {
                exoPlayer.playWhenReady = shouldPlay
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
 * Full-screen blurred turntable backdrop with:
 * - Static blurred cover art (RenderEffect 50dp on Android 12+; 48px bilinear upscale on <12)
 * - Optional low-res muted looping video backdrop when animated artwork + "Fondo animado" are active,
 *   automatically disabled on battery saver / <15% battery and released when closing, opening lyrics/queue, or backgrounded.
 * - 45% darkening + NowPlayingPalette vertical gradient + 2% monochrome fine noise to prevent banding.
 * - 600 ms crossfade when changing tracks.
 */
@Composable
fun TurntableBackdropView(
    track: Track,
    canvasArtwork: CanvasArtwork?,
    coverGradient: CoverGradientSpec,
    animatedArtworkEnabled: Boolean,
    allowMobileData: Boolean,
    animatedBackdropEnabled: Boolean,
    isPlaying: Boolean,
    isPlayerActive: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isLowPowerDisabled = rememberLowPowerBackdropDisabled(context)

    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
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

    var isOnUnmeteredNetwork by remember(context) { mutableStateOf(checkBackdropUnmetered(context)) }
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

    val matchedCanvas = remember(canvasArtwork, track.title, track.artist, track.album) {
        canvasArtwork?.takeIf { it.matches(track.title, track.artist, track.album) }
    }
    val backdropStreamUrl = remember(matchedCanvas) {
        matchedCanvas?.primaryStreamUrl(preferPortrait = true)
    }

    // Generate 2% fine noise tile once per composition to avoid color banding
    val noiseBrush = remember { createFineNoiseShaderBrush(tileSize = 128) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(coverGradient.bottomColor)
            .clipToBounds()
            .testTag("turntable_backdrop")
    ) {
        // 600 ms crossfade between track backdrops (Requirement 2c)
        Crossfade(
            targetState = BackdropTrackKey(track.videoId, track.artworkUrl),
            animationSpec = tween(durationMillis = if (reducedMotion) 120 else 600),
            label = "turntable_backdrop_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { key ->
            val isCurrentTrack = key.videoId == track.videoId
            var hasVideoError by remember(key.videoId, backdropStreamUrl) { mutableStateOf(false) }

            val canPlayBackdropVideo = isCurrentTrack && shouldActivateBackdropVideo(
                animatedBackdropSetting = animatedBackdropEnabled,
                animatedArtworkEnabled = animatedArtworkEnabled,
                isLowPowerDisabled = isLowPowerDisabled,
                streamUrl = backdropStreamUrl,
                hasUnmeteredOrMobileAllowed = allowMobileData || isOnUnmeteredNetwork,
                isPlayerActive = isPlayerActive,
                isLifecycleStarted = isLifecycleStarted,
                hasVideoError = hasVideoError
            )

            Box(modifier = Modifier.fillMaxSize()) {
                // Static blurred artwork fallback/base (Requirement 2a)
                StaticBlurredArtworkLayer(
                    artworkUrl = key.artworkUrl,
                    modifier = Modifier.fillMaxSize()
                )

                // Low-res muted video backdrop when allowed & active (Requirement 2b & 5)
                if (canPlayBackdropVideo && !backdropStreamUrl.isNullOrBlank()) {
                    AnimatedBlurredVideoBackdropLayer(
                        streamUrl = backdropStreamUrl,
                        isPlaying = isPlaying && !reducedMotion,
                        onError = { hasVideoError = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // 45% darkening scrim + vertical gradient using NowPlayingPalette (CoverGradientSpec)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .background(
                    Brush.verticalGradient(
                        0.0f to coverGradient.topColor.copy(alpha = 0.42f),
                        0.48f to coverGradient.midColor.copy(alpha = 0.56f),
                        1.0f to coverGradient.bottomColor.copy(alpha = 0.88f)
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val highResUrl = remember(artworkUrl) { upgradeArtworkUrl(artworkUrl) }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val blurPx = with(density) { 50.dp.toPx() }
        val blurEffect = remember(blurPx) {
            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR).asComposeRenderEffect()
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
                    scaleX = 1.14f
                    scaleY = 1.14f
                    renderEffect = blurEffect
                }
        )
    } else {
        // Pre-Android 12: downsample to 48px once per song and upscale with bilinear filtering
        var upscaledBitmap by remember(highResUrl) { mutableStateOf<ImageBitmap?>(null) }

        LaunchedEffect(highResUrl, context) {
            if (highResUrl.isBlank()) {
                upscaledBitmap = null
                return@LaunchedEffect
            }
            upscaledBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(highResUrl)
                        .size(48, 48)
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
                        scaleX = 1.08f
                        scaleY = 1.08f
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

@Composable
private fun AnimatedBlurredVideoBackdropLayer(
    streamUrl: String,
    isPlaying: Boolean,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestOnError by rememberUpdatedState(onError)
    val blurPx = with(density) { 50.dp.toPx() }

    var isReady by remember(streamUrl) { mutableStateOf(false) }
    val videoAlpha by animateFloatAsState(
        targetValue = if (isReady) 1f else 0f,
        animationSpec = tween(durationMillis = 420),
        label = "turntable_backdrop_video_alpha"
    )

    val playerHandle = remember(context, streamUrl) {
        TurntableBackdropPlayerProvider.create(context, streamUrl)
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

    AndroidView(
        factory = { ctx ->
            val tv = TextureView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleX = 1.14f
                scaleY = 1.14f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRenderEffect(
                        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
                    )
                } else {
                    // Low-res pre-Android 12 visual softening without per-frame CPU bitmap work
                    alpha = 0.65f
                }
            }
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    tv.setRenderEffect(
                        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
                    )
                }
                playerHandle.attachTextureView(tv)
            }
        },
        onRelease = { container ->
            val tv = container.getChildAt(0) as? TextureView
            if (tv != null) {
                playerHandle.detachTextureView(tv)
            }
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
