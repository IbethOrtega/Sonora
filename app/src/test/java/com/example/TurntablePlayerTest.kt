package com.example

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Base64
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.network.CanvasRepository
import com.example.model.CanvasArtwork
import com.example.model.CanvasSource
import com.example.model.CanvasVariant
import com.example.model.PlaybackOrigin
import com.example.model.SonoraSettings
import com.example.model.Track
import com.example.player.DjLiveState
import com.example.player.PlaybackUiState
import com.example.ui.player.NowPlayingScreen
import com.example.ui.player.PlayerMotionDirection
import com.example.ui.player.PlayerStylePreference
import com.example.ui.player.TurntableBackdropPlayerHandle
import com.example.ui.player.TurntableBackdropPlayerProvider
import com.example.ui.player.TurntableBackdropView
import com.example.ui.player.TurntableNowPlayingContent
import com.example.ui.player.TurntablePreferencesStore
import com.example.ui.player.TurntableSettingsState
import com.example.ui.player.isLowPowerForAnimatedBackdrop
import com.example.ui.player.shouldActivateBackdropVideo
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.computeDynamicCanvasColors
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
        createdCount.set(0)
        releasedCount.set(0)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(false)

        TurntableBackdropPlayerProvider.factoryForTest = { _, _ ->
            createdCount.incrementAndGet()
            object : TurntableBackdropPlayerHandle {
                private var released = false
                override fun attachTextureView(textureView: TextureView) = Unit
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
    fun `turntable preferences default to Tocadiscos with animated backdrop spin and tonearm enabled`() {
        val defaults = TurntablePreferencesStore.current(context)
        assertEquals(PlayerStylePreference.TURNTABLE, defaults.playerStyle)
        assertTrue(defaults.animatedBackdropEnabled)
        assertTrue(defaults.spinVinylOnPlay)
        assertTrue(defaults.showTonearm)
        assertFalse(defaults.wavyProgressBarEnabled)

        TurntablePreferencesStore.setPlayerStyle(context, PlayerStylePreference.FULLSCREEN)
        TurntablePreferencesStore.setAnimatedBackdropEnabled(context, false)
        TurntablePreferencesStore.setWavyProgressBarEnabled(context, true)

        val updated = TurntablePreferencesStore.current(context)
        assertEquals(PlayerStylePreference.FULLSCREEN, updated.playerStyle)
        assertFalse(updated.animatedBackdropEnabled)
        assertTrue(updated.wavyProgressBarEnabled)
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
