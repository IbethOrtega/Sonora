package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Base64
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.example.data.network.CanvasRepository
import com.example.model.CanvasArtwork
import com.example.model.CanvasSource
import com.example.model.CanvasVariant
import com.example.model.PlaybackOrigin
import com.example.model.RepeatMode
import com.example.model.SonoraSettings
import com.example.model.Track
import com.example.player.DjLiveState
import com.example.player.PlaybackUiState
import com.example.ui.components.PlayerLiquidGlassDebugRegistry
import com.example.ui.components.ProvideSonoraBackdrop
import com.example.ui.components.rememberSonoraLayerBackdrop
import com.example.ui.player.NowPlayingScreen
import com.example.ui.player.PlayerMotionDirection
import com.example.ui.player.PlayerStylePreference
import com.example.ui.player.TurntableBackdropFrameCopier
import com.example.ui.player.TurntableBackdropPlayerHandle
import com.example.ui.player.TurntableBackdropPlayerProvider
import com.example.ui.player.TurntableBackdropView
import com.example.ui.player.TurntableNowPlayingContent
import com.example.ui.player.TurntablePreferencesStore
import com.example.ui.player.TurntableSettingsState
import com.example.ui.player.createTurntableBlurRenderEffect
import com.example.ui.player.isLowPowerForAnimatedBackdrop
import com.example.ui.player.shouldActivateBackdropVideo
import com.example.ui.player.turntableBackdropBlurDp
import com.example.ui.player.turntableBackdropMaxVideoSize
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.computeDynamicCanvasColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TurntablePlayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private val createdCount = AtomicInteger(0)
    private val releasedCount = AtomicInteger(0)
    private var attachedTextureViews = mutableListOf<TextureView>()

    private val sampleTrack = Track(
        videoId = "tt_track_01",
        title = "Style (Taylor's Version)",
        artist = "Taylor Swift",
        album = "1989 (Taylor's Version)",
        durationMs = 231_000L
    )

    private val sampleCanvas = CanvasArtwork(
        videoUrl = "https://mvod.itunes.apple.com/1989tv_sq.m3u8",
        portraitUrl = "https://mvod.itunes.apple.com/1989tv_tall.m3u8",
        matchedTitle = "Style (Taylor's Version)",
        matchedArtist = "Taylor Swift",
        album = "1989 (Taylor's Version)",
        source = CanvasSource.APPLE,
        variant = CanvasVariant.APPLE_VERTICAL
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CanvasRepository.clearCache()
        TurntablePreferencesStore.resetForTest(context)
        PlayerLiquidGlassDebugRegistry.reset()
        com.example.ui.player.TurntableBackdropBlurDebugRegistry.reset()
        TurntableBackdropFrameCopier.captureOverrideForTest = null
        TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize = null
        createdCount.set(0)
        releasedCount.set(0)
        attachedTextureViews.clear()

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(false)

        TurntableBackdropPlayerProvider.factoryForTest = { _, _ ->
            createdCount.incrementAndGet()
            object : TurntableBackdropPlayerHandle {
                private var released = false
                override fun attachTextureView(textureView: TextureView) {
                    if (!attachedTextureViews.contains(textureView)) {
                        attachedTextureViews.add(textureView)
                    }
                }
                override fun detachTextureView(textureView: TextureView) = Unit
                override fun setPlaying(shouldPlay: Boolean) = Unit
                override fun setCallbacks(onReady: () -> Unit, onError: () -> Unit) {
                    onReady()
                }
                override fun release() {
                    if (!released) {
                        released = true
                        releasedCount.incrementAndGet()
                    }
                }
            }
        }
    }

    @After
    fun tearDown() {
        TurntableBackdropPlayerProvider.factoryForTest = null
        TurntableBackdropFrameCopier.captureOverrideForTest = null
        TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize = null
        com.example.ui.player.TurntableBackdropBlurDebugRegistry.reset()
        PlayerLiquidGlassDebugRegistry.reset()
        TurntablePreferencesStore.resetForTest(context)
        CanvasRepository.clearCache()
        CanvasRepository.nowMillisProvider = { System.currentTimeMillis() }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(false)
    }

    private fun makeJwt(headerJson: String, payloadJson: String): String {
        val h = Base64.encodeToString(headerJson.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val p = Base64.encodeToString(payloadJson.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "$h.$p.sig123456"
    }

    private fun configureMockCanvasRepository() {
        val fakeNowMs = 1_760_000_000_000L
        val nowSec = fakeNowMs / 1000L
        CanvasRepository.nowMillisProvider = { fakeNowMs }
        CanvasRepository.defaultCountryProvider = { "MX" }
        val validToken = makeJwt(
            headerJson = """{"alg":"ES256","kid":"WebPlayKid"}""",
            payloadJson = """{"exp":${nowSec + 3600},"scope":"AMPWebPlay"}"""
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val (code, body, ct) = when {
                    url == "https://music.apple.com/us/browse" ->
                        Triple(200, """<script src="/assets/index-test.js"></script>""", "text/html")
                    url == "https://music.apple.com/assets/index-test.js" ->
                        Triple(200, """const t="$validToken";""", "application/javascript")
                    url.startsWith("https://amp-api.music.apple.com/v1/catalog/mx/search") ->
                        Triple(
                            200,
                            """{"results":{"songs":{"data":[{"id":"1708308989","attributes":{"name":"Style (Taylor's Version)","artistName":"Taylor Swift","albumName":"1989 (Taylor's Version)","url":"https://music.apple.com/mx/album/1989/1708308980"},"relationships":{"albums":{"data":[{"id":"1708308980","type":"albums"}]}}}]}}}""",
                            "application/json"
                        )
                    url.startsWith("https://amp-api.music.apple.com/v1/catalog/mx/albums/1708308980") ->
                        Triple(
                            200,
                            """{"data":[{"id":"1708308980","attributes":{"name":"1989 (Taylor's Version)","isCompilation":false,"editorialVideo":{"motionDetailTall":{"video":"https://mvod.itunes.apple.com/1989tv_tall.m3u8"},"motionDetailSquare":{"video":"https://mvod.itunes.apple.com/1989tv_sq.m3u8"}}}}]}""",
                            "application/json"
                        )
                    else -> Triple(404, "{}", "application/json")
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody(ct.toMediaType()))
                    .build()
            })
            .build()
        CanvasRepository.configure(client)
        runBlocking {
            CanvasRepository.fetchCanvas(
                videoId = sampleTrack.videoId,
                title = sampleTrack.title,
                artist = sampleTrack.artist,
                album = sampleTrack.album,
                context = context
            )
        }
    }

    @Test
    fun `turntable preferences default to Tocadiscos 20 percent blur and player liquid glass enabled`() {
        val defaults = TurntablePreferencesStore.current(context)
        assertEquals(PlayerStylePreference.TURNTABLE, defaults.playerStyle)
        assertTrue(defaults.animatedBackdropEnabled)
        assertTrue(defaults.spinVinylOnPlay)
        assertTrue(defaults.showTonearm)
        assertFalse(defaults.wavyProgressBarEnabled)
        assertEquals(20, defaults.backdropBlurPercent)
        assertTrue(defaults.liquidGlassInPlayerEnabled)

        assertEquals(0f, turntableBackdropBlurDp(0), 0.01f)
        assertEquals(8f, turntableBackdropBlurDp(20), 0.01f)
        assertEquals(40f, turntableBackdropBlurDp(100), 0.01f)

        assertEquals(720 to 1280, turntableBackdropMaxVideoSize(0))
        assertEquals(720 to 1280, turntableBackdropMaxVideoSize(20))
        assertEquals(720 to 1280, turntableBackdropMaxVideoSize(30))
        assertEquals(360 to 640, turntableBackdropMaxVideoSize(31))
        assertEquals(360 to 640, turntableBackdropMaxVideoSize(100))

        TurntablePreferencesStore.setPlayerStyle(context, PlayerStylePreference.FULLSCREEN)
        TurntablePreferencesStore.setAnimatedBackdropEnabled(context, false)
        TurntablePreferencesStore.setWavyProgressBarEnabled(context, true)
        TurntablePreferencesStore.setBackdropBlurPercent(context, 45)
        TurntablePreferencesStore.setLiquidGlassInPlayerEnabled(context, false)

        val updated = TurntablePreferencesStore.current(context)
        assertEquals(PlayerStylePreference.FULLSCREEN, updated.playerStyle)
        assertFalse(updated.animatedBackdropEnabled)
        assertTrue(updated.wavyProgressBarEnabled)
        assertEquals(45, updated.backdropBlurPercent)
        assertFalse(updated.liquidGlassInPlayerEnabled)
    }

    @Test
    fun `zero percent blur applies no RenderEffect and selects 720x1280 video cap`() {
        assertNull(createTurntableBlurRenderEffect(blurPercent = 0, blurPx = 0f))
        assertNotNull(createTurntableBlurRenderEffect(blurPercent = 20, blurPx = 24f))
        assertNotNull(createTurntableBlurRenderEffect(blurPercent = 100, blurPx = 120f))

        var blurPercent by mutableIntStateOf(0)
        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())

        composeTestRule.setContent {
            SonoraTheme {
                TurntableBackdropView(
                    track = sampleTrack,
                    canvasArtwork = sampleCanvas,
                    coverGradient = gradient,
                    animatedArtworkEnabled = true,
                    allowMobileData = true,
                    animatedBackdropEnabled = true,
                    blurPercent = blurPercent,
                    isPlaying = true,
                    isPlayerActive = true,
                    reducedMotion = true
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(720 to 1280, TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize)
        assertTrue(attachedTextureViews.isNotEmpty())
        assertNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastStaticRenderEffect)
        assertNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastVideoRenderEffect)

        blurPercent = 20
        composeTestRule.waitForIdle()
        assertEquals(720 to 1280, TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize)
        assertNotNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastStaticRenderEffect)
        assertNotNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastVideoRenderEffect)

        blurPercent = 45
        composeTestRule.waitForIdle()
        assertEquals(360 to 640, TurntableBackdropPlayerProvider.lastRequestedMaxVideoSize)
        assertNotNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastStaticRenderEffect)
        assertNotNull(com.example.ui.player.TurntableBackdropBlurDebugRegistry.lastVideoRenderEffect)
    }

    @Test
    fun `player controls use player dedicated LayerBackdrop not app LocalSonoraBackdrop`() {
        val posFlow = MutableStateFlow(42_000L)
        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())
        var capturedAppBackdrop: LayerBackdrop? = null
        var audioOutputOpened = false
        var shuffleClicked = false
        var repeatClicked = false

        composeTestRule.setContent {
            SonoraTheme {
                val appBackdrop = rememberSonoraLayerBackdrop()
                capturedAppBackdrop = appBackdrop
                ProvideSonoraBackdrop(backdrop = appBackdrop, enabled = true) {
                    TurntableNowPlayingContent(
                        track = sampleTrack,
                        playbackState = PlaybackUiState(
                            currentTrack = sampleTrack,
                            isPlaying = true,
                            shuffleEnabled = true,
                            repeatMode = RepeatMode.ALL,
                            durationMs = 231_000L,
                            playbackOrigin = PlaybackOrigin(label = "1989 (Taylor's Version)")
                        ),
                        positionMsFlow = posFlow,
                        settings = SonoraSettings(
                            animatedArtworkEnabled = false,
                            animatedArtworkMobileData = true
                        ),
                        turntableSettings = TurntableSettingsState(
                            liquidGlassInPlayerEnabled = true
                        ),
                        djLiveState = DjLiveState(),
                        isLiked = false,
                        isPlayerActive = true,
                        canvasArtwork = null,
                        coverGradient = gradient,
                        motionDirection = PlayerMotionDirection.NEXT,
                        reducedMotion = true,
                        dismissDragModifier = androidx.compose.ui.Modifier,
                        onCollapse = {},
                        onNavigateToOrigin = {},
                        onOpenAlbum = {},
                        onOpenArtist = {},
                        onToggleLike = {},
                        onOpenOptions = {},
                        onOpenAudioSheet = {},
                        onOpenAudioOutput = { audioOutputOpened = true },
                        onToggleShuffle = { shuffleClicked = true },
                        onCycleRepeat = { repeatClicked = true },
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
                        onActiveVideoStateChanged = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertNotNull(capturedAppBackdrop)
        assertTrue(PlayerLiquidGlassDebugRegistry.lastDrawBackdropCount > 0)
        assertNotNull(PlayerLiquidGlassDebugRegistry.lastResolvedBackdrop)
        assertNotSame(capturedAppBackdrop, PlayerLiquidGlassDebugRegistry.lastResolvedBackdrop)

        // Verify shuffle, repeat, and 4-segment bottom pill including Salida de audio are rendered & interactive
        composeTestRule.onNodeWithTag("now_playing_shuffle_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("now_playing_repeat_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("np_audio_output_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Letras").assertIsDisplayed()
        composeTestRule.onNodeWithText("Playlist").assertIsDisplayed()
        composeTestRule.onNodeWithText("Salida de audio").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cola").assertIsDisplayed()
        composeTestRule.waitForIdle()

        assertTrue(shuffleClicked)
        assertTrue(repeatClicked)
        assertTrue(audioOutputOpened)
    }

    @Test
    fun `disabling liquidGlassInPlayerEnabled skips drawBackdrop on player controls`() {
        val posFlow = MutableStateFlow(42_000L)
        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())

        composeTestRule.setContent {
            SonoraTheme {
                TurntableNowPlayingContent(
                    track = sampleTrack,
                    playbackState = PlaybackUiState(
                        currentTrack = sampleTrack,
                        isPlaying = true,
                        durationMs = 231_000L
                    ),
                    positionMsFlow = posFlow,
                    settings = SonoraSettings(animatedArtworkEnabled = false),
                    turntableSettings = TurntableSettingsState(
                        liquidGlassInPlayerEnabled = false
                    ),
                    djLiveState = DjLiveState(),
                    isLiked = false,
                    isPlayerActive = true,
                    canvasArtwork = null,
                    coverGradient = gradient,
                    motionDirection = PlayerMotionDirection.NEXT,
                    reducedMotion = true,
                    dismissDragModifier = androidx.compose.ui.Modifier,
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
                    onActiveVideoStateChanged = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(0, PlayerLiquidGlassDebugRegistry.lastDrawBackdropCount)
    }

    @Test
    fun `video frame copy runs at 180x320 while foregrounded and stops when offscreen or battery saver active`() {
        val copyCount = AtomicInteger(0)
        val capturedSizes = mutableListOf<Pair<Int, Int>>()
        TurntableBackdropFrameCopier.captureOverrideForTest = { _, w, h ->
            copyCount.incrementAndGet()
            capturedSizes.add(w to h)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }

        val fakeLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this).apply {
                currentState = Lifecycle.State.STARTED
            }
            override val lifecycle: Lifecycle = registry
        }

        val posFlow = MutableStateFlow(15_000L)
        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())

        composeTestRule.setContent {
            SonoraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides fakeLifecycleOwner) {
                    TurntableNowPlayingContent(
                        track = sampleTrack,
                        playbackState = PlaybackUiState(
                            currentTrack = sampleTrack,
                            isPlaying = true,
                            durationMs = 231_000L
                        ),
                        positionMsFlow = posFlow,
                        settings = SonoraSettings(
                            animatedArtworkEnabled = true,
                            animatedArtworkMobileData = true
                        ),
                        turntableSettings = TurntableSettingsState(
                            animatedBackdropEnabled = true
                        ),
                        djLiveState = DjLiveState(),
                        isLiked = false,
                        isPlayerActive = true,
                        canvasArtwork = sampleCanvas,
                        coverGradient = gradient,
                        motionDirection = PlayerMotionDirection.NEXT,
                        reducedMotion = false,
                        dismissDragModifier = androidx.compose.ui.Modifier,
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
                        onActiveVideoStateChanged = {}
                    )
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            copyCount.get() >= 1
        }
        assertEquals(180 to 320, capturedSizes.first())

        // Background the app (ON_STOP -> offscreen) and verify frame copy stops immediately
        composeTestRule.runOnUiThread {
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        composeTestRule.waitForIdle()
        val countAfterStop = copyCount.get()
        Thread.sleep(400L)
        composeTestRule.waitForIdle()
        assertEquals(countAfterStop, copyCount.get())

        // Resume foreground -> copying resumes
        composeTestRule.runOnUiThread {
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            copyCount.get() > countAfterStop
        }

        // Enable Battery Saver -> copying stops immediately
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(true)
        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        composeTestRule.waitForIdle()
        val countAfterBatterySaver = copyCount.get()
        Thread.sleep(400L)
        composeTestRule.waitForIdle()
        assertEquals(countAfterBatterySaver, copyCount.get())
    }

    @Test
    fun `second backdrop player is created in Tocadiscos mode and released when closing player`() {
        var playerVisible by mutableStateOf(true)
        val posFlow = MutableStateFlow(42_000L)
        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())

        composeTestRule.setContent {
            SonoraTheme {
                if (playerVisible) {
                    TurntableNowPlayingContent(
                        track = sampleTrack,
                        playbackState = PlaybackUiState(
                            currentTrack = sampleTrack,
                            isPlaying = true,
                            durationMs = 231_000L,
                            playbackOrigin = PlaybackOrigin(label = "1989 (Taylor's Version)")
                        ),
                        positionMsFlow = posFlow,
                        settings = SonoraSettings(
                            animatedArtworkEnabled = true,
                            animatedArtworkMobileData = true
                        ),
                        turntableSettings = TurntableSettingsState(),
                        djLiveState = DjLiveState(),
                        isLiked = false,
                        isPlayerActive = true,
                        canvasArtwork = sampleCanvas,
                        coverGradient = gradient,
                        motionDirection = PlayerMotionDirection.NEXT,
                        reducedMotion = true,
                        dismissDragModifier = androidx.compose.ui.Modifier,
                        onCollapse = { playerVisible = false },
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
                        onActiveVideoStateChanged = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("turntable_now_playing_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("turntable_disc_section").assertIsDisplayed()
        composeTestRule.onNodeWithTag("turntable_full_cover_surface").assertIsDisplayed()
        assertEquals(1, createdCount.get())
        assertEquals(0, releasedCount.get())

        // Close player via collapse button -> second ExoPlayer must be released immediately
        composeTestRule.onNodeWithTag("now_playing_collapse_button").performClick()
        composeTestRule.waitForIdle()

        assertFalse(playerVisible)
        assertEquals(1, releasedCount.get())
    }

    @Test
    fun `second backdrop player is released immediately when opening lyrics in NowPlayingScreen`() {
        configureMockCanvasRepository()
        val posFlow = MutableStateFlow(10_000L)

        composeTestRule.setContent {
            SonoraTheme {
                NowPlayingScreen(
                    playbackState = PlaybackUiState(
                        currentTrack = sampleTrack,
                        isPlaying = true,
                        durationMs = 231_000L
                    ),
                    positionMsFlow = posFlow,
                    settings = SonoraSettings(
                        animatedArtworkEnabled = true,
                        animatedArtworkMobileData = true,
                        autoHidePlayerControls = true
                    ),
                    djLiveState = DjLiveState(),
                    isLiked = false,
                    onCollapse = {},
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleLike = {},
                    onAddToPlaylist = {},
                    onSkipToQueueIndex = {},
                    onMoveQueueItem = { _, _ -> },
                    onRemoveQueueItem = {},
                    onClearQueue = {},
                    onToggleAnimatedArtwork = {},
                    onStartDjLive = {},
                    onOpenVoiceDj = {},
                    onSwitchDjVibe = {},
                    onStopDjLive = {},
                    onAdjustLyricsOffset = {},
                    onResetLyricsOffset = {},
                    onSetEqEnabled = {},
                    onSetEqPreset = {},
                    onSetBassBoost = {},
                    onSetNormalizeVolume = {},
                    onToggleAutoMix = {},
                    onSetAutoMixOverlapSeconds = {},
                    onSetDolbyAtmos = {},
                    onSetSpatialAudio = {},
                    onRetry = {},
                    onOpenOptions = {},
                    onOpenQueueItemOptions = { _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("turntable_now_playing_screen").assertIsDisplayed()
        assertEquals(1, createdCount.get())
        assertEquals(0, releasedCount.get())

        // Open Lyrics -> second backdrop ExoPlayer must be released immediately
        composeTestRule.onNodeWithTag("tab_lyrics_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lyrics_reload_button").assertIsDisplayed()
        assertEquals(1, releasedCount.get())
    }

    @Test
    fun `surface gating disables backdrop video when lyrics or queue opens`() {
        assertTrue(
            shouldActivateBackdropVideo(
                animatedBackdropSetting = true,
                animatedArtworkEnabled = true,
                isLowPowerDisabled = false,
                streamUrl = sampleCanvas.primaryStreamUrl(preferPortrait = true),
                hasUnmeteredOrMobileAllowed = true,
                isPlayerActive = true,
                isLifecycleStarted = true,
                hasVideoError = false
            )
        )
        assertFalse(
            shouldActivateBackdropVideo(
                animatedBackdropSetting = true,
                animatedArtworkEnabled = true,
                isLowPowerDisabled = false,
                streamUrl = sampleCanvas.primaryStreamUrl(preferPortrait = true),
                hasUnmeteredOrMobileAllowed = true,
                isPlayerActive = false,
                isLifecycleStarted = true,
                hasVideoError = false
            )
        )
    }

    @Test
    fun `low power saver or battery under 15 percent disables and releases second backdrop player`() {
        assertTrue(isLowPowerForAnimatedBackdrop(isPowerSaveMode = true, batteryLevel = 80, batteryScale = 100))
        assertTrue(isLowPowerForAnimatedBackdrop(isPowerSaveMode = false, batteryLevel = 14, batteryScale = 100))
        assertFalse(isLowPowerForAnimatedBackdrop(isPowerSaveMode = false, batteryLevel = 15, batteryScale = 100))
        assertFalse(isLowPowerForAnimatedBackdrop(isPowerSaveMode = false, batteryLevel = 65, batteryScale = 100))

        val gradient = computeDynamicCanvasColors(0xFF3E6C9C.toInt())
        composeTestRule.setContent {
            SonoraTheme {
                TurntableBackdropView(
                    track = sampleTrack,
                    canvasArtwork = sampleCanvas,
                    coverGradient = gradient,
                    animatedArtworkEnabled = true,
                    allowMobileData = true,
                    animatedBackdropEnabled = true,
                    isPlaying = true,
                    isPlayerActive = true,
                    reducedMotion = true
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(1, createdCount.get())
        assertEquals(0, releasedCount.get())

        // Activate Battery Saver -> second ExoPlayer must be released automatically
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(true)
        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        composeTestRule.waitForIdle()

        assertEquals(1, releasedCount.get())

        // Disable Battery Saver, then drop battery below 15% -> disables again
        shadowOf(powerManager).setIsPowerSaveMode(false)
        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        composeTestRule.waitForIdle()
        assertEquals(2, createdCount.get())

        val lowBatteryIntent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 12)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
        }
        context.sendStickyBroadcast(lowBatteryIntent)
        composeTestRule.waitForIdle()
        assertEquals(2, releasedCount.get())
    }
}
