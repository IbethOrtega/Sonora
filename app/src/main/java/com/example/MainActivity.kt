package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ai.configureAppCheck
import com.example.model.BrowseCard
import com.example.model.PlaybackOrigin
import com.example.model.StatsForNerdsData
import com.example.model.Track
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.AmbientBackdrop
import com.example.ui.components.LocalSonoraBackdrop
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.ProvideSonoraBackdrop
import com.example.data.local.toTrack
import com.example.ui.components.StatsForNerdsDialog
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.components.UniversalSongMixerSheet
import com.example.ui.components.VoiceDjSheet
import com.example.ui.components.rememberSonoraLayerBackdrop
import com.example.ui.components.sonoraBackdropSource
import com.example.ui.components.sonoraLiquidGlassPill
import com.example.ui.components.sonoraLiquidGlassSurface
import com.example.ui.navigation.DetailRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.LocalPlaylistRoute
import com.example.ui.navigation.RadioRoute
import com.example.ui.navigation.ReplayRoute
import com.example.ui.navigation.SearchRoute
import com.example.ui.screens.RadioScreen
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.YtLikedRoute
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LocalPlaylistDetailScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.ReplayScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpotifyImportSheet
import com.example.ui.screens.YouTubeSignInScreen
import com.example.ui.screens.YtLikedSongsScreen
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.InAppUpdateInstallBus
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraAccentSecondary
import com.example.ui.theme.SonoraGlassBorderBottom
import com.example.ui.theme.SonoraGlassBorderTop
import com.example.ui.theme.SonoraTextPrimary
import com.example.ui.theme.SonoraTextSecondary
import com.example.ui.theme.SonoraTheme
import com.example.ui.viewmodel.SonoraViewModel
import com.example.ui.viewmodel.UpdateDialogUiState
import com.example.ui.viewmodel.UpdateInstallPhase

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmIntent != null) {
                    InAppUpdateInstallBus.dispatchPendingUserAction(context, confirmIntent)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                GitHubUpdateChecker.deleteAllCachedUpdateFiles(context)
                InAppUpdateInstallBus.emitSuccess()
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    runCatching { context.startActivity(launchIntent) }
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                InAppUpdateInstallBus.emitAborted()
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "No se pudo completar la instalación ($status)."
                InAppUpdateInstallBus.emitFailure(msg)
            }
        }
    }
}

class MainActivity : ComponentActivity() {

