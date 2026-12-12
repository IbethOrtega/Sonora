package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccountSessionEntity
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HomeFeedCacheStore
import com.example.data.local.LocalMusicRepository
import com.example.data.local.PlaylistEntity
import com.example.data.local.SonoraPreferences
import com.example.data.local.UpdatePrefs
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.InAppUpdateInstallBus
import com.example.data.network.IntegrationsManager
import com.example.data.network.PlaybackTestPingResult
import com.example.data.network.PlaybackTracker
import com.example.data.network.PlaybackTrackerDiagnostics
import com.example.data.repository.BackupManager
import com.example.data.repository.MusicRepository
import com.example.data.repository.OfflineDownloadManager
import com.example.data.repository.YouTubeSyncDiagnostics
import com.example.model.AccentPreset
import com.example.model.AppIconVariant
import com.example.model.ArtistCredit
import com.example.model.AudioQuality
import com.example.model.BrowseCard
import com.example.model.BrowseDetail
import com.example.model.CardSurfaceStyle
import com.example.model.CustomMixFragment
import com.example.model.DetailedStatsSummary
import com.example.model.EqPreset
import com.example.model.GitHubReleaseInfo
import com.example.model.GlassStyle
import com.example.model.HistoryDayGroup
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.ListeningStatsSummary
import com.example.model.MoodCategory
import com.example.model.PlayerBackdropStyle
import com.example.model.PlaylistTransitionSpec
import com.example.model.QueueMoodFilter
import com.example.model.SearchFilter
import com.example.model.SearchResults
import com.example.model.SonoraSettings
import com.example.model.SpotifyImportState
import com.example.model.StatsPeriod
import com.example.model.ThemeMode
import com.example.model.Track
import com.example.model.TransitionCurveType
import com.example.model.YouTubeAuthSessionPayload
import com.example.model.splitArtistNames
import com.example.player.PlaybackUiState
import com.example.player.PlayerController
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ExploreUiData(
    val shelves: List<HomeShelf>,
    val moods: List<MoodCategory>
)

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val results: SearchResults? = null,
    val error: String? = null
)

data class MixerSearchState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<Track> = emptyList(),
    val error: String? = null
)

sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data class UpToDate(val currentVersion: String) : UpdateCheckUiState
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckUiState
    data class Error(val message: String) : UpdateCheckUiState
}

sealed interface UpdateInstallPhase {
    data object Available : UpdateInstallPhase
    data object ConfirmMobileData : UpdateInstallPhase
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateInstallPhase
    data object Verifying : UpdateInstallPhase
    data object NeedsUnknownSourcesPermission : UpdateInstallPhase
    data object Installing : UpdateInstallPhase
    data object AwaitingSystemConfirm : UpdateInstallPhase
    data class SignatureMismatch(val releaseUrl: String) : UpdateInstallPhase
    data class Error(val message: String, val allowRetry: Boolean = true) : UpdateInstallPhase
}

data class UpdateDialogUiState(
    val release: GitHubReleaseInfo,
    val expectedSha256: String? = null,
    val expectedSizeBytes: Long = 0L,
    val phase: UpdateInstallPhase = UpdateInstallPhase.Available
)

