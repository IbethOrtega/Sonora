package com.example.ui.viewmodel

import com.example.data.local.HomeFeedCacheStore
import com.example.data.network.YouTubeMusicClient
import com.example.data.repository.HomeFeedCurator
import com.example.data.repository.MusicRepository
import com.example.data.repository.QueueBuilder
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class HomeFeedCoordinator(
    private val scope: CoroutineScope,
    private val repository: MusicRepository,
    private val homeFeedCacheStore: HomeFeedCacheStore?,
    private val recentTracksProvider: () -> List<Track>,
    private val mostPlayedTracksProvider: () -> List<Track>,
    private val allLikedSongsProvider: () -> List<Track>,
    private val isSignedInProvider: () -> Boolean,
    private val onSyncYouTube: suspend () -> Unit
) {
    private val _homeState = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val homeState: StateFlow<UiState<List<HomeShelf>>> = _homeState.asStateFlow()

    private val _homeChips = MutableStateFlow(YouTubeMusicClient.defaultHomeFilterChips(selectedTitle = "Todo"))
    val homeChips: StateFlow<List<HomeFilterChip>> = _homeChips.asStateFlow()

    private val _homeFeedReady = MutableStateFlow(false)
    val homeFeedReady: StateFlow<Boolean> = _homeFeedReady.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    private val _personalizedShelves = MutableStateFlow<List<HomeShelf>>(emptyList())
    val personalizedShelves: StateFlow<List<HomeShelf>> = _personalizedShelves.asStateFlow()

    private val _suggestedSongSet = MutableStateFlow<List<Track>>(emptyList())
    val suggestedSongSet: StateFlow<List<Track>> = _suggestedSongSet.asStateFlow()

    private val _homeRefreshError = MutableStateFlow<String?>(null)
    val homeRefreshError: StateFlow<String?> = _homeRefreshError.asStateFlow()

    private var recommendationsJob: Job? = null
    private var homeChipJob: Job? = null
    private var homeRefreshGeneration: Int = 0
    @Volatile
    private var lastHomeLoadedAtMs: Long = 0L
    @Volatile
    private var rawHomeShelves: List<HomeShelf> = emptyList()
    @Volatile
    private var rawPersonalizedShelves: List<HomeShelf> = emptyList()
    @Volatile
    private var selectedHomeChip: HomeFilterChip? = null

    fun markHomeReady() {
        _homeFeedReady.value = true
    }

    fun dismissHomeError() {
        _homeRefreshError.value = null
    }

    fun getRawHomeShelves(): List<HomeShelf> = rawHomeShelves

    fun getRawPersonalizedShelves(): List<HomeShelf> = rawPersonalizedShelves

    fun clearPersonalized() {
        rawPersonalizedShelves = emptyList()
        _personalizedShelves.value = emptyList()
    }

    fun updateLastHomeLoadedNow() {
        lastHomeLoadedAtMs = System.currentTimeMillis()
    }

    fun hasStaleHome(nowMs: Long): Boolean {
        return lastHomeLoadedAtMs > 0L &&
            (nowMs - lastHomeLoadedAtMs >= 30L * 60_000L || repository.isHomeFeedCacheStale(nowMs))
    }

    suspend fun restoreFromPersistentCache(): Boolean {
        val cached = runCatching { homeFeedCacheStore?.load() }.getOrNull() ?: return false
        if (cached.shelves.isEmpty() && cached.personalizedShelves.isEmpty() && cached.suggestedSongSet.isEmpty()) {
            return false
        }
        if (cached.shelves.isNotEmpty()) {
            rawHomeShelves = cached.shelves
            _homeState.value = UiState.Success(cached.shelves)
        }
        if (cached.chips.isNotEmpty()) {
            _homeChips.value = cached.chips
        }
        if (cached.personalizedShelves.isNotEmpty()) {
            rawPersonalizedShelves = cached.personalizedShelves
            _personalizedShelves.value = cached.personalizedShelves
        }
        if (cached.suggestedSongSet.isNotEmpty()) {
            _suggestedSongSet.value = cached.suggestedSongSet
        }
        _homeFeedReady.value = true
        return true
    }

    fun loadHome() {
        homeChipJob?.cancel()
        homeChipJob = scope.launch {
            if (rawHomeShelves.isEmpty() && _homeState.value !is UiState.Success) {
                _homeState.value = UiState.Loading
            }
            try {
                repository.getHomeFeed(selectedHomeChip, forceRefresh = false)
                    .onSuccess { (shelves, chips) ->
                        lastHomeLoadedAtMs = System.currentTimeMillis()
                        _homeRefreshError.value = null
                        rawHomeShelves = shelves
                        if (chips.isNotEmpty() && chips != _homeChips.value) {
                            _homeChips.value = chips
                        }
                        applyHomeCrossSectionDeduplication(shelves, rawPersonalizedShelves)
                        _homeFeedReady.value = true
                    }
                    .onFailure { err ->
                        handleHomeNetworkFailure(err, "No se pudo conectar con YouTube Music.")
                    }
            } catch (t: Throwable) {
                handleHomeNetworkFailure(t, "No se pudo conectar con YouTube Music.")
            }
        }
    }

    fun selectHomeChip(chip: HomeFilterChip) {
        val isReset = chip.params.isNullOrBlank() && chip.fallbackSearchQuery.isNullOrBlank()
        selectedHomeChip = if (isReset) null else chip.copy(isSelected = true)
        val optimistic = _homeChips.value.map { item ->
            val match = if (isReset) {
                item.params.isNullOrBlank() && item.fallbackSearchQuery.isNullOrBlank()
            } else {
                item.title.equals(chip.title, ignoreCase = true)
            }
            item.copy(isSelected = match)
        }
        if (optimistic.isNotEmpty()) {
            _homeChips.value = optimistic
        }
        homeChipJob?.cancel()
        homeChipJob = scope.launch {
            _isRefreshingHome.value = true
            try {
                repository.getHomeFeed(selectedHomeChip, forceRefresh = false)
                    .onSuccess { (shelves, chips) ->
                        lastHomeLoadedAtMs = System.currentTimeMillis()
                        _homeRefreshError.value = null
                        rawHomeShelves = shelves
                        if (chips.isNotEmpty()) {
                            _homeChips.value = chips
                        }
                        applyHomeCrossSectionDeduplication(shelves, rawPersonalizedShelves)
                    }
                    .onFailure { err ->
                        handleHomeNetworkFailure(err, "No se pudo cargar este ambiente.")
                    }
            } catch (t: Throwable) {
                handleHomeNetworkFailure(t, "No se pudo cargar este ambiente.")
            } finally {
                _isRefreshingHome.value = false
            }
        }
    }

    fun refreshHomeFeed(silent: Boolean = false) {
        if (_isRefreshingHome.value) return
        scope.launch {
            if (!silent) {
                _isRefreshingHome.value = true
                homeRefreshGeneration++
            }
            try {
                if (isSignedInProvider()) {
                    runCatching { onSyncYouTube() }
                }
                val combinedLiked = allLikedSongsProvider()
                val recents = recentTracksProvider()
                val mostPlayed = mostPlayedTracksProvider()
                repository.getHomeFeed(selectedHomeChip, forceRefresh = true)
                    .onSuccess { (shelves, chips) ->
                        lastHomeLoadedAtMs = System.currentTimeMillis()
                        _homeRefreshError.value = null
                        rawHomeShelves = shelves
                        if (chips.isNotEmpty() && chips != _homeChips.value) {
                            _homeChips.value = chips
                        }
                        val recs = if (recents.isNotEmpty() || mostPlayed.isNotEmpty() || combinedLiked.isNotEmpty()) {
                            runCatching {
                                repository.getPersonalizedRecommendations(
                                    seedTracks = recents,
                                    mostPlayedTracks = mostPlayed,
                                    likedTracks = combinedLiked,
                                    homeShelves = shelves,
                                    refreshSeed = homeRefreshGeneration
                                )
                            }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                        if (recs.isNotEmpty()) {
                            rawPersonalizedShelves = recs
                        }
                        applyHomeCrossSectionDeduplication(shelves, rawPersonalizedShelves)
                    }
                    .onFailure { err ->
                        handleHomeNetworkFailure(err, "No se pudo conectar con YouTube Music.")
                    }
            } catch (t: Throwable) {
                handleHomeNetworkFailure(t, "No se pudo conectar con YouTube Music.")
            } finally {
                if (!silent) {
                    _isRefreshingHome.value = false
                }
            }
        }
    }

    fun refreshPersonalizedRecommendations(
        seedTracks: List<Track>,
        mostPlayedTracks: List<Track> = emptyList(),
        likedTracks: List<Track> = emptyList()
    ) {
        recommendationsJob?.cancel()
        recommendationsJob = scope.launch {
            val shelves = runCatching {
                repository.getPersonalizedRecommendations(
                    seedTracks = seedTracks,
                    mostPlayedTracks = mostPlayedTracks,
                    likedTracks = likedTracks,
                    homeShelves = rawHomeShelves,
                    refreshSeed = homeRefreshGeneration
                )
            }.getOrDefault(emptyList())
            if (shelves.isNotEmpty()) {
                rawPersonalizedShelves = shelves
                applyHomeCrossSectionDeduplication(rawHomeShelves, shelves)
            }
        }
    }

    suspend fun refreshFromBackgroundHistoryUpdate() {
        if (rawHomeShelves.isEmpty()) return
        runCatching {
            repository.getHomeFeed(selectedHomeChip, forceRefresh = true).onSuccess { (shelves, chips) ->
                lastHomeLoadedAtMs = System.currentTimeMillis()
                _homeRefreshError.value = null
                rawHomeShelves = shelves
                if (chips.isNotEmpty() && chips != _homeChips.value) {
                    _homeChips.value = chips
                }
                applyHomeCrossSectionDeduplication(shelves, rawPersonalizedShelves)
            }
        }
    }

    suspend fun applyHomeCrossSectionDeduplication(
        homeShelves: List<HomeShelf>,
        personalized: List<HomeShelf>
    ) {
        val combinedLiked = allLikedSongsProvider()
        val curRecents = recentTracksProvider()
        val curMostPlayed = mostPlayedTracksProvider()
        val prepared = withContext(Dispatchers.Default) {
            val suggested = runCatching {
                repository.buildSuggestedSongSet(
                    homeShelves = homeShelves,
                    personalizedShelves = personalized,
                    recentTracks = curRecents,
                    mostPlayedTracks = curMostPlayed,
                    likedTracks = combinedLiked,
                    refreshSeed = homeRefreshGeneration
                )
            }.getOrDefault(emptyList())
            val effectiveSuggested = suggested.ifEmpty { _suggestedSongSet.value }
            val (excluded24hIds, excluded24hKeys) = repository.getExcludedLast24hForHome()
            val claimedIds = effectiveSuggested.mapNotNull { it.videoId.takeIf(String::isNotBlank) }.toMutableSet()
            val claimedKeys = effectiveSuggested
                .mapNotNull { QueueBuilder.normalizeDedupeKey(it.title, it.artist).takeIf(String::isNotBlank) }
                .toMutableSet()

            val dedupedPersonalized = HomeFeedCurator.deduplicateHomeShelves(
                shelves = personalized,
                excluded24hIds = excluded24hIds,
                excluded24hDedupeKeys = excluded24hKeys,
                preClaimedIds = claimedIds,
                preClaimedDedupeKeys = claimedKeys
            )
            dedupedPersonalized.flatMap { it.tracks }.forEach { t ->
                if (t.videoId.isNotBlank()) claimedIds.add(t.videoId)
                QueueBuilder.normalizeDedupeKey(t.title, t.artist).takeIf { it.isNotBlank() }?.let { claimedKeys.add(it) }
            }

            val dedupedHome = if (homeShelves.isNotEmpty()) {
                HomeFeedCurator.deduplicateHomeShelves(
                    shelves = homeShelves,
                    excluded24hIds = excluded24hIds,
                    excluded24hDedupeKeys = excluded24hKeys,
                    preClaimedIds = claimedIds,
                    preClaimedDedupeKeys = claimedKeys
                )
            } else {
                null
            }
            Triple(suggested, dedupedPersonalized, dedupedHome)
        }

        val (suggested, dedupedPersonalized, dedupedHome) = prepared
        if (suggested.isNotEmpty()) {
            _suggestedSongSet.value = suggested
        }
        _personalizedShelves.value = dedupedPersonalized
        if (dedupedHome != null) {
            _homeState.value = UiState.Success(dedupedHome)
        }

        val currentHome = dedupedHome ?: (homeState.value as? UiState.Success)?.data ?: rawHomeShelves
        val currentSuggested = _suggestedSongSet.value
        val isDefault = selectedHomeChip == null ||
            (selectedHomeChip?.params.isNullOrBlank() && selectedHomeChip?.fallbackSearchQuery.isNullOrBlank())
        if (isDefault && (currentHome.isNotEmpty() || dedupedPersonalized.isNotEmpty())) {
            scope.launch(Dispatchers.IO) {
                homeFeedCacheStore?.save(
                    shelves = currentHome,
                    chips = _homeChips.value,
                    personalizedShelves = dedupedPersonalized,
                    suggestedSongSet = currentSuggested
                )
            }
        }
    }

    private fun handleHomeNetworkFailure(err: Throwable, fallbackMessage: String) {
        if (_homeState.value is UiState.Success || rawHomeShelves.isNotEmpty()) {
            _homeRefreshError.value = "No se pudo actualizar Inicio. Mostrando contenido guardado."
        } else {
            _homeState.value = UiState.Error(err.localizedMessage ?: fallbackMessage)
        }
        _homeFeedReady.value = true
    }
}