    private val app by lazy { application as SonoraApplication }
    private val widgetLaunchEvent = kotlinx.coroutines.flow.MutableStateFlow<Pair<Long, Boolean>?>(null)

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
        val keyguardLocked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (fromMediaNotification && keyguardLocked) {
            startActivity(
                Intent(this, com.example.ui.player.PlayerLockActivity::class.java).apply {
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
        configureAppCheck(this, intent)
        handleWidgetLaunchIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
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
                    djLiveController = app.djLiveController,
                    backupManager = app.backupManager,
                    updateChecker = app.gitHubUpdateChecker,
                    localMusicRepository = app.localMusicRepository,
                    integrationsManager = app.integrationsManager,
                    playbackTracker = app.playbackTracker
                )
            )
            val settings by viewModel.settings.collectAsState()
            val pendingWidgetEvent by widgetLaunchEvent.collectAsState()

            SonoraTheme(
                accentPreset = settings.accentPreset,
                customAccentHex = settings.customAccentHex,
                glassStyle = settings.glassStyle
            ) {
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

private data class TopLevelTab(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private data class TrackOptionsTarget(
    val track: Track,
    val playlistId: Long? = null,
    val queueIndex: Int? = null,
    val nowPlayingActions: com.example.ui.components.NowPlayingMenuActions? = null
)

@Composable
private fun SonoraAppShell(
    viewModel: SonoraViewModel,
    isWideScreen: Boolean,
    widgetEvent: Pair<Long, Boolean>? = null,
    onConsumeWidgetEvent: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentBackStack by navController.currentBackStack.collectAsState()

    val playbackState by viewModel.playbackState.collectAsState()
    val sleepTimerRemainingSec by viewModel.sleepTimerRemainingSec.collectAsState()
    val sleepAfterCurrentTrack by viewModel.sleepAfterCurrentTrack.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val djLiveState by viewModel.djLiveState.collectAsState()
    val availableDeviceSpanishVoices by viewModel.availableDeviceSpanishVoices.collectAsState()
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val uiNotice by viewModel.uiNotice.collectAsState()
    val uiNoticeAction by viewModel.uiNoticeAction.collectAsState()
    val homeState by viewModel.homeState.collectAsState()
    val homeFeedReady by viewModel.homeFeedReady.collectAsState()
    val homeChips by viewModel.homeChips.collectAsState()
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsState()
    val personalizedShelves by viewModel.personalizedShelves.collectAsState()
    val suggestedSongSet by viewModel.suggestedSongSet.collectAsState()
    val ytPlaylists by viewModel.ytPlaylists.collectAsState()
    val exploreState by viewModel.exploreState.collectAsState()
    val searchState by viewModel.searchState.collectAsState()
    val recentTracks by viewModel.recentTracks.collectAsState()
    val mostPlayedTracks by viewModel.mostPlayedTracks.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val accountSession by viewModel.accountSession.collectAsState()
    val isSyncingYt by viewModel.isSyncingYt.collectAsState()
    val authError by viewModel.authError.collectAsState()
    val spotifyImportState by viewModel.spotifyImportState.collectAsState()

    var isNowPlayingExpanded by remember { mutableStateOf(false) }
    var openQueueTrigger by remember { mutableStateOf(0) }
    var showYouTubeSignIn by remember { mutableStateOf(false) }
    var showSpotifyImport by remember { mutableStateOf(false) }
    var showVoiceDjSheet by remember { mutableStateOf(false) }
    var showUniversalMixer by remember { mutableStateOf(false) }
    var mixerInitialTrackA by remember { mutableStateOf<Track?>(null) }
    var mixerInitialTrackB by remember { mutableStateOf<Track?>(null) }
    var optionsTarget by remember { mutableStateOf<TrackOptionsTarget?>(null) }
    var statsTargetTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    LaunchedEffect(widgetEvent?.first, playbackState.currentTrack != null) {
        val event = widgetEvent ?: return@LaunchedEffect
        if (playbackState.currentTrack != null) {
            isNowPlayingExpanded = true
            if (event.second) {
                openQueueTrigger++
            }
            onConsumeWidgetEvent()
        }
    }

    val mixerSearchState by viewModel.mixerSearchState.collectAsState()
    val trackOptionsMeta by viewModel.trackOptionsMetadata.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val likedCount by viewModel.likedCount.collectAsState()
    val localTracks by viewModel.localTracks.collectAsState()
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()

    val updateDialogState by viewModel.updateDialogState.collectAsState()
    val openUnknownSourcesNonce by viewModel.openUnknownSourcesNonce.collectAsState()

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onReturnedFromUnknownSourcesSettings()
    }

    LaunchedEffect(openUnknownSourcesNonce) {
        if (openUnknownSourcesNonce > 0L && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { unknownSourcesLauncher.launch(intent) }
                .onFailure {
                    runCatching {
                        unknownSourcesLauncher.launch(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> {
                    InAppUpdateInstallBus.foregroundConfirmHandler = { confirmIntent ->
                        runCatching { context.startActivity(confirmIntent) }
                            .onFailure {
                                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(confirmIntent) }
                            }
                    }
                    viewModel.onReturnedFromUnknownSourcesSettings()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    InAppUpdateInstallBus.foregroundConfirmHandler = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            InAppUpdateInstallBus.foregroundConfirmHandler = null
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(optionsTarget?.track?.videoId) {
        optionsTarget?.track?.let { viewModel.resolveMetadataForTrackOptions(it) }
    }

    fun openUniversalMixer(trackA: Track? = null, trackB: Track? = null) {
        mixerInitialTrackA = trackA
        mixerInitialTrackB = trackB
        showUniversalMixer = true
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* playback works regardless of notification permission */ }
    )

    fun ensureNotificationPermission() {
        if (!askedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val downloadedVideoIds = remember(downloadedTracks) {
        downloadedTracks.map { it.videoId }.toSet()
    }

    val playTrackAction: (Track, List<Track>, PlaybackOrigin?) -> Unit = { track, queue, origin ->
        ensureNotificationPermission()
        viewModel.playerController.playTrack(track, queue, origin = origin)
    }

    val playSuggestedTrackAction: (Track, List<Track>, PlaybackOrigin?) -> Unit = { track, contextList, origin ->
        ensureNotificationPermission()
        if (track.isLocal || !track.localUri.isNullOrBlank() || track.videoId in downloadedVideoIds) {
            viewModel.playerController.playTrack(track, contextList, origin = origin)
        } else {
            viewModel.playerController.playTrackWithSmartQueue(track, origin = origin)
        }
    }

    val playQueueAction: (List<Track>, Int, PlaybackOrigin?) -> Unit = { queue, index, origin ->
        ensureNotificationPermission()
        viewModel.playerController.playQueue(queue, index, origin = origin)
    }

    val openCardAction: (BrowseCard) -> Unit = { card ->
        if (card.videoId != null) {
            playTrackAction(
                Track(
                    videoId = card.videoId,
                    title = card.title,
                    artist = card.subtitle,
                    artworkUrl = card.artworkUrl
                ),
                emptyList(),
                PlaybackOrigin(label = card.title.ifBlank { "Radio" })
            )
        } else {
            navController.navigate(
                DetailRoute(
                    browseId = card.id,
                    title = card.title,
                    subtitle = card.subtitle,
                    artworkUrl = card.artworkUrl,
                    params = card.params
                )
            )
        }
    }

    val tabs = remember {
        listOf(
            TopLevelTab(HomeRoute, "Inicio", Icons.Rounded.Home, Icons.Outlined.Home, "tab_home"),
            TopLevelTab(ExploreRoute, "Explorar", Icons.Rounded.Explore, Icons.Outlined.Explore, "tab_explore"),
            TopLevelTab(RadioRoute, "Radio", Icons.Rounded.Radio, Icons.Outlined.Radio, "tab_radio"),
            TopLevelTab(LibraryRoute, "Biblioteca", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "tab_library"),
            TopLevelTab(SearchRoute, "Buscar", Icons.Rounded.Search, Icons.Outlined.Search, "tab_search")
        )
    }

    var isBottomChromeCollapsed by remember { mutableStateOf(false) }
    var tabScrollEvent by remember { mutableStateOf("" to 0) }

    fun hasDestinationRoute(dest: NavDestination?, route: Any): Boolean {
        if (dest == null) return false
        return when (route) {
            is HomeRoute -> dest.hasRoute<HomeRoute>()
            is ExploreRoute -> dest.hasRoute<ExploreRoute>()
            is RadioRoute -> dest.hasRoute<RadioRoute>()
            is LibraryRoute -> dest.hasRoute<LibraryRoute>()
            is SearchRoute -> dest.hasRoute<SearchRoute>()
            else -> false
        }
    }

    fun tabKeyForRoute(route: Any): String = when (route) {
        is HomeRoute -> "home"
        is ExploreRoute -> "explore"
        is RadioRoute -> "radio"
        is LibraryRoute -> "library"
        is SearchRoute -> "search"
        else -> ""
    }

    fun owningTabForBackStack(): TopLevelTab? {
        return currentBackStack.asReversed().firstNotNullOfOrNull { entry ->
            tabs.firstOrNull { tab -> hasDestinationRoute(entry.destination, tab.route) }
        }
    }

    fun popToRouteRoot(route: Any): Boolean {
        return when (route) {
            is HomeRoute -> navController.popBackStack<HomeRoute>(inclusive = false)
            is ExploreRoute -> navController.popBackStack<ExploreRoute>(inclusive = false)
            is RadioRoute -> navController.popBackStack<RadioRoute>(inclusive = false)
            is LibraryRoute -> navController.popBackStack<LibraryRoute>(inclusive = false)
            is SearchRoute -> navController.popBackStack<SearchRoute>(inclusive = false)
            else -> false
        }
    }

    fun navigateToTab(route: Any) {
        isBottomChromeCollapsed = false
        val currentDest = backStackEntry?.destination
        val targetKey = tabKeyForRoute(route)

        // Already at the root of this tab: smoothly scroll list back to top.
        if (hasDestinationRoute(currentDest, route)) {
            tabScrollEvent = targetKey to (tabScrollEvent.second + 1)
            return
        }

        // Target tab is already in the active back stack (for example, Home under Library -> Settings):
        // pop directly back to that tab's root without saving nested routes into state.
        if (currentBackStack.any { hasDestinationRoute(it.destination, route) }) {
            popToRouteRoot(route)
            return
        }

        // Leaving a nested screen (e.g. Settings/Detail) for another tab: pop back to the current
        // tab's root first so nested screens are never preserved inside the departing tab's saved state.
        val ownerTab = owningTabForBackStack()
        if (ownerTab != null && !hasDestinationRoute(currentDest, ownerTab.route)) {
            popToRouteRoot(ownerTab.route)
        }

        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun isTabSelected(route: Any): Boolean {
        val currentDest = backStackEntry?.destination ?: return route is HomeRoute
        if (hasDestinationRoute(currentDest, route)) return true
        if (tabs.any { hasDestinationRoute(currentDest, it.route) }) return false
        val owner = owningTabForBackStack() ?: return route is HomeRoute
        return tabKeyForRoute(owner.route) == tabKeyForRoute(route)
    }

    LaunchedEffect(isNowPlayingExpanded) {
        if (isNowPlayingExpanded) isBottomChromeCollapsed = false
    }

    val scrollCollapseConnection = remember(isWideScreen) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isWideScreen) {
                    if (available.y < -14f) {
                        isBottomChromeCollapsed = true
                    } else if (available.y > 14f) {
                        isBottomChromeCollapsed = false
                    }
                }
                return Offset.Zero
            }
        }
    }

    val bottomPadding = when {
        isWideScreen && playbackState.currentTrack != null -> 108.dp
        isWideScreen -> 24.dp
        playbackState.currentTrack != null -> 182.dp
        else -> 112.dp
    }

    val accent = LocalSonoraAccent.current
    val accentSecondary = LocalSonoraAccentSecondary.current
    val sonoraBackdrop = rememberSonoraLayerBackdrop()

    ProvideSonoraBackdrop(
        backdrop = sonoraBackdrop,
        enabled = settings.liquidGlassEnabled
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .sonoraBackdropSource(
                    backdrop = sonoraBackdrop,
                    enabled = settings.liquidGlassEnabled
                )
        ) {
            CompositionLocalProvider(LocalSonoraBackdrop provides null) {
                AmbientBackdrop(
                    primaryColor = accent,
                    secondaryColor = accentSecondary
                )

            Row(modifier = Modifier.fillMaxSize()) {
            if (isWideScreen) {
                NavigationRail(
                    containerColor = Color(0xFF0A0A0D),
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Spacer(Modifier.height(16.dp))
                    tabs.forEach { tab ->
                        val selected = isTabSelected(tab.route)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = accent,
                                selectedTextColor = accent,
                                unselectedIconColor = SonoraTextSecondary,
                                unselectedTextColor = SonoraTextSecondary,
                                indicatorColor = Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .nestedScroll(scrollCollapseConnection)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            homeState = homeState,
                            homeChips = homeChips,
                            personalizedShelves = personalizedShelves,
                            suggestedSongSet = suggestedSongSet,
                            ytPlaylists = ytPlaylists,
                            recentTracks = recentTracks,
                            mostPlayedTracks = mostPlayedTracks,
                            accountSession = accountSession,
                            likedCount = likedCount,
                            playbackState = playbackState,
                            djLiveState = djLiveState,
                            autoMixEnabled = settings.autoMixEnabled,
                            isHomeFeedReady = homeFeedReady,
                            isRefreshing = isRefreshingHome,
                            bottomContentPadding = bottomPadding,
                            scrollToTopTrigger = if (tabScrollEvent.first == "home") tabScrollEvent.second else 0,
                            onRefresh = { viewModel.refreshHomeFeed() },
                            onRetry = { viewModel.loadHome() },
                            onSelectHomeChip = { viewModel.selectHomeChip(it) },
                            onOpenAuth = { showYouTubeSignIn = true },
                            onSyncLibrary = { viewModel.syncYouTubeLibrary() },
                            onSignOut = {
                                runCatching {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    CookieManager.getInstance().flush()
                                }
                                viewModel.signOutYouTube()
                            },
                            onOpenLibrary = { navigateToTab(LibraryRoute) },
                            onOpenLikedSongs = {
                                navController.navigate(YtLikedRoute) { launchSingleTop = true }
                            },
                            onOpenSettings = {
                                navController.navigate(SettingsRoute) { launchSingleTop = true }
                            },
                            onOpenSpotifyImport = { showSpotifyImport = true },
                            onStartDjLive = {
                                ensureNotificationPermission()
                                viewModel.startDjLive()
                            },
                            onOpenVoiceDj = {
                                ensureNotificationPermission()
                                showVoiceDjSheet = true
                            },
                            onSwitchDjVibe = { viewModel.switchDjVibe() },
                            onStopDjLive = { viewModel.stopDjLive() },
                            onPlayTrack = { track, list ->
                                playSuggestedTrackAction(track, list, PlaybackOrigin(label = "Inicio", tabRoute = "home"))
                            },
                            onPlayAll = { tracks ->
                                if (tracks.isNotEmpty()) {
                                    playSuggestedTrackAction(tracks.first(), emptyList(), PlaybackOrigin(label = "Inicio", tabRoute = "home"))
                                }
                            },
                            onPlayAutoMixSet = { tracks ->
                                viewModel.setAutoMixEnabled(true)
                                if (tracks.isNotEmpty()) {
                                    playTrackAction(tracks.first(), tracks, PlaybackOrigin(label = "AutoMix • Inicio", tabRoute = "home"))
                                }
                            },
                            onOpenCard = openCardAction,
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }

                    composable<ExploreRoute> {
                        ExploreScreen(
                            exploreState = exploreState,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            scrollToTopTrigger = if (tabScrollEvent.first == "explore") tabScrollEvent.second else 0,
                            onRetry = { viewModel.loadExplore() },
                            onPlayTrack = { track, list ->
                                playTrackAction(track, list, PlaybackOrigin(label = "Explorar", tabRoute = "explore"))
                            },
                            onOpenCard = openCardAction,
                            onOpenMood = { mood ->
                                navController.navigate(
                                    DetailRoute(
                                        browseId = mood.browseId,
                                        title = mood.title,
                                        subtitle = "Géneros y momentos",
                                        params = mood.params
                                    )
                                )
                            },
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }

                    composable<RadioRoute> {
                        val moods = (exploreState as? com.example.ui.viewmodel.UiState.Success)?.data?.moods.orEmpty()
                        RadioScreen(
                            djLiveState = djLiveState,
                            suggestedSongs = suggestedSongSet,
                            recentTracks = recentTracks,
                            ytPlaylists = ytPlaylists,
                            moods = moods,
                            bottomContentPadding = bottomPadding,
                            scrollToTopTrigger = if (tabScrollEvent.first == "radio") tabScrollEvent.second else 0,
                            onStartDjLive = {
                                ensureNotificationPermission()
                                viewModel.startDjLive()
                            },
                            onOpenVoiceDj = {
                                ensureNotificationPermission()
                                showVoiceDjSheet = true
                            },
                            onStopDjLive = { viewModel.stopDjLive() },
                            onStartTrackRadio = { track ->
                                ensureNotificationPermission()
                                viewModel.playerController.playTrackWithSmartQueue(
                                    track = track,
                                    origin = PlaybackOrigin(label = "Radio de ${track.artist}", tabRoute = "radio")
                                )
                            },
                            onOpenPlaylist = openCardAction,
                            onOpenMood = { mood ->
                                navController.navigate(
                                    DetailRoute(
                                        browseId = mood.browseId,
                                        title = mood.title,
                                        subtitle = "Radio • ${mood.title}",
                                        params = mood.params
                                    )
                                )
                            },
                            onStartQuickMix = { query ->
                                ensureNotificationPermission()
                                viewModel.startVoiceDjMix(query)
                            }
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            searchState = searchState,
                            searchHistory = searchHistory,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            scrollToTopTrigger = if (tabScrollEvent.first == "search") tabScrollEvent.second else 0,
                            onQueryChange = { viewModel.onSearchQueryChange(it) },
                            onFilterChange = { viewModel.onSearchFilterChange(it) },
                            onSubmitSearch = { viewModel.submitSearch(it) },
                            onDeleteHistory = { viewModel.deleteSearchHistory(it) },
                            onPlayTrack = { track, _ ->
                                ensureNotificationPermission()
                                viewModel.playerController.playTrackWithSmartQueue(
                                    track = track,
                                    origin = PlaybackOrigin(label = "Búsqueda", tabRoute = "search")
                                )
                            },
                            onOpenCard = openCardAction,
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) },
                            onOpenSongMixer = { openUniversalMixer() }
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            scrollToTopTrigger = if (tabScrollEvent.first == "library") tabScrollEvent.second else 0,
                            onOpenAuth = { showYouTubeSignIn = true },
                            onSignOut = {
                                runCatching {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    CookieManager.getInstance().flush()
                                }
                                viewModel.signOutYouTube()
                            },
                            onOpenSettings = {
                                navController.navigate(SettingsRoute) { launchSingleTop = true }
                            },
                            onOpenSpotifyImport = { showSpotifyImport = true },
                            onOpenPlaylist = { playlistId ->
                                navController.navigate(LocalPlaylistRoute(playlistId))
                            },
                            onOpenCard = openCardAction,
                            onPlayTrack = { track, list ->
                                playTrackAction(track, list, PlaybackOrigin(label = "Biblioteca", tabRoute = "library"))
                            },
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) },
                            onOpenSongMixer = {
                                val fallbackA = playbackState.currentTrack ?: recentTracks.firstOrNull() ?: likedSongs.firstOrNull()
                                val fallbackB = playbackState.queue.getOrNull(playbackState.currentIndex + 1)
                                    ?: (likedSongs + recentTracks).firstOrNull { it.videoId != fallbackA?.videoId }
                                openUniversalMixer(fallbackA, fallbackB)
                            },
                            onOpenYtLiked = {
                                navController.navigate(YtLikedRoute) { launchSingleTop = true }
                            },
                            onOpenHistory = {
                                navController.navigate(HistoryRoute) { launchSingleTop = true }
                            },
                            onOpenReplay = {
                                navController.navigate(ReplayRoute) { launchSingleTop = true }
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            viewModel = viewModel,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onOpenAuth = { showYouTubeSignIn = true },
                            onSignOut = {
                                runCatching {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    CookieManager.getInstance().flush()
                                }
                                viewModel.signOutYouTube()
                            }
                        )
                    }

                    composable<DetailRoute> { entry ->
                        val route = entry.toRoute<DetailRoute>()
                        DetailScreen(
                            browseId = route.browseId,
                            initialTitle = route.title,
                            initialSubtitle = route.subtitle,
                            initialArtworkUrl = route.artworkUrl,
                            params = route.params,
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { queue, idx ->
                                playQueueAction(
                                    queue,
                                    idx,
                                    PlaybackOrigin(
                                        label = route.title.ifBlank { "Colección" },
                                        browseId = route.browseId,
                                        title = route.title,
                                        subtitle = route.subtitle,
                                        artworkUrl = route.artworkUrl,
                                        params = route.params
                                    )
                                )
                            },
                            onOpenCard = openCardAction,
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }

                    composable<LocalPlaylistRoute> { entry ->
                        val route = entry.toRoute<LocalPlaylistRoute>()
                        LocalPlaylistDetailScreen(
                            playlistId = route.playlistId,
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { queue, idx ->
                                playQueueAction(
                                    queue,
                                    idx,
                                    PlaybackOrigin(
                                        label = "Playlist local",
                                        playlistId = route.playlistId
                                    )
                                )
                            },
                            onTrackMore = {
                                optionsTarget = TrackOptionsTarget(
                                    track = it,
                                    playlistId = route.playlistId
                                )
                            }
                        )
                    }

                    composable<YtLikedRoute> {
                        YtLikedSongsScreen(
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { queue, idx ->
                                playQueueAction(
                                    queue,
                                    idx,
                                    PlaybackOrigin(label = "Me gusta de YouTube Music", tabRoute = "yt_liked")
                                )
                            },
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { queue, idx ->
                                playQueueAction(
                                    queue,
                                    idx,
                                    PlaybackOrigin(label = "Historial de escucha", tabRoute = "history")
                                )
                            },
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }

                    composable<ReplayRoute> {
                        ReplayScreen(
                            viewModel = viewModel,
                            playbackState = playbackState,
                            bottomContentPadding = bottomPadding,
                            onBack = { navController.popBackStack() },
                            onOpenHistory = {
                                navController.navigate(HistoryRoute) { launchSingleTop = true }
                            },
                            onPlayQueue = { queue, idx ->
                                playQueueAction(
                                    queue,
                                    idx,
                                    PlaybackOrigin(label = "Sonora Replay", tabRoute = "replay")
                                )
                            },
                            onTrackMore = { optionsTarget = TrackOptionsTarget(track = it) }
                        )
                    }
                }
            }
            }
            } // Close LocalSonoraBackdrop null scope inside sonoraBackdropSource
        } // Close sonoraBackdropSource Box so floating overlays sample it without recursion

        // Floating error toast if playback fails while minimized
                val err = playbackState.errorMessage
                if (err != null && !isNowPlayingExpanded) {
                    var showMinimizedErrorDetail by remember(err, playbackState.errorDetail) {
                        mutableStateOf(false)
                    }
                    LaunchedEffect(err, showMinimizedErrorDetail) {
                        if (!showMinimizedErrorDetail) {
                            kotlinx.coroutines.delay(5000L)
                            viewModel.playerController.dismissError()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .sonoraLiquidGlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                surfaceAlpha = 0.72f
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (!playbackState.errorDetail.isNullOrBlank()) {
                                TextButton(
                                    onClick = { showMinimizedErrorDetail = true },
                                    modifier = Modifier.testTag("minimized_error_detail_button")
                                ) {
                                    Text("Ver detalle", color = SonoraTextSecondary)
                                }
                            }
                            TextButton(onClick = { viewModel.playerController.retryCurrent() }) {
                                Text("Reintentar", color = accent)
                            }
                        }
                    }

                    if (showMinimizedErrorDetail && !playbackState.errorDetail.isNullOrBlank()) {
                        AlertDialog(
                            onDismissRequest = { showMinimizedErrorDetail = false },
                            containerColor = Color(0xFF151520),
                            titleContentColor = SonoraTextPrimary,
                            textContentColor = SonoraTextSecondary,
                            title = {
                                Text(
                                    text = "Detalle de reproducción",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            text = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = playbackState.errorDetail.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 16.sp
                                        ),
                                        color = SonoraTextSecondary
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    showMinimizedErrorDetail = false
                                    viewModel.playerController.retryCurrent()
                                }) {
                                    Text("Reintentar", color = accent)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showMinimizedErrorDetail = false }) {
                                    Text("Cerrar", color = SonoraTextSecondary)
                                }
                            }
                        )
                    }
                }

                // Floating download/action notice toast
                val notice = uiNotice
                val noticeAction = uiNoticeAction
                if (notice != null) {
                    LaunchedEffect(notice, noticeAction) {
                        kotlinx.coroutines.delay(if (noticeAction != null) 4000L else 2600L)
                        viewModel.dismissNotice()
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .sonoraLiquidGlassSurface(
                                shape = RoundedCornerShape(50),
                                surfaceAlpha = 0.68f
                            )
                            .testTag("ui_notice_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = if (noticeAction != null) 8.dp else 16.dp,
                                top = if (noticeAction != null) 4.dp else 9.dp,
                                bottom = if (noticeAction != null) 4.dp else 9.dp
                            )
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraTextPrimary
                            )
                            if (noticeAction != null) {
                                Spacer(Modifier.width(6.dp))
                                TextButton(
                                    onClick = {
                                        noticeAction.onAction()
                                        viewModel.dismissNotice()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ui_notice_undo_button")
                                ) {
                                    Text(
                                        text = noticeAction.label,
                                        color = accent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Translucent MiniPlayer + Glass Bottom Tab Bar (morphs to compact pills on scroll down)
                val showCompactBottom = !isWideScreen && isBottomChromeCollapsed
                AnimatedContent(
                    targetState = showCompactBottom,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                    label = "bottom_chrome_collapse"
                ) { compactMode ->
                    if (compactMode) {
                        val activeTab = tabs.firstOrNull { isTabSelected(it.route) } ?: tabs.first()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .sonoraLiquidGlassSurface(
                                        shape = CircleShape,
                                        blurRadius = 8.dp,
                                        refractionHeight = 8.dp,
                                        refractionAmount = 14.dp,
                                        surfaceAlpha = 0.56f
                                    )
                                    .clickable { isBottomChromeCollapsed = false }
                                    .minimumInteractiveComponentSize()
                                    .testTag("collapsed_active_tab_disc"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = activeTab.selectedIcon,
                                    contentDescription = activeTab.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            if (playbackState.currentTrack != null && !playbackState.isResyncingController) {
                                MiniPlayerBar(
                                    playbackState = playbackState,
                                    onExpand = { isNowPlayingExpanded = true },
                                    onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                    onSkipNext = { viewModel.playerController.skipNext() },
                                    onSkipPrevious = { viewModel.playerController.skipPrevious() },
                                    isDjLiveActive = djLiveState.isActive,
                                    compact = true,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }

                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .sonoraLiquidGlassSurface(
                                        shape = CircleShape,
                                        blurRadius = 8.dp,
                                        refractionHeight = 8.dp,
                                        refractionAmount = 14.dp,
                                        surfaceAlpha = 0.56f
                                    )
                                    .clickable { navigateToTab(SearchRoute) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("collapsed_search_disc"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Buscar",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedVisibility(
                                visible = playbackState.currentTrack != null,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                if (playbackState.isResyncingController) {
                                    Spacer(modifier = Modifier.height(70.dp))
                                } else {
                                    MiniPlayerBar(
                                        playbackState = playbackState,
                                        onExpand = { isNowPlayingExpanded = true },
                                        onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                        onSkipNext = { viewModel.playerController.skipNext() },
                                        onSkipPrevious = { viewModel.playerController.skipPrevious() },
                                        isDjLiveActive = djLiveState.isActive
                                    )
                                }
                            }

                            if (!isWideScreen) {
                                GlassBottomTabBar(
                                    tabs = tabs,
                                    isSelected = ::isTabSelected,
                                    onSelect = ::navigateToTab
                                )
                            }
                        }
                    }
                }

        // Fullscreen Apple Music Now Playing Overlay
        AnimatedVisibility(
            visible = isNowPlayingExpanded && playbackState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            if (playbackState.isResyncingController) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0A0F))
                )
            } else {
                val activeTrack = playbackState.currentTrack
                val isLiked by if (activeTrack != null) {
                    viewModel.observeIsLiked(activeTrack.videoId).collectAsState(initial = false)
                } else {
                    remember { mutableStateOf(false) }
                }

                NowPlayingSheet(
                    playbackState = playbackState,
                    settings = settings,
                    djLiveState = djLiveState,
                    isLiked = isLiked,
                    positionMsFlow = viewModel.positionMsFlow,
                    onCollapse = { isNowPlayingExpanded = false },
                onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                onSkipNext = { viewModel.playerController.skipNext() },
                onSkipPrevious = { viewModel.playerController.skipPrevious() },
                onSeekTo = { viewModel.playerController.seekTo(it) },
                onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                onToggleLike = { viewModel.toggleLike(it) },
                onAddToPlaylist = { playlistTargetTrack = it },
                onSkipToQueueIndex = { viewModel.playerController.skipToQueueIndex(it) },
                onMoveQueueItem = { from, to -> viewModel.playerController.moveQueueItem(from, to) },
                onRemoveQueueItem = { idx -> viewModel.playerController.removeQueueItem(idx) },
                onClearQueue = { viewModel.playerController.clearQueue() },
                onToggleAnimatedArtwork = { viewModel.setAnimatedArtworkEnabled(it) },
                onStartDjLive = {
                    ensureNotificationPermission()
                    viewModel.startDjLive()
                },
                onOpenVoiceDj = {
                    ensureNotificationPermission()
                    showVoiceDjSheet = true
                },
                onSwitchDjVibe = { viewModel.switchDjVibe() },
                onStopDjLive = { viewModel.stopDjLive() },
                onAdjustLyricsOffset = { viewModel.adjustLyricsOffsetMs(it) },
                onResetLyricsOffset = { viewModel.resetLyricsOffsetMs() },
                onSetEqEnabled = { viewModel.setEqEnabled(it) },
                onSetEqPreset = { viewModel.setEqPreset(it) },
                onSetBassBoost = { viewModel.setBassBoostStrength(it) },
                onSetNormalizeVolume = { viewModel.setNormalizeVolume(it) },
                onToggleAutoMix = { viewModel.setAutoMixEnabled(it) },
                onSetAutoMixOverlapSeconds = { viewModel.setAutoMixOverlapSeconds(it) },
                onSetDolbyAtmos = { viewModel.setDolbyAtmosEnabled(it) },
                onSetSpatialAudio = { viewModel.setSpatialAudioEnabled(it) },
                onRetry = { viewModel.playerController.retryCurrent() },
                onOpenOptions = { optionsTarget = TrackOptionsTarget(track = it) },
                onOpenPlayerOptions = { track, actions ->
                    optionsTarget = TrackOptionsTarget(track = track, nowPlayingActions = actions)
                },
                onOpenQueueItemOptions = { track, queueIdx ->
                    optionsTarget = TrackOptionsTarget(track = track, queueIndex = queueIdx)
                },
                onNavigateToOrigin = { origin ->
                    isNowPlayingExpanded = false
                    when {
                        origin.browseId != null -> navController.navigate(
                            DetailRoute(
                                browseId = origin.browseId,
                                title = origin.title.ifBlank { origin.label },
                                subtitle = origin.subtitle,
                                artworkUrl = origin.artworkUrl,
                                params = origin.params
                            )
                        )
                        origin.playlistId != null -> navController.navigate(
                            LocalPlaylistRoute(playlistId = origin.playlistId)
                        )
                        origin.tabRoute == "home" -> navigateToTab(HomeRoute)
                        origin.tabRoute == "explore" -> navigateToTab(ExploreRoute)
                        origin.tabRoute == "search" -> navigateToTab(SearchRoute)
                        origin.tabRoute == "library" -> navigateToTab(LibraryRoute)
                        origin.tabRoute == "yt_liked" -> navController.navigate(YtLikedRoute)
                        origin.tabRoute == "history" -> navController.navigate(HistoryRoute)
                        origin.tabRoute == "replay" -> navController.navigate(ReplayRoute)
                    }
                },
                onOpenArtist = { artistName, knownId ->
                    viewModel.resolveArtistForNavigation(artistName, knownId) { browseId, title ->
                        isNowPlayingExpanded = false
                        navController.navigate(
                            DetailRoute(
                                browseId = browseId,
                                title = title
                            )
                        )
                    }
                },
                onOpenAlbum = { track ->
                    viewModel.resolveAlbumForNavigation(track) { browseId, title ->
                        isNowPlayingExpanded = false
                        navController.navigate(
                            DetailRoute(
                                browseId = browseId,
                                title = title
                            )
                        )
                    }
                },
                sleepTimerRemainingSec = sleepTimerRemainingSec,
                sleepAfterCurrentTrack = sleepAfterCurrentTrack,
                onSetSleepTimer = { viewModel.setSleepTimer(it) },
                onSetSleepAfterCurrentTrack = { viewModel.setSleepAfterCurrentTrack(it) },
                onSetPlaybackSpeed = { viewModel.setPlaybackSpeed(it) },
                onSetPlaybackPitch = { viewModel.setPlaybackPitch(it) },
                onResetSpeedAndPitch = { viewModel.resetSpeedAndPitch() },
                onReloadLyrics = { viewModel.reloadCurrentLyrics() },
                onSetCrossfadeSeconds = { viewModel.setCrossfadeSeconds(it) },
                onRetuneQueueMood = { viewModel.retuneUpcomingQueue(it) },
                    openQueueTrigger = openQueueTrigger,
                    onOpenSongMixer = {
                    val curr = playbackState.currentTrack
                    val next = playbackState.queue.getOrNull(playbackState.currentIndex + 1)
                    openUniversalMixer(curr, next)
                }
            )
            }
        }

        // YouTube Music Google Account Sign-In Overlay
        AnimatedVisibility(
            visible = showYouTubeSignIn,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            YouTubeSignInScreen(
                isSyncing = isSyncingYt,
                authError = authError,
                onCookiesCaptured = { cookies ->
                    viewModel.onYouTubeCookiesCaptured(cookies) {
                        showYouTubeSignIn = false
                    }
                },
                onSessionCaptured = { payload ->
                    viewModel.onYouTubeSessionCaptured(payload) {
                        showYouTubeSignIn = false
                    }
                },
                onClose = { showYouTubeSignIn = false }
            )
        }

        // In-App Update Liquid Glass Modal
        AnimatedVisibility(
            visible = updateDialogState != null,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f)
        ) {
            updateDialogState?.let { dialogState ->
                InAppUpdateGlassDialog(
                    state = dialogState,
                    accent = accent,
                    onUpdateNow = { viewModel.startInAppUpdate() },
                    onConfirmMobileData = { viewModel.startInAppUpdate(bypassWifiCheck = true) },
                    onCancelDownload = { viewModel.cancelUpdateDownload() },
                    onOpenUnknownSourcesSettings = { viewModel.requestUnknownSourcesSettings() },
                    onLater = { viewModel.dismissUpdateDialogLater() },
                    onSkipVersion = { viewModel.skipCurrentUpdateVersion() }
                )
            }
        }
    }

    // Spotify Playlist Importer Modal Sheet
    if (showSpotifyImport) {
        SpotifyImportSheet(
            importState = spotifyImportState,
            onDismiss = { showSpotifyImport = false },
            onImportUrl = { url -> viewModel.importSpotifyUrl(url) },
            onImportText = { title, text -> viewModel.importSpotifyText(title, text) },
            onOpenPlaylist = { playlistId ->
                navController.navigate(LocalPlaylistRoute(playlistId))
            },
            onReset = { viewModel.resetSpotifyImport() }
        )
    }

    // Track Options Modal Sheet
    optionsTarget?.let { target ->
        val selectedTrack = target.track
        val isLiked by viewModel.observeIsLiked(selectedTrack.videoId).collectAsState(initial = false)
        val isDisliked by viewModel.observeIsDisliked(selectedTrack.videoId).collectAsState(initial = false)
        val isDownloaded by viewModel.observeIsDownloaded(selectedTrack.videoId).collectAsState(initial = false)
        val dlProgress = activeDownloads[selectedTrack.videoId]
        TrackOptionsSheet(
            track = selectedTrack,
            isLiked = isLiked,
            isDisliked = isDisliked,
            isDownloaded = isDownloaded,
            downloadProgress = dlProgress,
            metadataState = trackOptionsMeta,
            canRemoveFromPlaylist = target.playlistId != null,
            canRemoveFromQueue = target.queueIndex != null,
            nowPlayingActions = target.nowPlayingActions,
            onDismiss = { optionsTarget = null },
            onToggleLike = { viewModel.toggleLike(selectedTrack) },
            onToggleDislike = { viewModel.toggleDislike(selectedTrack) },
            onPlayNext = { viewModel.playerController.playNext(selectedTrack) },
            onAddToQueue = { viewModel.playerController.addToQueue(selectedTrack) },
            onToggleDownload = {
                if (isDownloaded) {
                    viewModel.deleteDownload(selectedTrack.videoId)
                } else {
                    viewModel.downloadTrack(selectedTrack)
                }
            },
            onAddToPlaylist = { playlistTargetTrack = selectedTrack },
            onMixWithAnother = {
                openUniversalMixer(trackA = selectedTrack, trackB = null)
            },
            onStartRadio = {
                ensureNotificationPermission()
                viewModel.playerController.playTrackWithSmartQueue(selectedTrack)
            },
            onShowStatsForNerds = { statsTargetTrack = selectedTrack },
            onOpenArtist = { artistName, knownId ->
                viewModel.resolveArtistForNavigation(artistName, knownId) { browseId, title ->
                    isNowPlayingExpanded = false
                    navController.navigate(
                        DetailRoute(
                            browseId = browseId,
                            title = title
                        )
                    )
                }
            },
            onOpenAlbum = { albumId, albumTitle ->
                isNowPlayingExpanded = false
                navController.navigate(
                    DetailRoute(
                        browseId = albumId,
                        title = albumTitle
                    )
                )
            },
            onShare = {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${selectedTrack.title} - ${selectedTrack.artist}")
                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${selectedTrack.videoId}")
                }
                context.startActivity(Intent.createChooser(sendIntent, "Compartir canción"))
            },
            onRemoveFromPlaylist = target.playlistId?.let { plId ->
                { viewModel.removeTrackFromPlaylist(plId, selectedTrack.videoId) }
            },
            onRemoveFromQueue = target.queueIndex?.let { qIdx ->
                { viewModel.playerController.removeQueueItem(qIdx) }
            }
        )
    }

    if (showUniversalMixer) {
        val offlineAndLocal = remember(localTracks, downloadedTracks) {
            (downloadedTracks.map { it.toTrack() } + localTracks).distinctBy { it.videoId }
        }
        UniversalSongMixerSheet(
            initialTrackA = mixerInitialTrackA,
            initialTrackB = mixerInitialTrackB,
            queueTracks = playbackState.queue,
            likedTracks = likedSongs,
            recentTracks = recentTracks,
            localAndOfflineTracks = offlineAndLocal,
            currentPlaybackDurationMs = playbackState.durationMs,
            currentPlayingVideoId = playbackState.currentTrack?.videoId,
            mixerSearchState = mixerSearchState,
            onSearchQueryChange = { viewModel.onMixerSearchQueryChange(it) },
            onSubmitSearch = { viewModel.submitMixerSearch(it) },
            onClearSearch = { viewModel.clearMixerSearch() },
            onDismiss = { showUniversalMixer = false },
            onPreviewTransition = { outT, exitMs, inT, entryMs, overlapMs, curve ->
                ensureNotificationPermission()
                viewModel.previewTransitionPair(outT, exitMs, inT, entryMs, overlapMs, curve)
            },
            onPlayCustomMix = { fragments ->
                ensureNotificationPermission()
                viewModel.playCustomMixFragments(fragments)
            }
        )
    }

    statsTargetTrack?.let { target ->
        val statsForTarget = if (playbackState.statsForNerds.videoId == target.videoId) {
            playbackState.statsForNerds
        } else {
            StatsForNerdsData(
                videoId = target.videoId,
                sourceLabel = if (target.isLocal) "Audio Local" else "Catálogo YouTube Music",
                playbackSpeed = settings.playbackSpeed,
                playbackPitch = settings.playbackPitch
            )
        }
        StatsForNerdsDialog(
            stats = statsForTarget,
            track = target,
            onDismiss = { statsTargetTrack = null }
        )
    }

    // Add To Playlist Modal Sheet
    playlistTargetTrack?.let { target ->
        AddToPlaylistSheet(
            track = target,
            playlists = playlists,
            onDismiss = { playlistTargetTrack = null },
            onSelectPlaylist = { playlistId ->
                viewModel.addTrackToPlaylist(playlistId, target)
            },
            onCreatePlaylistWithTrack = { name ->
                viewModel.createPlaylist(name = name, initialTrack = target)
            }
        )
    }

    if (showVoiceDjSheet) {
        VoiceDjSheet(
            djLiveState = djLiveState,
            selectedVoiceName = settings.djVoiceName,
            availableDeviceVoices = availableDeviceSpanishVoices,
            selectedDeviceVoiceName = settings.djDeviceVoiceName,
            deviceSpeechRate = settings.djDeviceSpeechRate,
            devicePitch = settings.djDevicePitch,
            onSelectVoice = { viewModel.setDjVoiceName(it) },
            onPreviewVoice = { viewModel.previewDjVoice(it) },
            onSelectDeviceVoice = { viewModel.setDjDeviceVoiceName(it) },
            onSetDeviceSpeechRate = { viewModel.setDjDeviceSpeechRate(it) },
            onSetDevicePitch = { viewModel.setDjDevicePitch(it) },
            onPreviewDeviceVoice = { viewModel.previewDeviceDjVoice() },
            onDismiss = { showVoiceDjSheet = false },
            onSubmitPrompt = { prompt ->
                ensureNotificationPermission()
                viewModel.startVoiceDjMix(prompt)
            }
        )
    }
    } // Close ProvideSonoraBackdrop
}

@Composable
private fun GlassBottomTabBar(
    tabs: List<TopLevelTab>,
    isSelected: (Any) -> Boolean,
    onSelect: (Any) -> Unit
) {
    val shape = RoundedCornerShape(30.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .sonoraLiquidGlassSurface(
                shape = shape,
                blurRadius = 20.dp,
                refractionHeight = 11.dp,
                refractionAmount = 18.dp,
                surfaceAlpha = 0.56f
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val selected = isSelected(tab.route)
            val contentColor = if (selected) Color.White else SonoraTextSecondary

            Column(
                modifier = Modifier
                    .weight(1f)
                    .sonoraLiquidGlassPill(
                        shape = RoundedCornerShape(22.dp),
                        selected = selected
                    )
                    .clickable { onSelect(tab.route) }
                    .semantics {
                        this.selected = selected
                        role = Role.Tab
                    }
                    .padding(vertical = 8.dp)
                    .testTag(tab.tag),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = contentColor,
                    modifier = Modifier.size(23.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun InAppUpdateGlassDialog(
    state: UpdateDialogUiState,
    accent: Color,
    onUpdateNow: () -> Unit,
    onConfirmMobileData: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val phase = state.phase
    val canDismissWithBack = phase !is UpdateInstallPhase.Verifying && phase !is UpdateInstallPhase.Installing

    BackHandler(enabled = canDismissWithBack) {
        onLater()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (phase is UpdateInstallPhase.Available ||
                    phase is UpdateInstallPhase.ConfirmMobileData ||
                    phase is UpdateInstallPhase.Error ||
                    phase is UpdateInstallPhase.SignatureMismatch
                ) {
                    onLater()
                }
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .sonoraLiquidGlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    blurRadius = 8.dp,
                    surfaceAlpha = 0.72f,
                    fallbackAlphaTop = 0.72f,
                    fallbackAlphaBottom = 0.72f
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(22.dp)
                .testTag("in_app_update_glass_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompositionLocalProvider(LocalSonoraBackdrop provides null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nueva versión disponible",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = SonoraTextPrimary
                        )
                        Text(
                            text = "Versión ${state.release.tagName} • Actual v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonoraTextSecondary
                        )
                    }
                }

                val notesText = state.release.notes.trim().ifBlank {
                    "Mejoras de rendimiento, estabilidad y reproducción."
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = notesText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonoraTextSecondary
                    )
                }

                when (phase) {
                    UpdateInstallPhase.Available -> {
                        Button(
                            onClick = onUpdateNow,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_dialog_update_now")
                        ) {
                            Text("Actualizar ahora", fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("update_dialog_later")
                            ) {
                                Text("Más tarde", color = SonoraTextPrimary)
                            }
                            TextButton(
                                onClick = onSkipVersion,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("update_dialog_skip")
                            ) {
                                Text("Omitir esta versión", color = SonoraTextSecondary, maxLines = 1)
                            }
                        }
                    }

                    UpdateInstallPhase.ConfirmMobileData -> {
                        Text(
                            text = "No estás conectado a Wi-Fi. ¿Deseas descargar la actualización usando datos móviles?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cancelar", color = SonoraTextPrimary)
                            }
                            Button(
                                onClick = onConfirmMobileData,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Continuar con datos")
                            }
                        }
                    }

                    is UpdateInstallPhase.Downloading -> {
                        if (phase.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { phase.progress },
                                color = accent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            val downloadedMb = phase.downloadedBytes / (1024f * 1024f)
                            val totalMb = phase.totalBytes / (1024f * 1024f)
                            val pct = (phase.progress * 100).toInt().coerceIn(0, 100)
                            Text(
                                text = String.format("Descargando... %d%% (%.1f / %.1f MB)", pct, downloadedMb, totalMb),
                                style = MaterialTheme.typography.bodySmall,
                                color = SonoraTextSecondary
                            )
                        } else {
                            LinearProgressIndicator(
                                color = accent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            val downloadedMb = phase.downloadedBytes / (1024f * 1024f)
                            Text(
                                text = String.format("Descargando... %.1f MB", downloadedMb),
                                style = MaterialTheme.typography.bodySmall,
                                color = SonoraTextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelDownload,
                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Cancelar descarga", color = SonoraTextPrimary)
                        }
                    }

                    UpdateInstallPhase.Verifying -> {
                        LinearProgressIndicator(
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Verificando integridad y firma del paquete...",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonoraTextSecondary
                        )
                    }

                    UpdateInstallPhase.NeedsUnknownSourcesPermission -> {
                        Text(
                            text = "Sonora necesita permiso para instalar aplicaciones y aplicar la actualización.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Más tarde", color = SonoraTextPrimary)
                            }
                            Button(
                                onClick = onOpenUnknownSourcesSettings,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Permitir")
                            }
                        }
                    }

                    UpdateInstallPhase.Installing,
                    UpdateInstallPhase.AwaitingSystemConfirm -> {
                        LinearProgressIndicator(
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = if (phase is UpdateInstallPhase.AwaitingSystemConfirm) {
                                "Confirma la instalación en la ventana de Android..."
                            } else {
                                "Preparando sesión de instalación..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SonoraTextSecondary
                        )
                    }

                    is UpdateInstallPhase.SignatureMismatch -> {
                        Text(
                            text = "La firma no coincide, instálala manualmente desde GitHub",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cerrar", color = SonoraTextPrimary)
                            }
                            Button(
                                onClick = { runCatching { uriHandler.openUri(phase.releaseUrl) } },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Abrir GitHub")
                            }
                        }
                    }

                    is UpdateInstallPhase.Error -> {
                        Text(
                            text = phase.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cerrar", color = SonoraTextPrimary)
                            }
                            if (phase.allowRetry) {
                                Button(
                                    onClick = onUpdateNow,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