data class TrackOptionsMetadataState(
    val videoId: String = "",
    val isResolving: Boolean = false,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artists: List<ArtistCredit> = emptyList()
)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SonoraViewModel(
    private val repository: MusicRepository,
    val playerController: PlayerController,
    private val preferences: SonoraPreferences,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val backupManager: BackupManager,
    private val updateChecker: GitHubUpdateChecker,
    private val localMusicRepository: LocalMusicRepository,
    private val integrationsManager: IntegrationsManager,
    private val playbackTracker: PlaybackTracker? = null,
    private val homeFeedCacheStore: HomeFeedCacheStore? = null
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playerController.state
    val positionMsFlow: StateFlow<Long> = playerController.positionMsFlow
    val sleepTimerRemainingSec: StateFlow<Int?> = playerController.sleepTimerRemainingSec
    val sleepAfterCurrentTrack: StateFlow<Boolean> = playerController.sleepAfterCurrentTrack
    val activeDownloads: StateFlow<Map<String, Float>> = offlineDownloadManager.activeDownloads

    // Initial value is in-memory default so init never performs a blocking main-thread disk read.
    val settings: StateFlow<SonoraSettings> = preferences.settingsFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            SonoraSettings()
        )

    val localTracks: StateFlow<List<Track>> = localMusicRepository.observeLocalTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningStats: StateFlow<ListeningStatsSummary> = repository.observeListeningStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    val listeningHistory: StateFlow<List<HistoryDayGroup>> = repository.observeListeningHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hasMoreYouTubeHistory: StateFlow<Boolean> = repository.hasMoreYouTubeHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isLoadingMoreHistory: StateFlow<Boolean> = repository.isLoadingMoreHistory

    private val _statsPeriod = MutableStateFlow(StatsPeriod.ALL)
    val statsPeriod: StateFlow<StatsPeriod> = _statsPeriod.asStateFlow()

    val replayStats: StateFlow<ListeningStatsSummary> = _statsPeriod
        .flatMapLatest { period -> repository.observeReplayStats(period) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    private val _detailedStatsPeriod = MutableStateFlow(StatsPeriod.MONTH)
    val detailedStatsPeriod: StateFlow<StatsPeriod> = _detailedStatsPeriod.asStateFlow()

    val detailedStats: StateFlow<DetailedStatsSummary> = _detailedStatsPeriod
        .flatMapLatest { period -> repository.observeDetailedStats(period) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailedStatsSummary())

    private val _isScanningLocal = MutableStateFlow(false)
    val isScanningLocal: StateFlow<Boolean> = _isScanningLocal.asStateFlow()

    private val _exploreState = MutableStateFlow<UiState<ExploreUiData>>(UiState.Loading)
    val exploreState: StateFlow<UiState<ExploreUiData>> = _exploreState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _mixerSearchState = MutableStateFlow(MixerSearchState())
    val mixerSearchState: StateFlow<MixerSearchState> = _mixerSearchState.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<BrowseDetail>>(UiState.Loading)
    val detailState: StateFlow<UiState<BrowseDetail>> = _detailState.asStateFlow()

    val accountSession: StateFlow<AccountSessionEntity?> = repository.observeAccountSession()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _ytPlaylists = MutableStateFlow<List<BrowseCard>>(emptyList())
    val ytPlaylists: StateFlow<List<BrowseCard>> = _ytPlaylists.asStateFlow()

    private val _ytSavedCollections = MutableStateFlow<List<BrowseCard>>(emptyList())
    val ytSavedCollections: StateFlow<List<BrowseCard>> = _ytSavedCollections.asStateFlow()

    val ytLikedSongs: StateFlow<List<Track>> = repository.observeYtLikedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ytLibraryArtists = MutableStateFlow<List<BrowseCard>>(emptyList())
    val ytLibraryArtists: StateFlow<List<BrowseCard>> = _ytLibraryArtists.asStateFlow()

    private val _ytUploadedSongs = MutableStateFlow<List<Track>>(emptyList())
    val ytUploadedSongs: StateFlow<List<Track>> = _ytUploadedSongs.asStateFlow()

    private val _isSyncingYt = MutableStateFlow(false)
    val isSyncingYt: StateFlow<Boolean> = _isSyncingYt.asStateFlow()

    private val _ytSyncError = MutableStateFlow<String?>(null)
    val ytSyncError: StateFlow<String?> = _ytSyncError.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _spotifyImportState = MutableStateFlow<SpotifyImportState>(SpotifyImportState.Idle)
    val spotifyImportState: StateFlow<SpotifyImportState> = _spotifyImportState.asStateFlow()

    val updatePrefs: StateFlow<UpdatePrefs> = preferences.updatePrefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UpdatePrefs())

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    data class UiNoticeAction(
        val label: String,
        val onAction: () -> Unit
    )

    private val _uiNoticeAction = MutableStateFlow<UiNoticeAction?>(null)
    val uiNoticeAction: StateFlow<UiNoticeAction?> = _uiNoticeAction.asStateFlow()

    private val _trackOptionsMetadata = MutableStateFlow(TrackOptionsMetadataState())
    val trackOptionsMetadata: StateFlow<TrackOptionsMetadataState> = _trackOptionsMetadata.asStateFlow()

    val likedSongs: StateFlow<List<Track>> = repository.observeLikedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedTracks: StateFlow<List<DownloadedTrackEntity>> = repository.observeDownloadedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.observeRecentTracks()
        .debounce(400L)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedTracks: StateFlow<List<Track>> = repository.observeMostPlayedTracks()
        .debounce(400L)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedCollections: StateFlow<List<BrowseCard>> = repository.observeSavedCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<String>> = repository.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLikedSongs: StateFlow<List<Track>> = repository.observeAllLikedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedCount: StateFlow<Int> = allLikedSongs
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val youtubeSyncDiagnostics: StateFlow<YouTubeSyncDiagnostics> = repository.syncDiagnostics

    val pendingLikeOpsCount: StateFlow<Int> = repository.pendingLikeOpsCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingDislikeOpsCount: StateFlow<Int> = repository.pendingDislikeOpsCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val playbackTrackerDiagnostics: StateFlow<PlaybackTrackerDiagnostics> =
        playbackTracker?.diagnostics ?: MutableStateFlow(PlaybackTrackerDiagnostics()).asStateFlow()

    val transitionDiagnostics: StateFlow<List<com.example.player.TransitionDiagnosticEntry>> =
        com.example.player.SonoraPlaybackBridge.transitionDiagnostics

    private val homeCoordinator = HomeFeedCoordinator(
        scope = viewModelScope,
        repository = repository,
        homeFeedCacheStore = homeFeedCacheStore,
        recentTracksProvider = { recentTracks.value },
        mostPlayedTracksProvider = { mostPlayedTracks.value },
        allLikedSongsProvider = { allLikedSongs.value },
        isSignedInProvider = { accountSession.value != null },
        onSyncYouTube = { performYouTubeSync() }
    )

    private val updateCoordinator = InAppUpdateCoordinator(
        scope = viewModelScope,
        preferences = preferences,
        updateChecker = updateChecker,
        updatePrefsFlow = updatePrefs
    )

    val homeState: StateFlow<UiState<List<HomeShelf>>> = homeCoordinator.homeState
    val homeChips: StateFlow<List<HomeFilterChip>> = homeCoordinator.homeChips
    val homeFeedReady: StateFlow<Boolean> = homeCoordinator.homeFeedReady
    val isRefreshingHome: StateFlow<Boolean> = homeCoordinator.isRefreshingHome
    val personalizedShelves: StateFlow<List<HomeShelf>> = homeCoordinator.personalizedShelves
    val suggestedSongSet: StateFlow<List<Track>> = homeCoordinator.suggestedSongSet
    val homeRefreshError: StateFlow<String?> = homeCoordinator.homeRefreshError

    val updateCheckState: StateFlow<UpdateCheckUiState> = updateCoordinator.updateCheckState
    val updateDialogState: StateFlow<UpdateDialogUiState?> = updateCoordinator.updateDialogState
    val openUnknownSourcesNonce: StateFlow<Long> = updateCoordinator.openUnknownSourcesNonce

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null
    private var mixerSearchJob: Job? = null
    private var detailJob: Job? = null
    private var importJob: Job? = null
    private var trackOptionsMetadataJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { s ->
                repository.audioOnlyPreference = s.audioOnlyPreference
            }
        }

        viewModelScope.launch {
            InAppUpdateInstallBus.events.collect { event ->
                updateCoordinator.handleInstallBusEvent(event)
            }
        }

        viewModelScope.launch {
            repository.likeQueuedNotices.collect { msg ->
                showNotice(msg)
            }
        }

        // Exponential backoff processor for pending YT Music like/unlike/dislike operations
        viewModelScope.launch {
            combine(
                accountSession,
                pendingLikeOpsCount,
                pendingDislikeOpsCount
            ) { session, likeCount, dislikeCount ->
                (session != null) to (likeCount + dislikeCount)
            }.distinctUntilChanged().collect { (signedIn, count) ->
                if (!signedIn || count <= 0) return@collect
                while (accountSession.value != null) {
                    repository.processPendingLikeOps()
                    repository.processPendingDislikeOps()
                    val nextDelay = listOfNotNull(
                        repository.getNextPendingLikeRetryDelayMs(),
                        repository.getNextPendingDislikeRetryDelayMs()
                    ).minOrNull() ?: break
                    delay(nextDelay)
                }
            }
        }

        // Periodic silent YT Music history & likes sync every 15 minutes while active
        viewModelScope.launch {
            while (true) {
                delay(15L * 60_000L)
                if (accountSession.value != null) {
                    performSilentBackgroundYtSync(refreshHomeIfUpdated = true)
                }
            }
        }

        // Phase 1 (Immediate): Paint cached Home immediately + restore session + load Home feed
        viewModelScope.launch {
            val hadCache = homeCoordinator.restoreFromPersistentCache()
            val recentsJob = launch {
                repository.observeRecentTracks().first()
                if (!hadCache) homeCoordinator.markHomeReady()
            }
            if (!hadCache) {
                launch {
                    withTimeoutOrNull(1_500L) {
                        combine(homeCoordinator.homeState) { array ->
                            array[0] !is UiState.Loading
                        }.first { it }
                    }
                    recentsJob.cancel()
                    homeCoordinator.markHomeReady()
                }
            } else {
                recentsJob.cancel()
            }

            val session = repository.restoreSessionOnStartup()
            homeCoordinator.loadHome()

            // Stagger heavy non-critical tasks so first frame & Home interaction stay 60fps
            launch {
                delay(1_200L)
                runCatching { repository.warmupResolvers() }
            }
            if (session != null) {
                launch {
                    delay(1_800L)
                    performYouTubeSync()
                    performSilentHistoryPaginationRefresh()
                }
            }
            launch {
                delay(2_400L)
                loadExplore()
            }
            launch {
                delay(3_000L)
                updateCoordinator.cleanupCachedApksAndMaybeCheckOnLaunch()
            }
        }

        viewModelScope.launch {
            combine(
                repository.observeRecentTracks(),
                repository.observeMostPlayedTracks(),
                allLikedSongs
            ) { recent, mostPlayed, combinedLiked ->
                Triple(recent, mostPlayed, combinedLiked)
            }
                .debounce(400L)
                .distinctUntilChanged { old, new ->
                    old.first.take(12).map { it.videoId } == new.first.take(12).map { it.videoId } &&
                        old.second.take(3).map { it.videoId } == new.second.take(3).map { it.videoId } &&
                        old.third.size == new.third.size &&
                        old.third.firstOrNull()?.videoId == new.third.firstOrNull()?.videoId
                }
                .collect { (recent, mostPlayed, combinedLiked) ->
                    if (recent.isNotEmpty() || mostPlayed.isNotEmpty() || combinedLiked.isNotEmpty()) {
                        homeCoordinator.refreshPersonalizedRecommendations(recent, mostPlayed, combinedLiked)
                    } else {
                        homeCoordinator.clearPersonalized()
                    }
                }
        }
    }

    private fun showNotice(message: String, action: UiNoticeAction? = null) {
        _uiNoticeAction.value = action
        _uiNotice.value = message
    }

    fun dismissNotice() {
        _uiNotice.value = null
        _uiNoticeAction.value = null
    }

    fun dismissHomeError() = homeCoordinator.dismissHomeError()

    fun startQuickMoodRadio(query: String, label: String = "Radio") {
        viewModelScope.launch {
            val results = repository.search(query, SearchFilter.SONGS).getOrNull()
            val seed = results?.songs?.firstOrNull()
            if (seed != null) {
                playerController.playTrackWithSmartQueue(
                    track = seed,
                    origin = com.example.model.PlaybackOrigin(label = label, tabRoute = "radio")
                )
            } else {
                _uiNotice.value = "No se pudo iniciar la estación ahora."
            }
        }
    }

    fun downloadTrack(track: Track) {
        val wifiOnly = settings.value.wifiOnlyDownloads
        _uiNotice.value = "Descargando ${track.title}..."
        offlineDownloadManager.launchDownload(track, wifiOnly) { res ->
            res.onSuccess {
                _uiNotice.value = "${track.title} guardada sin conexión"
            }.onFailure { err ->
                _uiNotice.value = err.localizedMessage ?: "No se pudo descargar esta canción."
            }
        }
    }

    fun deleteDownload(videoId: String) {
        viewModelScope.launch {
            offlineDownloadManager.deleteDownload(videoId)
            _uiNotice.value = "Descarga eliminada"
        }
    }

    fun clearAllDownloads() {
        viewModelScope.launch {
            offlineDownloadManager.clearAllDownloads()
            _uiNotice.value = "Descargas offline eliminadas"
        }
    }

    fun observeIsDownloaded(videoId: String): Flow<Boolean> = repository.observeIsDownloaded(videoId)

    fun exportLibraryBackup(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            backupManager.exportToUri(uri)
                .onSuccess { count -> onResult("Respaldo exportado ($count canciones guardadas)") }
                .onFailure { err -> onResult(err.localizedMessage ?: "Error al exportar el respaldo") }
        }
    }

    fun importLibraryBackup(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            backupManager.importFromUri(uri)
                .onSuccess { (likes, pls) -> onResult("Importados $likes me gusta y $pls playlists") }
                .onFailure { err -> onResult(err.localizedMessage ?: "El archivo de respaldo no es válido") }
        }
    }

    // --- In-App Update Delegates ---
    fun maybeCheckForUpdatesOnLaunch() = updateCoordinator.maybeCheckForUpdatesOnLaunch()
    fun checkForUpdates() = updateCoordinator.checkForUpdates()
    fun openUpdateDialog() = updateCoordinator.openUpdateDialog()
    fun dismissUpdateDialogLater() = updateCoordinator.dismissUpdateDialogLater()
    fun skipCurrentUpdateVersion() = updateCoordinator.skipCurrentUpdateVersion()
    fun startInAppUpdate(bypassWifiCheck: Boolean = false) = updateCoordinator.startInAppUpdate(bypassWifiCheck)
    fun proceedWithInstallIfPermitted(autoPromptSettings: Boolean = true) =
        updateCoordinator.proceedWithInstallIfPermitted(autoPromptSettings)
    fun requestUnknownSourcesSettings() = updateCoordinator.requestUnknownSourcesSettings()
    fun onReturnedFromUnknownSourcesSettings() = updateCoordinator.onReturnedFromUnknownSourcesSettings()
    fun cancelUpdateDownload(closeDialog: Boolean = false) = updateCoordinator.cancelUpdateDownload(closeDialog)
    fun setAutoCheckUpdates(enabled: Boolean) { viewModelScope.launch { preferences.setAutoCheckUpdates(enabled) } }
    fun setUpdateWifiOnly(enabled: Boolean) { viewModelScope.launch { preferences.setUpdateWifiOnly(enabled) } }

    // --- YouTube Account & Sync ---
    fun onYouTubeCookiesCaptured(cookies: String, onSuccess: () -> Unit) {
        onYouTubeSessionCaptured(YouTubeAuthSessionPayload(cookies = cookies), onSuccess)
    }

    fun onYouTubeSessionCaptured(payload: YouTubeAuthSessionPayload, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isSyncingYt.value = true
            _authError.value = null
            _ytSyncError.value = null
            repository.connectYouTubeAccount(payload)
                .onSuccess {
                    performYouTubeSync()
                    loadHome()
                    onSuccess()
                }
                .onFailure { err ->
                    _authError.value = err.localizedMessage ?: "No se pudo validar la sesión de Google."
                    _isSyncingYt.value = false
                }
        }
    }

    private suspend fun performYouTubeSync() {
        _isSyncingYt.value = true
        _ytSyncError.value = null
        repository.syncYouTubeLibrary()
            .onSuccess { synced ->
                _ytPlaylists.value = synced.playlists
                _ytSavedCollections.value = synced.savedCollections
                _ytLibraryArtists.value = synced.artists
                _ytUploadedSongs.value = synced.uploadedSongs
                val now = System.currentTimeMillis()
                preferences.setLastYtHistorySyncMs(now)
                preferences.setLastYtLikesSyncMs(now)
                val seeds = synced.historyTracks.ifEmpty { recentTracks.value }
                val mostPlayed = mostPlayedTracks.value
                val liked = allLikedSongs.value.ifEmpty { synced.likedSongs }
                if (seeds.isNotEmpty() || mostPlayed.isNotEmpty() || liked.isNotEmpty()) {
                    homeCoordinator.refreshPersonalizedRecommendations(seeds, mostPlayed, liked)
                }
            }
            .onFailure { err ->
                _ytSyncError.value = err.localizedMessage ?: "No se pudo sincronizar tu cuenta de YouTube Music."
            }
        _isSyncingYt.value = false
    }

    private suspend fun performSilentHistoryPaginationRefresh() {
        repository.syncYouTubeHistoryOnly(maxPages = 3).onSuccess { res ->
            preferences.setLastYtHistorySyncMs(res.syncedAtMs)
        }
    }

    private suspend fun performSilentBackgroundYtSync(refreshHomeIfUpdated: Boolean) {
        if (accountSession.value == null) return
        val historyRes = repository.syncYouTubeHistoryOnly(maxPages = 3)
        historyRes.onSuccess { res ->
            preferences.setLastYtHistorySyncMs(res.syncedAtMs)
            if (refreshHomeIfUpdated && res.insertedOrUpdatedCount > 0) {
                homeCoordinator.refreshFromBackgroundHistoryUpdate()
            }
        }
        repository.syncYouTubeLikesOnly().onSuccess {
            preferences.setLastYtLikesSyncMs(System.currentTimeMillis())
        }
    }

    fun syncYouTubeLibrary() {
        viewModelScope.launch { performYouTubeSync() }
    }

    fun signOutYouTube() {
        viewModelScope.launch {
            repository.disconnectYouTubeAccount()
            _ytPlaylists.value = emptyList()
            _ytSavedCollections.value = emptyList()
            _ytLibraryArtists.value = emptyList()
            _ytUploadedSongs.value = emptyList()
            _ytSyncError.value = null
            loadHome()
        }
    }

    fun importSpotifyUrl(url: String) {
        if (url.isBlank()) return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            repository.importSpotifyUrl(url).collect { progress ->
                _spotifyImportState.value = progress
            }
        }
    }

    fun importSpotifyText(playlistName: String, rawText: String) {
        if (rawText.isBlank()) return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            repository.importSpotifyText(playlistName, rawText).collect { progress ->
                _spotifyImportState.value = progress
            }
        }
    }

    fun resetSpotifyImport() {
        importJob?.cancel()
        _spotifyImportState.value = SpotifyImportState.Idle
    }

    fun onAppForegrounded() {
        val now = System.currentTimeMillis()
        if (accountSession.value != null) {
            viewModelScope.launch {
                val lastHistory = preferences.getLastYtHistorySyncMs()
                if (now - lastHistory >= 15L * 60_000L || lastHistory == 0L) {
                    performSilentBackgroundYtSync(refreshHomeIfUpdated = true)
                } else {
                    repository.processPendingLikeOps(includeExhausted = true)
                    repository.processPendingDislikeOps(includeExhausted = true)
                }
            }
        }
        if (homeCoordinator.hasStaleHome(now)) {
            refreshHomeFeed(silent = true)
        }
        maybeCheckForUpdatesOnLaunch()
    }

    fun loadHome() = homeCoordinator.loadHome()
    fun selectHomeChip(chip: HomeFilterChip) = homeCoordinator.selectHomeChip(chip)
    fun refreshHomeFeed(silent: Boolean = false) = homeCoordinator.refreshHomeFeed(silent)

    fun loadExplore() {
        viewModelScope.launch {
            if (_exploreState.value !is UiState.Success) {
                _exploreState.value = UiState.Loading
            }
            repository.getExploreData()
                .onSuccess { (shelves, moods) ->
                    _exploreState.value = UiState.Success(ExploreUiData(shelves, moods))
                }
                .onFailure { err ->
                    if (_exploreState.value !is UiState.Success) {
                        _exploreState.value = UiState.Error(err.localizedMessage ?: "Error al cargar Explorar.")
                    }
                }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchState.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        if (newQuery.isBlank()) {
            _searchState.update { it.copy(suggestions = emptyList(), results = null, error = null) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(280L)
            val list = repository.getSearchSuggestions(newQuery)
            _searchState.update { it.copy(suggestions = list) }
        }
    }

    fun onSearchFilterChange(filter: SearchFilter) {
        _searchState.update { it.copy(filter = filter) }
        val currentQuery = _searchState.value.query
        if (currentQuery.isNotBlank()) {
            submitSearch(currentQuery, filter)
        }
    }

    fun submitSearch(queryOverride: String? = null, filterOverride: SearchFilter? = null) {
        val q = (queryOverride ?: _searchState.value.query).trim()
        val f = filterOverride ?: _searchState.value.filter
        if (q.isBlank()) return
        searchJob?.cancel()
        _searchState.update { it.copy(query = q, isSearching = true, error = null, suggestions = emptyList()) }
        searchJob = viewModelScope.launch {
            repository.search(q, f)
                .onSuccess { results ->
                    _searchState.update { it.copy(isSearching = false, results = results) }
                }
                .onFailure { err ->
                    _searchState.update {
                        it.copy(isSearching = false, error = err.localizedMessage ?: "No se pudo completar la búsqueda.")
                    }
                }
        }
    }

    fun onMixerSearchQueryChange(newQuery: String) {
        val trimmed = newQuery.trim()
        _mixerSearchState.update { it.copy(query = newQuery, error = null) }
        mixerSearchJob?.cancel()
        if (trimmed.length < 2) {
            _mixerSearchState.update { it.copy(isSearching = false, results = emptyList(), error = null) }
            return
        }
        mixerSearchJob = viewModelScope.launch {
            delay(360L)
            executeMixerSearch(trimmed)
        }
    }

    fun submitMixerSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _mixerSearchState.value.query).trim()
        if (q.isBlank()) return
        mixerSearchJob?.cancel()
        _mixerSearchState.update { it.copy(query = q, isSearching = true, error = null) }
        mixerSearchJob = viewModelScope.launch {
            executeMixerSearch(q)
        }
    }

    private suspend fun executeMixerSearch(query: String) {
        _mixerSearchState.update { it.copy(isSearching = true, error = null) }
        val songResults = repository.search(query, SearchFilter.SONGS).getOrNull()?.songs.orEmpty()
        val combined = if (songResults.isNotEmpty()) {
            songResults
        } else {
            val allFallback = repository.search(query, SearchFilter.ALL)
            allFallback.onFailure { err ->
                _mixerSearchState.update {
                    it.copy(
                        isSearching = false,
                        results = emptyList(),
                        error = err.localizedMessage ?: "No se pudieron buscar canciones."
                    )
                }
                return
            }
            allFallback.getOrNull()?.songs.orEmpty().distinctBy { it.videoId }
        }
        _mixerSearchState.update {
            it.copy(
                isSearching = false,
                results = combined,
                error = if (combined.isEmpty()) "No encontramos canciones para \"$query\"" else null
            )
        }
    }

    fun clearMixerSearch() {
        mixerSearchJob?.cancel()
        _mixerSearchState.value = MixerSearchState()
    }

    fun deleteSearchHistory(query: String) {
        viewModelScope.launch { repository.deleteSearchHistory(query) }
    }

    fun loadDetail(browseId: String, params: String? = null) {
        detailJob?.cancel()
        _detailState.value = UiState.Loading
        detailJob = viewModelScope.launch {
            repository.getBrowseDetail(browseId, params)
                .onSuccess { detail -> _detailState.value = UiState.Success(detail) }
                .onFailure { err ->
                    _detailState.value = UiState.Error(err.localizedMessage ?: "No se pudo abrir esta colección.")
                }
        }
    }

    fun resolveMetadataForTrackOptions(track: Track) {
        trackOptionsMetadataJob?.cancel()
        if (track.isLocal || track.videoId.isBlank() || track.videoId.startsWith("local_")) {
            _trackOptionsMetadata.value = TrackOptionsMetadataState(
                videoId = track.videoId,
                isResolving = false
            )
            return
        }
        val splitNames = splitArtistNames(track.artist)
        val initialCredits = splitNames.mapIndexed { idx, name ->
            ArtistCredit(name = name, browseId = if (idx == 0) track.artistId else null)
        }
        val needsLookup = track.artistId.isNullOrBlank() ||
            track.albumId.isNullOrBlank() ||
            splitNames.size > 1

        _trackOptionsMetadata.value = TrackOptionsMetadataState(
            videoId = track.videoId,
            isResolving = needsLookup,
            artistId = track.artistId,
            album = track.album,
            albumId = track.albumId,
            artists = initialCredits
        )
        if (!needsLookup) return

        trackOptionsMetadataJob = viewModelScope.launch {
            val resolved = runCatching { repository.resolveTrackMetadata(track) }.getOrNull()
            if (_trackOptionsMetadata.value.videoId != track.videoId) return@launch
            if (resolved != null) {
                _trackOptionsMetadata.value = TrackOptionsMetadataState(
                    videoId = track.videoId,
                    isResolving = false,
                    artistId = resolved.artistId,
                    album = resolved.album,
                    albumId = resolved.albumId,
                    artists = resolved.artists.ifEmpty { initialCredits }
                )
                playerController.updateTrackMetadata(resolved)
            } else {
                _trackOptionsMetadata.update { it.copy(isResolving = false) }
            }
        }
    }

    fun resolveArtistForNavigation(
        artistName: String,
        knownBrowseId: String?,
        onResolved: (browseId: String, title: String) -> Unit
    ) {
        val cleanId = knownBrowseId?.takeIf { it.isNotBlank() }
        if (cleanId != null) {
            onResolved(cleanId, artistName)
            return
        }
        viewModelScope.launch {
            val found = repository.resolveArtistBrowseId(artistName)
            if (!found.isNullOrBlank()) {
                onResolved(found, artistName)
            } else {
                _uiNotice.value = "No se encontró el perfil de $artistName"
            }
        }
    }

    fun resolveAlbumForNavigation(
        track: Track,
        onResolved: (browseId: String, title: String) -> Unit
    ) {
        val knownAlbumId = track.albumId?.takeIf { it.isNotBlank() }
        if (knownAlbumId != null) {
            onResolved(knownAlbumId, track.album?.takeIf { it.isNotBlank() } ?: track.title)
            return
        }
        if (track.isLocal || track.videoId.isBlank() || track.videoId.startsWith("local_")) {
            _uiNotice.value = "Sin página de álbum para pista local"
            return
        }
        viewModelScope.launch {
            val resolved = runCatching { repository.resolveTrackMetadata(track) }.getOrNull()
            val albumId = resolved?.albumId?.takeIf { it.isNotBlank() }
            if (albumId != null) {
                playerController.updateTrackMetadata(resolved)
                onResolved(albumId, resolved.album?.takeIf { it.isNotBlank() } ?: track.title)
            } else {
                _uiNotice.value = "No se encontró el álbum de ${track.title}"
            }
        }
    }

    fun observeIsLiked(videoId: String): Flow<Boolean> = repository.observeIsLiked(videoId)
    fun observeIsDisliked(videoId: String): Flow<Boolean> = repository.observeIsDisliked(videoId)

    fun toggleLike(track: Track) {
        viewModelScope.launch { repository.toggleLike(track) }
    }

    fun toggleDislike(track: Track) {
        viewModelScope.launch {
            val wasLiked = repository.isLikedOnce(track.videoId)
            val nowDisliked = repository.toggleDislike(track)
            if (nowDisliked) {
                playerController.removeUpcomingTrackById(track.videoId)
                showNotice(
                    message = "No me gusta guardado",
                    action = UiNoticeAction(label = "Deshacer") {
                        viewModelScope.launch {
                            repository.setDislikeStatus(track, disliked = false)
                            if (wasLiked) {
                                repository.setLikeStatus(track, liked = true)
                            }
                            showNotice("Acción deshecha")
                        }
                    }
                )
            } else {
                showNotice(
                    message = "Quitado de No me gusta",
                    action = UiNoticeAction(label = "Deshacer") {
                        viewModelScope.launch {
                            repository.setDislikeStatus(track, disliked = true)
                            playerController.removeUpcomingTrackById(track.videoId)
                            showNotice("Acción deshecha")
                        }
                    }
                )
            }
        }
    }

    fun observeIsCollectionSaved(browseId: String): Flow<Boolean> = repository.observeIsCollectionSaved(browseId)
    fun toggleSaveCollection(card: BrowseCard, currentlySaved: Boolean) {
        viewModelScope.launch { repository.toggleSaveCollection(card, currentlySaved) }
    }

    fun createPlaylist(name: String, description: String = "", initialTrack: Track? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description)
            if (initialTrack != null) {
                repository.addTrackToPlaylist(id, initialTrack)
            }
        }
    }

    fun deletePlaylist(playlistId: Long) { viewModelScope.launch { repository.deletePlaylist(playlistId) } }
    fun addTrackToPlaylist(playlistId: Long, track: Track) { viewModelScope.launch { repository.addTrackToPlaylist(playlistId, track) } }
    fun removeTrackFromPlaylist(playlistId: Long, videoId: String) { viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, videoId) } }

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = repository.observePlaylist(playlistId)
    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> = repository.observePlaylistTracks(playlistId)
    fun observePlaylistTrackCount(playlistId: Long): Flow<Int> = repository.observePlaylistTrackCount(playlistId)
    fun observePlaylistTransitions(playlistId: Long): Flow<List<PlaylistTransitionSpec>> = repository.observePlaylistTransitions(playlistId)

    fun savePlaylistTransition(spec: PlaylistTransitionSpec) {
        viewModelScope.launch {
            repository.savePlaylistTransition(spec)
            _uiNotice.value = "Transición guardada (${spec.crossfadeMs / 1000}s)"
        }
    }

    fun deletePlaylistTransition(playlistId: Long, fromVideoId: String, toVideoId: String) {
        viewModelScope.launch { repository.deletePlaylistTransition(playlistId, fromVideoId, toVideoId) }
    }

    fun playPlaylistWithTransitions(tracks: List<Track>, startIndex: Int = 0, playlistId: Long) =
        playerController.playPlaylistWithTransitions(tracks, startIndex, playlistId)

    fun playCustomMixFragments(fragments: List<CustomMixFragment>) =
        playerController.playCustomMixFragments(fragments)

    fun previewTransitionPair(
        outgoingTrack: Track,
        fromExitMs: Long,
        incomingTrack: Track,
        toEntryMs: Long,
        overlapMs: Int,
        curveType: TransitionCurveType
    ) = playerController.previewTransitionPair(outgoingTrack, fromExitMs, incomingTrack, toEntryMs, overlapMs, curveType)

    fun retuneUpcomingQueue(mood: QueueMoodFilter) = playerController.retuneUpcomingQueue(mood)

    // --- Settings Setters ---
    fun setAudioQuality(quality: AudioQuality) { viewModelScope.launch { preferences.setWifiAudioQuality(quality) } }
    fun setWifiAudioQuality(quality: AudioQuality) { viewModelScope.launch { preferences.setWifiAudioQuality(quality) } }
    fun setMobileAudioQuality(quality: AudioQuality) { viewModelScope.launch { preferences.setMobileAudioQuality(quality) } }
    fun setAutoplayRadio(enabled: Boolean) { viewModelScope.launch { preferences.setAutoplayRadio(enabled) } }
    fun setSkipSilence(enabled: Boolean) { viewModelScope.launch { preferences.setSkipSilence(enabled) } }
    fun setDolbyAtmosEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setDolbyAtmosEnabled(enabled) } }
    fun setSpatialAudioEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setSpatialAudioEnabled(enabled) } }
    fun setAutoMixEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setAutoMixEnabled(enabled) } }
    fun setAutoMixOverlapSeconds(seconds: Int) { viewModelScope.launch { preferences.setAutoMixOverlapSeconds(seconds) } }
    fun setCrossfadeSeconds(seconds: Int) { viewModelScope.launch { preferences.setCrossfadeSeconds(seconds) } }
    fun setSmoothSkipFadeEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setSmoothSkipFadeEnabled(enabled) } }
    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch {
            if (settings.value.dynamicColorEnabled) preferences.setDynamicColorEnabled(false)
            if (settings.value.artworkAccentEnabled) preferences.setArtworkAccentEnabled(false)
            preferences.setAccentPreset(preset)
        }
    }
    fun setCustomAccentHex(colorHex: Long) {
        viewModelScope.launch {
            if (settings.value.dynamicColorEnabled) preferences.setDynamicColorEnabled(false)
            if (settings.value.artworkAccentEnabled) preferences.setArtworkAccentEnabled(false)
            preferences.setCustomAccentHex(colorHex)
        }
    }
    fun setCustomAccentBrightness(brightness: Float) { viewModelScope.launch { preferences.setCustomAccentBrightness(brightness) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { preferences.setThemeMode(mode) } }
    fun setDynamicColorEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setDynamicColorEnabled(enabled) } }
    fun setArtworkAccentEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setArtworkAccentEnabled(enabled) } }
    fun setCardSurfaceStyle(style: CardSurfaceStyle) { viewModelScope.launch { preferences.setCardSurfaceStyle(style) } }
    fun setAppIconVariant(variant: AppIconVariant) { viewModelScope.launch { preferences.setAppIconVariant(variant) } }
    fun setAnimatedArtworkEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setAnimatedArtworkEnabled(enabled) } }
    fun setAnimatedArtworkMobileData(enabled: Boolean) { viewModelScope.launch { preferences.setAnimatedArtworkMobileData(enabled) } }
    fun setAutoHidePlayerControls(enabled: Boolean) { viewModelScope.launch { preferences.setAutoHidePlayerControls(enabled) } }
    fun setSpotifyCanvasEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setSpotifyCanvasEnabled(enabled) } }
    fun setPlayerBackdropStyle(style: PlayerBackdropStyle) { viewModelScope.launch { preferences.setPlayerBackdropStyle(style) } }
    fun setPerformanceMode(enabled: Boolean) { viewModelScope.launch { preferences.setPerformanceMode(enabled) } }
    fun setStatsPeriod(period: StatsPeriod) { _statsPeriod.value = period }

    fun setDetailedStatsPeriod(period: StatsPeriod) { _detailedStatsPeriod.value = period }
    fun ensureYouTubeHistoryLoaded() { viewModelScope.launch { repository.loadInitialYouTubeHistoryIfNeeded() } }
    fun loadMoreYouTubeHistory() { viewModelScope.launch { repository.loadMoreYouTubeHistory() } }
    fun setEqEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setEqEnabled(enabled) } }
    fun setEqPreset(preset: EqPreset) { viewModelScope.launch { preferences.setEqPreset(preset) } }
    fun setBassBoostStrength(strength: Int) { viewModelScope.launch { preferences.setBassBoostStrength(strength) } }
    fun setNormalizeVolume(enabled: Boolean) { viewModelScope.launch { preferences.setNormalizeVolume(enabled) } }
    fun setWifiOnlyDownloads(enabled: Boolean) { viewModelScope.launch { preferences.setWifiOnlyDownloads(enabled) } }

    fun adjustLyricsOffsetMs(deltaMs: Long) {
        viewModelScope.launch {
            val videoId = playerController.state.value.currentTrack?.videoId.orEmpty()
            val current = settings.value.lyricsOffsetFor(videoId)
            val next = (current + deltaMs).coerceIn(-2_000L, 2_000L)
            if (videoId.isNotBlank()) {
                preferences.setTrackLyricsOffsetMs(videoId, next)
            } else {
                preferences.setLyricsOffsetMs(next)
            }
        }
    }

    fun resetLyricsOffsetMs() {
        viewModelScope.launch {
            val videoId = playerController.state.value.currentTrack?.videoId.orEmpty()
            if (videoId.isNotBlank()) {
                preferences.setTrackLyricsOffsetMs(videoId, 0L)
            }
            preferences.setLyricsOffsetMs(0L)
        }
    }

    fun setGlassStyle(style: GlassStyle) { viewModelScope.launch { preferences.setGlassStyle(style) } }
    fun setLiquidGlassEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setLiquidGlassEnabled(enabled) } }
    fun setYtHistoryTrackingEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setYtHistoryTrackingEnabled(enabled) } }

    suspend fun sendTestPlaybackPing(): PlaybackTestPingResult {
        val tracker = playbackTracker
            ?: return PlaybackTestPingResult(false, "PlaybackTracker no está inicializado.")
        val current = playbackState.value.currentTrack
            ?: return PlaybackTestPingResult(false, "Reproduce una canción primero para probar.")
        return tracker.sendTestPing(current)
    }

    fun syncYouTubeHistoryAndLikesNow() {
        viewModelScope.launch { performSilentBackgroundYtSync(refreshHomeIfUpdated = true) }
    }

    fun setSleepTimer(minutes: Int?) = playerController.setSleepTimer(minutes)
    fun setSleepAfterCurrentTrack(enabled: Boolean) = playerController.setSleepAfterCurrentTrack(enabled)
    fun setPlaybackSpeed(speed: Float) { viewModelScope.launch { preferences.setPlaybackSpeed(speed) } }
    fun setPlaybackPitch(pitch: Float) { viewModelScope.launch { preferences.setPlaybackPitch(pitch) } }
    fun resetSpeedAndPitch() {
        viewModelScope.launch {
            preferences.setPlaybackSpeed(1.0f)
            preferences.setPlaybackPitch(1.0f)
        }
    }

    fun setAudioOnlyPreference(enabled: Boolean) {
        repository.audioOnlyPreference = enabled
        viewModelScope.launch { preferences.setAudioOnlyPreference(enabled) }
    }

    fun reloadCurrentLyrics() = playerController.reloadLyrics()

    // --- Local Folders ---
    fun addLocalFolder(treeUri: Uri) {
        if (_isScanningLocal.value) return
        viewModelScope.launch {
            _isScanningLocal.value = true
            localMusicRepository.addFolderAndScan(treeUri)
                .onSuccess { count -> _uiNotice.value = "Carpeta agregada: $count canciones locales detectadas" }
                .onFailure { err -> _uiNotice.value = err.localizedMessage ?: "No se pudo leer la carpeta seleccionada." }
            _isScanningLocal.value = false
        }
    }

    fun rescanLocalFolders() {
        if (_isScanningLocal.value) return
        val folders = settings.value.localFolderUris
        if (folders.isEmpty()) return
        viewModelScope.launch {
            _isScanningLocal.value = true
            localMusicRepository.rescanFolders(folders)
                .onSuccess { count -> _uiNotice.value = "Biblioteca local actualizada ($count canciones)" }
                .onFailure { err -> _uiNotice.value = err.localizedMessage ?: "Error al escanear carpetas locales." }
            _isScanningLocal.value = false
        }
    }

    fun removeLocalFolder(treeUriStr: String) {
        viewModelScope.launch {
            localMusicRepository.removeFolder(treeUriStr)
            _uiNotice.value = "Carpeta local eliminada"
        }
    }

    fun computeLocalArtCacheMb(): Float =
        localMusicRepository.computeArtCacheSizeBytes() / (1024f * 1024f)

    fun clearLocalArtCache() {
        viewModelScope.launch {
            localMusicRepository.clearArtCache()
            _uiNotice.value = "Caché de carátulas locales limpiada"
        }
    }

    // --- External Integrations ---
    fun connectListenBrainz(token: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = integrationsManager.validateListenBrainzToken(token)
            result.onSuccess { username ->
                preferences.saveListenBrainzCredentials(token = token, username = username, enabled = true)
            }
            onResult(result)
        }
    }

    fun setListenBrainzEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setListenBrainzEnabled(enabled) } }
    fun disconnectListenBrainz() { viewModelScope.launch { preferences.clearListenBrainz() } }

    fun connectLastFm(
        username: String,
        password: String,
        apiKey: String,
        apiSecret: String,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val res = integrationsManager.authenticateLastFmMobileSession(username, password, apiKey, apiSecret)
            val mapped = res.map { (resolvedName, sessionKey) ->
                preferences.saveLastFmCredentials(
                    apiKey = apiKey,
                    apiSecret = apiSecret,
                    sessionKey = sessionKey,
                    username = resolvedName,
                    enabled = true
                )
                resolvedName
            }
            onResult(mapped)
        }
    }

    fun setLastFmEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setLastFmEnabled(enabled) } }
    fun disconnectLastFm() { viewModelScope.launch { preferences.clearLastFm() } }

    fun connectDiscord(token: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = integrationsManager.validateDiscordToken(token)
            res.onSuccess { username ->
                preferences.saveDiscordCredentials(token = token, username = username, enabled = true)
            }
            onResult(res)
        }
    }

    fun setDiscordRpcEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDiscordRpcEnabled(enabled)
            if (!enabled) integrationsManager.disconnectDiscord()
        }
    }

    fun disconnectDiscord() {
        integrationsManager.disconnectDiscord()
        viewModelScope.launch { preferences.clearDiscord() }
    }

    fun clearStreamCache() = repository.clearStreamCache()

    fun clearPlaybackHistory() {
        viewModelScope.launch {
            repository.clearPlaybackHistory()
            homeCoordinator.clearPersonalized()
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    class Factory(
        private val repository: MusicRepository,
        private val playerController: PlayerController,
        private val preferences: SonoraPreferences,
        private val offlineDownloadManager: OfflineDownloadManager,
        private val backupManager: BackupManager,
        private val updateChecker: GitHubUpdateChecker,
        private val localMusicRepository: LocalMusicRepository,
        private val integrationsManager: IntegrationsManager,
        private val playbackTracker: PlaybackTracker? = null,
        private val homeFeedCacheStore: HomeFeedCacheStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SonoraViewModel(
                repository = repository,
                playerController = playerController,
                preferences = preferences,
                offlineDownloadManager = offlineDownloadManager,
                backupManager = backupManager,
                updateChecker = updateChecker,
                localMusicRepository = localMusicRepository,
                integrationsManager = integrationsManager,
                playbackTracker = playbackTracker,
                homeFeedCacheStore = homeFeedCacheStore
            ) as T
        }
    }
}
