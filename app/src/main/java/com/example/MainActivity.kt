package com.example

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ui.components.upgradeArtworkUrl
import com.example.ui.player.PlayerLockActivity
import com.example.ui.shell.SonoraAppShell
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraTheme
import com.example.ui.viewmodel.SonoraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {

    private val app by lazy { application as SonoraApplication }
    private val widgetLaunchEvent = MutableStateFlow<Pair<Long, Boolean>?>(null)

    override fun onStart() {
        super.onStart()
        app.playerController.connect()
    }

    override fun onStop() {
        super.onStop()
        app.playerController.release()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetLaunchIntent(intent)
    }

    private fun handleWidgetLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val fromMediaNotification = intent.getBooleanExtra(EXTRA_FROM_MEDIA_NOTIFICATION, false)
        val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (fromMediaNotification && keyguardLocked) {
            startActivity(
                Intent(this, PlayerLockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            return
        }
        val openQueue = intent.getBooleanExtra(EXTRA_OPEN_PLAYER_QUEUE, false)
        val openPlayer = openQueue || intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)
        if (openPlayer) {
            widgetLaunchEvent.value = System.nanoTime() to openQueue
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWidgetLaunchIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isWideScreen = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

            val viewModel: SonoraViewModel = viewModel(
                factory = SonoraViewModel.Factory(
                    repository = app.repository,
                    playerController = app.playerController,
                    preferences = app.preferences,
                    offlineDownloadManager = app.offlineDownloadManager,
                    backupManager = app.backupManager,
                    updateChecker = app.gitHubUpdateChecker,
                    localMusicRepository = app.localMusicRepository,
                    integrationsManager = app.integrationsManager,
                    playbackTracker = app.playbackTracker,
                    homeFeedCacheStore = app.homeFeedCacheStore
                )
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val pendingWidgetEvent by widgetLaunchEvent.collectAsState()
            val activeArtworkUrl by remember(viewModel) {
                viewModel.playbackState
                    .map { it.currentTrack?.artworkUrl.orEmpty() }
                    .distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = "")

            var artworkAccentColor by remember { mutableStateOf<ComposeColor?>(null) }
            LaunchedEffect(settings.artworkAccentEnabled, activeArtworkUrl) {
                if (!settings.artworkAccentEnabled || activeArtworkUrl.isBlank()) {
                    artworkAccentColor = null
                    return@LaunchedEffect
                }
                val extracted = withContext(Dispatchers.IO) {
                    runCatching {
                        val req = ImageRequest.Builder(applicationContext)
                            .data(upgradeArtworkUrl(activeArtworkUrl))
                            .size(96, 96)
                            .allowHardware(false)
                            .build()
                        val res = applicationContext.imageLoader.execute(req) as? SuccessResult
                        val bmp = (res?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                        val pal = Palette.from(bmp).maximumColorCount(8).generate()
                        val rgb = pal.vibrantSwatch?.rgb
                            ?: pal.lightVibrantSwatch?.rgb
                            ?: pal.dominantSwatch?.rgb
                            ?: pal.mutedSwatch?.rgb
                            ?: return@runCatching null
                        ComposeColor(rgb).copy(alpha = 1f)
                    }.getOrNull()
                }
                artworkAccentColor = extracted
            }

            SonoraTheme(
                accentPreset = settings.accentPreset,
                customAccentHex = settings.customAccentHex,
                customAccentBrightness = settings.customAccentBrightness,
                themeMode = settings.themeMode,
                dynamicColorEnabled = settings.dynamicColorEnabled,
                artworkAccentEnabled = settings.artworkAccentEnabled,
                artworkAccentColor = artworkAccentColor,
                cardSurfaceStyle = settings.cardSurfaceStyle,
                glassStyle = settings.glassStyle,
                performanceMode = settings.performanceMode
            ) {
                val isDark = LocalSonoraPalette.current.isDark
                val view = LocalView.current
                if (!view.isInEditMode) {
                    SideEffect {
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !isDark
                        controller.isAppearanceLightNavigationBars = !isDark
                    }
                }
                SonoraAppShell(
                    viewModel = viewModel,
                    isWideScreen = isWideScreen,
                    widgetEvent = pendingWidgetEvent,
                    onConsumeWidgetEvent = { widgetLaunchEvent.value = null }
                )
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.example.sonora.extra.OPEN_PLAYER"
        const val EXTRA_OPEN_PLAYER_QUEUE = "com.example.sonora.extra.OPEN_PLAYER_QUEUE"
        const val EXTRA_FROM_MEDIA_NOTIFICATION = "com.example.sonora.extra.FROM_MEDIA_NOTIFICATION"
    }
}
