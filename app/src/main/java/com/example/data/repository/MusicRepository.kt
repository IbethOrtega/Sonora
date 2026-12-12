package com.example.data.repository

import android.util.Log
import com.example.data.local.AccountSessionEntity
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.LibraryDao
import com.example.data.local.LikedSongEntity
import com.example.data.local.PendingLikeOpEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.QueueSeedHistoryEntity
import com.example.data.local.RecentTrackEntity
import com.example.data.local.YtLikedSongEntity
import com.example.data.local.toHistoryEntry
import com.example.data.network.CatalogAudioFallback
import com.example.data.network.LyricsResolver
import com.example.data.network.NewPipeSearchClient
import com.example.data.network.PlaybackDiagnostics
import com.example.data.network.SpotifyImporter
import com.example.data.network.StreamResolver
import com.example.data.network.YouTubeMusicClient
import com.example.model.ArtistCredit
import com.example.model.ArtistPlayStat
import com.example.model.BrowseCard
import com.example.model.BrowseDetail
import com.example.model.DetailedStatsSummary
import com.example.model.HistoryDayGroup
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.ItemKind
import com.example.model.ListeningHistoryEntry
import com.example.model.ListeningStatsSummary
import com.example.model.MoodCategory
import com.example.model.PlaylistTransitionSpec
import com.example.model.QueueMoodFilter
import com.example.model.ResolvedStream
import com.example.model.ResolvedTrackMetadata
import com.example.model.SearchFilter
import com.example.model.SearchResults
import com.example.model.SpotifyImportState
import com.example.model.StatsPeriod
import com.example.model.Track
import com.example.model.TrackLyrics
import com.example.model.TrackPlayStat
import com.example.model.YouTubeAccountInfo
import com.example.model.YouTubeAuthSessionPayload
import com.example.model.YouTubeHistorySection
import com.example.model.splitArtistNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class SyncedYouTubeLibrary(
    val playlists: List<BrowseCard>,
    val likedSongs: List<Track>,
    val historyTracks: List<Track> = emptyList(),
    val savedCollections: List<BrowseCard> = emptyList(),
    val artists: List<BrowseCard> = emptyList(),
    val uploadedSongs: List<Track> = emptyList(),
    val newlyInsertedHistoryCount: Int = 0
)

data class YouTubeHistorySyncResult(
    val insertedOrUpdatedCount: Int,
    val fetchedTrackCount: Int,
    val sections: List<YouTubeHistorySection>,
    val syncedAtMs: Long
)

data class YouTubeSyncDiagnostics(
    val lastHistorySyncAtMs: Long = 0L,
    val lastHistoryInsertedCount: Int = 0,
    val lastHistoryError: String? = null,
    val lastLikesSyncAtMs: Long = 0L,
    val lastLikeError: String? = null
)

class MusicRepository(
    private val ytMusicClient: YouTubeMusicClient,
    private val streamResolver: StreamResolver,
    private val spotifyImporter: SpotifyImporter,
    private val libraryDao: LibraryDao,
    private val lyricsResolver: LyricsResolver? = null,
    private val newPipeSearchClient: NewPipeSearchClient? = null
) {
    @Volatile
    var audioOnlyPreference: Boolean = false

    @Volatile
    internal var alternateClockMs: () -> Long = { System.currentTimeMillis() }

    private val syncHelper = MusicYouTubeSyncHelper(
        ytMusicClient = ytMusicClient,
        streamResolver = streamResolver,
        libraryDao = libraryDao,
        clockMs = { alternateClockMs() }
    )

    private val recommendationsHelper = MusicRecommendationsHelper(
        ytMusicClient = ytMusicClient,
        libraryDao = libraryDao
    )

    private val localLibraryHelper = MusicLibraryLocalHelper(
        ytMusicClient = ytMusicClient,
        spotifyImporter = spotifyImporter,
        libraryDao = libraryDao,
        syncHelper = syncHelper,
        clockMs = { alternateClockMs() }
    )

    val isLoadingMoreHistory: StateFlow<Boolean> = syncHelper.isLoadingMoreHistory
    val hasMoreYouTubeHistory: Flow<Boolean> = syncHelper.hasMoreYouTubeHistory
    val syncDiagnostics: StateFlow<YouTubeSyncDiagnostics> = syncHelper.syncDiagnostics
    val pendingLikeOpsCount: Flow<Int> = libraryDao.observePendingLikeOpsCount()
    val pendingDislikeOpsCount: Flow<Int> = libraryDao.observePendingDislikeOpsCount()
    val likeQueuedNotices: SharedFlow<String> = syncHelper.likeQueuedNotices

    private data class CachedAlternateVideo(
        val alternateVideoId: String,
        val cachedAtMs: Long
    )

    internal enum class AlternatePriorityTier(val rank: Int, val label: String) {
        OFFICIAL_VIDEO(0, "Official Video"),
        LYRIC_VIDEO(1, "Lyric Video"),
        OFFICIAL_AUDIO(2, "Official Audio"),
        YTM_SONG(3, "YTM Song")
    }

    internal data class ScoredAlternateCandidate(
        val track: Track,
        val score: Int,
        val tier: AlternatePriorityTier
    )

    private val alternateVideoCache = ConcurrentHashMap<String, CachedAlternateVideo>()
    private val trackMetadataCache = ConcurrentHashMap<String, ResolvedTrackMetadata>()

    // --- YouTube Music Auth & Sync ---
    suspend fun restoreSessionOnStartup(): AccountSessionEntity? =
        syncHelper.restoreSessionOnStartup()

    fun observeAccountSession(): Flow<AccountSessionEntity?> =
        localLibraryHelper.observeAccountSession()

    suspend fun connectYouTubeAccount(cookies: String): Result<YouTubeAccountInfo> =
        connectYouTubeAccount(YouTubeAuthSessionPayload(cookies = cookies))

    suspend fun connectYouTubeAccount(payload: YouTubeAuthSessionPayload): Result<YouTubeAccountInfo> =
        syncHelper.connectYouTubeAccount(payload)

    suspend fun disconnectYouTubeAccount() =
        syncHelper.disconnectYouTubeAccount()

    fun observeYtLikedSongs(): Flow<List<Track>> =
        localLibraryHelper.observeYtLikedSongs()

    fun observeAllLikedSongs(): Flow<List<Track>> =
        localLibraryHelper.observeAllLikedSongs()

    fun observeAllLikedCount(): Flow<Int> =
        localLibraryHelper.observeAllLikedCount()

    suspend fun syncYouTubeLibrary(): Result<SyncedYouTubeLibrary> =
        syncHelper.syncYouTubeLibrary()

    suspend fun syncYouTubeHistoryOnly(maxPages: Int = 3): Result<YouTubeHistorySyncResult> =
        syncHelper.syncYouTubeHistoryOnly(maxPages)

    suspend fun syncYouTubeLikesOnly(): Result<List<Track>> =
        syncHelper.syncYouTubeLikesOnly()

    internal suspend fun insertHistorySectionsBatch(
        sections: List<YouTubeHistorySection>,
        nowMs: Long = alternateClockMs(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int = syncHelper.insertHistorySectionsBatch(sections, nowMs, zoneId)

    internal suspend fun applyServerLikedSongsWithPendingOverlay(
        serverLiked: List<Track>,
        nowMs: Long = alternateClockMs()
    ) = syncHelper.applyServerLikedSongsWithPendingOverlay(serverLiked, nowMs)

    suspend fun processPendingLikeOps(
        includeExhausted: Boolean = false,
        nowMs: Long = alternateClockMs()
    ): Int = syncHelper.processPendingLikeOps(includeExhausted, nowMs)

    suspend fun getNextPendingLikeRetryDelayMs(nowMs: Long = alternateClockMs()): Long? =
        syncHelper.getNextPendingLikeRetryDelayMs(nowMs)

    suspend fun processPendingDislikeOps(
        includeExhausted: Boolean = false,
        nowMs: Long = alternateClockMs()
    ): Int = syncHelper.processPendingDislikeOps(includeExhausted, nowMs)

    suspend fun getNextPendingDislikeRetryDelayMs(nowMs: Long = alternateClockMs()): Long? =
        syncHelper.getNextPendingDislikeRetryDelayMs(nowMs)

    // --- Spotify Import ---
    fun importSpotifyUrl(url: String): Flow<SpotifyImportState> =
        localLibraryHelper.importSpotifyUrl(url)

    fun importSpotifyText(playlistName: String, rawText: String): Flow<SpotifyImportState> =
        localLibraryHelper.importSpotifyText(playlistName, rawText)

    internal fun scoreTrackMatch(
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        candidate: Track
    ): Int = localLibraryHelper.scoreTrackMatch(targetTitle, targetArtist, targetDurationMs, candidate)

    // --- Home, Explore & Personalized Recommendations ---
    suspend fun getHomeShelves(): Result<List<HomeShelf>> =
        recommendationsHelper.getHomeShelves()

    suspend fun getHomeFeed(
        chip: HomeFilterChip? = null,
        forceRefresh: Boolean = false
    ): Result<Pair<List<HomeShelf>, List<HomeFilterChip>>> =
        recommendationsHelper.getHomeFeed(chip, forceRefresh)

    fun isHomeFeedCacheStale(nowMs: Long = System.currentTimeMillis()): Boolean =
        recommendationsHelper.isHomeFeedCacheStale(nowMs)

    suspend fun getExploreData(): Result<Pair<List<HomeShelf>, List<MoodCategory>>> =
        recommendationsHelper.getExploreData()

    suspend fun getPersonalizedRecommendations(
        seedTracks: List<Track>,
        mostPlayedTracks: List<Track> = emptyList(),
        likedTracks: List<Track> = emptyList(),
        homeShelves: List<HomeShelf> = emptyList(),
        refreshSeed: Int = 0
    ): List<HomeShelf> = recommendationsHelper.getPersonalizedRecommendations(
        seedTracks = seedTracks,
        mostPlayedTracks = mostPlayedTracks,
        likedTracks = likedTracks,
        homeShelves = homeShelves,
        refreshSeed = refreshSeed
    )

    suspend fun buildSuggestedSongSet(
        homeShelves: List<HomeShelf>,
        personalizedShelves: List<HomeShelf>,
        recentTracks: List<Track>,
        mostPlayedTracks: List<Track>,
        likedTracks: List<Track>,
        refreshSeed: Int = 0
    ): List<Track> = recommendationsHelper.buildSuggestedSongSet(
        homeShelves = homeShelves,
        personalizedShelves = personalizedShelves,
        recentTracks = recentTracks,
        mostPlayedTracks = mostPlayedTracks,
        likedTracks = likedTracks,
        refreshSeed = refreshSeed
    )

    suspend fun getExcludedLast24hForHome(): Pair<Set<String>, Set<String>> =
        recommendationsHelper.getExcludedLast24hForHome()

    suspend fun loadTasteProfile(): TasteProfile =
        recommendationsHelper.loadTasteProfile()

    // --- Companion API (delegating to modular helpers to preserve test compatibility) ---
    companion object {
        internal const val ALTERNATE_CACHE_TTL_MS = MusicSuggestionsEngine.ALTERNATE_CACHE_TTL_MS
        const val HISTORY_DEDUP_WINDOW_MS: Long = MusicHistoryStatsHelper.HISTORY_DEDUP_WINDOW_MS
        const val HISTORY_DEFAULT_DURATION_MS: Long = MusicHistoryStatsHelper.HISTORY_DEFAULT_DURATION_MS
        const val MAX_LIKE_RETRY_ATTEMPTS: Int = MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS

        fun curateSuggestedSongs(
            personalizedTracks: List<Track>,
            expandedTracks: List<Track>,
            homeTracks: List<Track>,
            userHistoryTracks: List<Track>,
            refreshSeed: Int = 0,
            limit: Int = 12
        ): List<Track> = MusicSuggestionsEngine.curateSuggestedSongs(
            personalizedTracks = personalizedTracks,
            expandedTracks = expandedTracks,
            homeTracks = homeTracks,
            userHistoryTracks = userHistoryTracks,
            refreshSeed = refreshSeed,
            limit = limit
        )

        fun isVideoHeavyUpload(track: Track): Boolean = MusicSuggestionsEngine.isVideoHeavyUpload(track)

        fun prioritizeAudioOnly(candidates: List<Track>, audioOnlyEnabled: Boolean): List<Track> =
            MusicSuggestionsEngine.prioritizeAudioOnly(candidates, audioOnlyEnabled)

        fun filterRelatedCleanTracks(seedTrack: Track?, candidates: List<Track>): List<Track> =
            MusicSuggestionsEngine.filterRelatedCleanTracks(seedTrack, candidates)

        fun sharesArtistWithSeed(seedTrack: Track, candidate: Track): Boolean =
            MusicSuggestionsEngine.sharesArtistWithSeed(seedTrack, candidate)

        fun curateSmartRelatedQueue(
            seedTrack: Track,
            upNextTracks: List<Track>,
            artistSongs: List<Track>,
            contextSongs: List<Track> = emptyList(),
            limit: Int = 24,
            previouslyShownIds: Set<String> = emptySet(),
            rotationSeed: Long = 0L,
            moodFilter: QueueMoodFilter = QueueMoodFilter.BALANCED,
            lastGenerationIds: Set<String> = emptySet()
        ): List<Track> = MusicSuggestionsEngine.curateSmartRelatedQueue(
            seedTrack = seedTrack,
            upNextTracks = upNextTracks,
            artistSongs = artistSongs,
            contextSongs = contextSongs,
            limit = limit,
            previouslyShownIds = previouslyShownIds,
            rotationSeed = rotationSeed,
            moodFilter = moodFilter,
            lastGenerationIds = lastGenerationIds
        )

        private fun splitArtistTokens(artistRaw: String): List<String> =
            MusicSuggestionsEngine.splitArtistTokens(artistRaw)

        internal fun cleanBaseTitleForDedupe(title: String): String =
            MusicSuggestionsEngine.cleanBaseTitleForDedupe(title)

        fun groupHistoryEntriesByDay(
            entries: List<ListeningHistoryEntry>,
            zoneId: ZoneId = ZoneId.systemDefault(),
            today: LocalDate = LocalDate.now(zoneId)
        ): List<HistoryDayGroup> = MusicHistoryStatsHelper.groupHistoryEntriesByDay(entries, zoneId, today)

        fun computeStatsSummaryForHistory(
            entries: List<ListeningHistoryEntry>,
            period: StatsPeriod = StatsPeriod.ALL,
            zoneId: ZoneId = ZoneId.systemDefault(),
            nowMs: Long = System.currentTimeMillis()
        ): ListeningStatsSummary =
            MusicHistoryStatsHelper.computeStatsSummaryForHistory(entries, period, zoneId, nowMs)

        internal fun computeLikeBackoffMs(attemptAfterFailure: Int): Long =
            MusicHistoryStatsHelper.computeLikeBackoffMs(attemptAfterFailure)

        internal fun sectionDayBounds(
            sectionTitle: String,
            sectionIndex: Int,
            nowMs: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Pair<Long, Long> = MusicHistoryStatsHelper.sectionDayBounds(sectionTitle, sectionIndex, nowMs, zoneId)

        internal fun resolveStepDurationMs(track: Track): Long =
            MusicHistoryStatsHelper.resolveStepDurationMs(track)

        internal fun calculateSectionPlayedTimestamps(
            sections: List<YouTubeHistorySection>,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): List<RecentTrackEntity> =
            MusicHistoryStatsHelper.calculateSectionPlayedTimestamps(sections, nowMs, zoneId)

        internal fun prepareRecentTrackBatchUpserts(
            candidates: List<RecentTrackEntity>,
            existingById: Map<String, RecentTrackEntity>,
            nowMs: Long
        ): List<RecentTrackEntity> =
            MusicHistoryStatsHelper.prepareRecentTrackBatchUpserts(candidates, existingById, nowMs)

        internal fun mergeUnifiedLikedSongs(
            localRows: List<LikedSongEntity>,
            ytRows: List<YtLikedSongEntity>,
            pendingOps: List<PendingLikeOpEntity>
        ): List<Track> = MusicSuggestionsEngine.mergeUnifiedLikedSongs(localRows, ytRows, pendingOps)
    }

    // --- Search, Browse & Smart Radio Queue ---
    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val npSuggestions = newPipeSearchClient?.let { client ->
            runCatching { client.getSearchSuggestions(query) }.getOrDefault(emptyList())
        }.orEmpty()
        if (npSuggestions.isNotEmpty()) return@withContext npSuggestions
        runCatching { ytMusicClient.getSearchSuggestions(query) }.getOrDefault(emptyList())
    }

    suspend fun search(query: String, filter: SearchFilter): Result<SearchResults> = runCatching {
        withContext(Dispatchers.IO) {
            localLibraryHelper.insertSearchHistoryIfNeeded(query)
            val npResults = newPipeSearchClient?.let { client ->
                runCatching { client.search(query, filter) }.getOrNull()
            }
            val hasAnyNewPipeItem = npResults != null && (
                npResults.songs.isNotEmpty() ||
                    npResults.albums.isNotEmpty() ||
                    npResults.artists.isNotEmpty() ||
                    npResults.playlists.isNotEmpty()
                )
            if (hasAnyNewPipeItem) {
                npResults!!
            } else {
                ytMusicClient.search(query, filter).copy(sourceLabel = "YouTube Music")
            }
        }
    }

    suspend fun getBrowseDetail(browseId: String, params: String? = null): Result<BrowseDetail> = runCatching {
        withContext(Dispatchers.IO) {
            ytMusicClient.getBrowseDetail(browseId, params)
        }
    }

    suspend fun getUpNextAndLyricsId(videoId: String): Pair<List<Track>, String?> = withContext(Dispatchers.IO) {
        runCatching { ytMusicClient.getUpNextAndLyricsBrowseId(videoId) }
            .getOrDefault(emptyList<Track>() to null)
    }

    suspend fun buildSmartRelatedQueueWithLyrics(
        seedTrack: Track,
        contextSongs: List<Track> = emptyList(),
        moodFilter: QueueMoodFilter = QueueMoodFilter.BALANCED
    ): Pair<List<Track>, String?> = coroutineScope {
        val seedHistory = withContext(Dispatchers.IO) {
            runCatching { libraryDao.getQueueSeedHistory(seedTrack.videoId) }.getOrDefault(emptyList())
        }
        val previouslyShownIds = seedHistory.map { it.suggestedVideoId }.toSet()
        val lastGeneration = seedHistory.maxOfOrNull { it.generation } ?: 0
        val lastGenerationIds = if (lastGeneration > 0) {
            seedHistory.filter { it.generation == lastGeneration }.map { it.suggestedVideoId }.toSet()
        } else {
            emptySet()
        }
        val nextGeneration = lastGeneration + 1
        val primaryArtist = splitArtistTokens(seedTrack.artist).firstOrNull().orEmpty()
        val cleanTitle = cleanBaseTitleForDedupe(seedTrack.title)

        val tasteDeferred = async { loadTasteProfile() }
        val upNextDeferred = async(Dispatchers.IO) {
            runCatching { ytMusicClient.getUpNextAndLyricsBrowseId(seedTrack.videoId) }
                .getOrDefault(emptyList<Track>() to null)
        }
        val artistDetailDeferred = async(Dispatchers.IO) {
            if (!seedTrack.artistId.isNullOrBlank()) {
                runCatching { ytMusicClient.getBrowseDetail(seedTrack.artistId) }.getOrNull()
            } else {
                null
            }
        }
        val artistSongsDeferred = async(Dispatchers.IO) {
            val fromArtistPage = artistDetailDeferred.await()?.tracks.orEmpty()
            val fromArtistSearch = if (primaryArtist.isNotBlank()) {
                runCatching { ytMusicClient.search(primaryArtist, SearchFilter.SONGS).songs }
                    .getOrDefault(emptyList())
                    .filter { sharesArtistWithSeed(seedTrack, it) }
            } else {
                emptyList()
            }
            val deeperCatalog = if (nextGeneration > 1) {
                val querySubject = primaryArtist.ifBlank { cleanTitle }
                val variants = listOf(
                    "$querySubject esenciales",
                    "$querySubject mejores canciones",
                    "$querySubject exitos",
                    "$querySubject mix radio",
                    "$querySubject colaboraciones"
                )
                val extraQuery = variants[(nextGeneration - 1) % variants.size]
                runCatching { ytMusicClient.search(extraQuery, SearchFilter.SONGS).songs }
                    .getOrDefault(emptyList())
                    .let { list ->
                        if (primaryArtist.isNotBlank()) list.filter { sharesArtistWithSeed(seedTrack, it) } else list
                    }
            } else {
                emptyList()
            }
            val combined = (fromArtistPage + fromArtistSearch + deeperCatalog).distinctBy { it.videoId }
            if (combined.size < 8 && primaryArtist.isNotBlank() && newPipeSearchClient != null) {
                val fromNewPipe = runCatching {
                    newPipeSearchClient.search(primaryArtist, SearchFilter.SONGS).songs
                }.getOrDefault(emptyList())
                    .filter { sharesArtistWithSeed(seedTrack, it) }
                (combined + fromNewPipe).distinctBy { it.videoId }
            } else {
                combined
            }
        }

        val tasteProfile = tasteDeferred.await()
        val artistDetail = artistDetailDeferred.await()
        val pageRelatedArtistNames = artistDetail?.shelves.orEmpty()
            .flatMap { it.items }
            .filter { it.kind == ItemKind.ARTIST && it.title.isNotBlank() }
            .map { it.title }
        val tasteRelatedArtists = tasteProfile.topRelatedArtistsForSeed(seedTrack, limit = 4)
        val combinedRelatedArtists = (tasteRelatedArtists + pageRelatedArtistNames)
            .map { QueueBuilder.stripDiacritics(it).trim().lowercase() }
            .filter { it.length >= 2 && it != primaryArtist }
            .distinct()
            .take(6)

        val relatedArtistTracksDeferred = async(Dispatchers.IO) {
            combinedRelatedArtists.take(2).map { relArtist ->
                async {
                    runCatching {
                        ytMusicClient.search(relArtist, SearchFilter.SONGS).songs
                            .filter { track ->
                                splitArtistTokens(track.artist).any { tok -> tok == relArtist || tok.contains(relArtist) }
                            }
                            .take(6)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.videoId }
        }

        val (upNext, lyricsBrowseId) = upNextDeferred.await()
        val artistSongs = artistSongsDeferred.await()
        val relatedArtistTracks = relatedArtistTracksDeferred.await()

        val chainedUpNext = if (nextGeneration > 1) {
            val pool = (upNext + artistSongs)
                .filter { it.videoId != seedTrack.videoId && it.videoId.isNotBlank() }
                .distinctBy { it.videoId }
            val unseenBranches = pool.filter { it.videoId !in previouslyShownIds }.take(2)
            val branches = if (unseenBranches.isNotEmpty()) {
                unseenBranches
            } else if (pool.isNotEmpty()) {
                val idxA = nextGeneration % pool.size
                val idxB = (nextGeneration + pool.size / 2) % pool.size
                listOfNotNull(pool.getOrNull(idxA), pool.getOrNull(idxB)).distinctBy { it.videoId }
            } else {
                emptyList()
            }
            branches.map { branch ->
                async(Dispatchers.IO) {
                    runCatching { ytMusicClient.getUpNextAndLyricsBrowseId(branch.videoId).first }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        } else {
            emptyList()
        }

        val dislikedIds = getDislikedVideoIdsOnce()
        val curated = withContext(Dispatchers.Default) {
            val audioPref = audioOnlyPreference
            val rotationSeed = System.currentTimeMillis() xor (nextGeneration.toLong() * 2654435761L)
            val combinedUpNext = (upNext + chainedUpNext).distinctBy { it.videoId }

            val curatedTail = QueueBuilder.buildCohesiveQueue(
                QueueBuilder.CohesiveQueueInput(
                    seedTrack = seedTrack,
                    recentContextTracks = contextSongs,
                    upNextTracks = prioritizeAudioOnly(combinedUpNext, audioPref),
                    artistSongs = prioritizeAudioOnly(artistSongs, audioPref),
                    relatedArtistTracks = prioritizeAudioOnly(relatedArtistTracks, audioPref),
                    tasteProfile = tasteProfile,
                    seedRelatedArtists = combinedRelatedArtists.toSet(),
                    likedVideoIds = tasteProfile.likedVideoIds,
                    likedArtists = tasteProfile.likedArtists,
                    historyVideoIds = tasteProfile.historyVideoIds,
                    historyArtists = tasteProfile.historyArtists,
                    lastHourVideoIds = tasteProfile.recent1HourVideoIds,
                    lastHourDedupeKeys = tasteProfile.recent1HourDedupeKeys,
                    dislikedVideoIds = dislikedIds,
                    previouslyShownIds = previouslyShownIds,
                    lastGenerationIds = lastGenerationIds,
                    moodFilter = moodFilter,
                    audioOnlyPreference = audioPref,
                    rotationSeed = rotationSeed,
                    limit = 23,
                    minAffinityScore = 10
                )
            )
            (listOf(seedTrack) + curatedTail).distinctBy { it.videoId }
        }

        val now = System.currentTimeMillis()
        val shownEntries = curated.drop(1).mapIndexed { idx, track ->
            QueueSeedHistoryEntity(
                seedVideoId = seedTrack.videoId,
                suggestedVideoId = track.videoId,
                generation = nextGeneration,
                shownAtMs = now - idx
            )
        }
        if (shownEntries.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    libraryDao.upsertQueueSeedHistory(shownEntries)
                    libraryDao.trimQueueSeedHistory(seedTrack.videoId, 120)
                }
            }
        }

        curated to lyricsBrowseId
    }

    suspend fun retuneUpcomingQueue(
        seedTrack: Track,
        existingTail: List<Track>,
        moodFilter: QueueMoodFilter
    ): List<Track> {
        val (freshCurated, _) = buildSmartRelatedQueueWithLyrics(
            seedTrack = seedTrack,
            contextSongs = existingTail,
            moodFilter = moodFilter
        )
        return freshCurated.drop(1)
    }

    suspend fun buildTailExtensionTracks(
        seedTrack: Track,
        existingQueue: List<Track>,
        limit: Int = 15
    ): List<Track> = coroutineScope {
        val tasteProfile = loadTasteProfile()
        val recentSeeds = (existingQueue.takeLast(4) + tasteProfile.recentTracks.take(4))
            .filter { it.videoId.isNotBlank() && it.videoId != seedTrack.videoId && !it.isLocal }
            .distinctBy { it.videoId }
            .take(4)

        val extraSeedUpNext = recentSeeds.take(2).map { ctxSeed ->
            async(Dispatchers.IO) {
                runCatching { ytMusicClient.getUpNextAndLyricsBrowseId(ctxSeed.videoId).first }
                    .getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        val primaryUpNextDeferred = async(Dispatchers.IO) {
            runCatching { ytMusicClient.getUpNextAndLyricsBrowseId(seedTrack.videoId).first }
                .getOrDefault(emptyList())
        }
        val primaryArtist = splitArtistTokens(seedTrack.artist).firstOrNull().orEmpty()
        val artistSongsDeferred = async(Dispatchers.IO) {
            val fromPage = if (!seedTrack.artistId.isNullOrBlank()) {
                runCatching { ytMusicClient.getBrowseDetail(seedTrack.artistId).tracks }.getOrDefault(emptyList())
            } else emptyList()
            val fromSearch = if (primaryArtist.isNotBlank()) {
                runCatching { ytMusicClient.search(primaryArtist, SearchFilter.SONGS).songs }
                    .getOrDefault(emptyList())
                    .filter { sharesArtistWithSeed(seedTrack, it) }
            } else emptyList()
            (fromPage + fromSearch).distinctBy { it.videoId }
        }
        val relatedArtists = tasteProfile.topRelatedArtistsForSeed(seedTrack, limit = 3)
        val relatedArtistTracksDeferred = async(Dispatchers.IO) {
            relatedArtists.take(2).map { relArtist ->
                async {
                    runCatching {
                        ytMusicClient.search(relArtist, SearchFilter.SONGS).songs
                            .filter { track ->
                                splitArtistTokens(track.artist).any { tok -> tok == relArtist || tok.contains(relArtist) }
                            }
                            .take(5)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.videoId }
        }

        val primaryUpNext = primaryUpNextDeferred.await()
        val artistSongs = artistSongsDeferred.await()
        val relatedArtistTracks = relatedArtistTracksDeferred.await()
        val seedHistory = withContext(Dispatchers.IO) {
            runCatching { libraryDao.getQueueSeedHistory(seedTrack.videoId) }.getOrDefault(emptyList())
        }
        val dislikedIds = getDislikedVideoIdsOnce()

        withContext(Dispatchers.Default) {
            QueueBuilder.buildCohesiveQueue(
                QueueBuilder.CohesiveQueueInput(
                    seedTrack = seedTrack,
                    recentContextTracks = recentSeeds,
                    upNextTracks = prioritizeAudioOnly(primaryUpNext, audioOnlyPreference),
                    artistSongs = prioritizeAudioOnly(artistSongs, audioOnlyPreference),
                    relatedArtistTracks = prioritizeAudioOnly(relatedArtistTracks, audioOnlyPreference),
                    extraSeedUpNextTracks = prioritizeAudioOnly(extraSeedUpNext, audioOnlyPreference),
                    existingQueue = existingQueue,
                    tasteProfile = tasteProfile,
                    seedRelatedArtists = relatedArtists.toSet(),
                    likedVideoIds = tasteProfile.likedVideoIds,
                    likedArtists = tasteProfile.likedArtists,
                    historyVideoIds = tasteProfile.historyVideoIds,
                    historyArtists = tasteProfile.historyArtists,
                    lastHourVideoIds = tasteProfile.recent1HourVideoIds,
                    lastHourDedupeKeys = tasteProfile.recent1HourDedupeKeys,
                    dislikedVideoIds = dislikedIds,
                    previouslyShownIds = seedHistory.map { it.suggestedVideoId }.toSet(),
                    audioOnlyPreference = audioOnlyPreference,
                    rotationSeed = System.currentTimeMillis(),
                    limit = limit,
                    minAffinityScore = 10
                )
            )
        }
    }

    // --- Lyrics & Stream Resolution (CORE untouched) ---
    suspend fun getLyrics(lyricsBrowseId: String): String? = withContext(Dispatchers.IO) {
        runCatching { ytMusicClient.getLyrics(lyricsBrowseId) }.getOrNull()
    }

    suspend fun getTrackLyrics(track: Track, lyricsBrowseId: String?): TrackLyrics? {
        val resolver = lyricsResolver ?: return lyricsBrowseId?.let { id ->
            val plain = getLyrics(id) ?: return null
            val distributed = LyricsResolver.distributePlainLyrics(plain, track.durationMs)
            if (distributed.isEmpty()) null else TrackLyrics(distributed, isSynced = false, sourceLabel = "YouTube Music")
        }
        return resolver.resolveLyrics(track) {
            if (!lyricsBrowseId.isNullOrBlank()) getLyrics(lyricsBrowseId) else null
        }
    }

    suspend fun reloadLyrics(track: Track, lyricsBrowseId: String?): TrackLyrics? {
        lyricsResolver?.invalidate(track.videoId)
        return getTrackLyrics(track, lyricsBrowseId)
    }

    suspend fun warmupResolvers() {
        streamResolver.warmup()
    }

    suspend fun resolveStream(videoId: String): Result<ResolvedStream> {
        return streamResolver.resolveAudioStream(videoId)
    }

    fun evictAlternateVideoCache(originalVideoId: String) {
        if (originalVideoId.isNotBlank()) {
            alternateVideoCache.remove(originalVideoId)
        }
    }

    internal fun getCachedAlternateVideoId(originalVideoId: String): String? {
        if (originalVideoId.isBlank()) return null
        val entry = alternateVideoCache[originalVideoId] ?: return null
        val ageMs = alternateClockMs() - entry.cachedAtMs
        if (ageMs < 0L || ageMs >= ALTERNATE_CACHE_TTL_MS || entry.alternateVideoId == originalVideoId) {
            alternateVideoCache.remove(originalVideoId, entry)
            return null
        }
        return entry.alternateVideoId
    }

    internal fun cacheAlternateVideoId(originalVideoId: String, alternateVideoId: String) {
        if (originalVideoId.isBlank() || alternateVideoId.isBlank() || originalVideoId == alternateVideoId) return
        alternateVideoCache[originalVideoId] = CachedAlternateVideo(
            alternateVideoId = alternateVideoId,
            cachedAtMs = alternateClockMs()
        )
    }

    internal fun scoreAlternateCandidate(
        originalTrack: Track,
        candidate: Track,
        fromSongsFilter: Boolean
    ): ScoredAlternateCandidate? {
        if (candidate.videoId.isBlank() || candidate.videoId == originalTrack.videoId) return null

        val cleanTargetTitle = CatalogAudioFallback.stripDecorations(originalTrack.title)
            .ifBlank { originalTrack.title }
            .trim()
        val isShortTitle = cleanTargetTitle.count { it.isLetter() } <= 8

        val targetArtistsNorm = extractCleanArtistList(originalTrack.artist)
        val candArtistNormList = extractCleanArtistList(candidate.artist)
        val candArtistFullNorm = CatalogAudioFallback.normalizeForMatch(
            candidate.artist
                .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("vevo$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+(official|oficial)$", RegexOption.IGNORE_CASE), "")
        )
        val candTitleFullNorm = CatalogAudioFallback.normalizeForMatch(candidate.title)

        val artistMatchesDirect = targetArtistsNorm.any { targetArt ->
            candArtistNormList.any { candArt ->
                candArt == targetArt ||
                    (candArt.length >= 4 && targetArt.length >= 4 && candArt.replace(" ", "") == targetArt.replace(" ", ""))
            } || candArtistFullNorm == targetArt
        }

        var effectiveCandTitle = candidate.title
        var titleMatchedArtist = false
        val dashIdx = candidate.title.indexOf(" - ").takeIf { it > 1 }
            ?: candidate.title.indexOf(" – ").takeIf { it > 1 }
        if (dashIdx != null && dashIdx < candidate.title.length - 3) {
            val leftPart = candidate.title.substring(0, dashIdx).trim()
            val rightPart = candidate.title.substring(dashIdx + 3).trim()
            val leftArtists = extractCleanArtistList(leftPart)
            val leftNorm = CatalogAudioFallback.normalizeForMatch(leftPart)
            val leftMatchesTarget = targetArtistsNorm.any { targetArt ->
                leftNorm == targetArt || leftArtists.any { la -> la == targetArt }
            }
            if (leftMatchesTarget && rightPart.isNotBlank()) {
                effectiveCandTitle = rightPart
                titleMatchedArtist = true
            }
        } else if (!artistMatchesDirect && targetArtistsNorm.isNotEmpty()) {
            val paddedCandTitle = " $candTitleFullNorm "
            titleMatchedArtist = targetArtistsNorm.any { targetArt ->
                targetArt.length >= 4 && paddedCandTitle.contains(" $targetArt ")
            }
        }

        if (isShortTitle && targetArtistsNorm.isNotEmpty()) {
            val isExplicitLyricOrAudioUpload = candTitleFullNorm.contains("lyric") ||
                candTitleFullNorm.contains("letra") ||
                candTitleFullNorm.contains("audio") ||
                candTitleFullNorm.contains("official")
            val artistGuardPassed = artistMatchesDirect || (titleMatchedArtist && isExplicitLyricOrAudioUpload)
            if (!artistGuardPassed) {
                return null
            }
        }

        val effectiveArtistForScore = when {
            artistMatchesDirect -> candidate.artist
            titleMatchedArtist && (candTitleFullNorm.contains("lyric") || candTitleFullNorm.contains("letra") ||
                candTitleFullNorm.contains("audio") || candTitleFullNorm.contains("official") ||
                candTitleFullNorm.contains("video")) -> {
                targetArtistsNorm.firstOrNull() ?: originalTrack.artist
            }
            else -> candidate.artist
        }

        var baseScore = CatalogAudioFallback.scoreCatalogCandidate(
            targetTitle = originalTrack.title,
            targetArtist = originalTrack.artist,
            targetDurationMs = originalTrack.durationMs,
            candTitle = effectiveCandTitle,
            candArtist = effectiveArtistForScore,
            candDurationSec = (candidate.durationMs / 1000L).toInt(),
            isVerified = true
        )
        if (baseScore == Int.MIN_VALUE) return null

        if (!artistMatchesDirect && titleMatchedArtist) {
            baseScore -= 14
        }

        val durDeltaMs = if (originalTrack.durationMs > 0L && candidate.durationMs > 0L) {
            abs(originalTrack.durationMs - candidate.durationMs)
        } else {
            Long.MAX_VALUE
        }
        val minRequiredScore = if (artistMatchesDirect && durDeltaMs <= 8_000L) 110 else 115
        if (baseScore < minRequiredScore) return null

        val candLower = candidate.title.lowercase()
        val isLyric = candLower.contains("lyric") || candLower.contains("lyrics") || candLower.contains("letra")
        val isVideoClip = isVideoHeavyUpload(candidate) || candLower.contains("video")
        val isOfficialAudio = candLower.contains("official audio") ||
            candLower.contains("audio oficial") ||
            (!isLyric && !isVideoClip && (candLower.contains("audio") || candidate.artist.contains("topic", ignoreCase = true)))

        val tier = when {
            fromSongsFilter && !isVideoClip && !isLyric -> AlternatePriorityTier.YTM_SONG
            isOfficialAudio || (!isLyric && !isVideoClip && artistMatchesDirect) -> AlternatePriorityTier.OFFICIAL_AUDIO
            isLyric -> AlternatePriorityTier.LYRIC_VIDEO
            else -> AlternatePriorityTier.OFFICIAL_VIDEO
        }

        val adjustedScore = if (audioOnlyPreference && isVideoHeavyUpload(candidate)) baseScore - 12 else baseScore
        if (adjustedScore < minRequiredScore) return null

        return ScoredAlternateCandidate(
            track = candidate,
            score = adjustedScore,
            tier = tier
        )
    }

    private fun extractCleanArtistList(rawArtist: String): List<String> {
        val primarySeg = rawArtist
            .split("•", "·")
            .map { it.trim() }
            .firstOrNull { seg ->
                val low = seg.lowercase()
                seg.isNotBlank() &&
                    low !in setOf("song", "canción", "cancion", "video", "album", "álbum", "playlist", "single", "sencillo", "ep") &&
                    !low.contains("views") && !low.contains("vistas") && !low.contains("plays") &&
                    !Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$").matches(seg)
            } ?: rawArtist
        return primarySeg
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("vevo$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(official|oficial)$", RegexOption.IGNORE_CASE), "")
            .split(",", "&", " feat.", " feat ", " ft.", " ft ", " x ", " X ", ";", "/")
            .map { CatalogAudioFallback.normalizeForMatch(it) }
            .filter { it.isNotBlank() && it !in setOf("youtube music", "artista desconocido", "various artists", "topic") }
            .distinct()
    }

    internal fun isMusicVideoSource(track: Track): Boolean {
        if (isVideoHeavyUpload(track)) return true
        val tLow = track.title.lowercase()
        val aLow = track.artist.lowercase()
        return tLow.contains("official video") ||
            tLow.contains("music video") ||
            tLow.contains("video oficial") ||
            tLow.contains("(mv)") ||
            tLow.contains("[mv]") ||
            tLow.contains(" m/v") ||
            aLow.endsWith("vevo")
    }

    private suspend fun probeRankedAlternates(
        originalTrack: Track,
        rankedCandidates: List<ScoredAlternateCandidate>,
        allowHls: Boolean
    ): Pair<ScoredAlternateCandidate, ResolvedStream>? {
        if (rankedCandidates.isEmpty()) return null
        rankedCandidates.forEach { entry ->
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Candidato ${entry.track.videoId} '${entry.track.title}' (${entry.track.artist}) [${entry.tier.label}] score=${entry.score}"
            )
            Log.i(
                "Sonora",
                "AltStream candidate orig=${originalTrack.videoId} cand=${entry.track.videoId} tier=${entry.tier.label} score=${entry.score} title='${entry.track.title}'"
            )
        }

        return withTimeoutOrNull(6_000L) {
            coroutineScope {
                val jobs = rankedCandidates.map { entry ->
                    entry to async {
                        val stream = streamResolver.resolveAudioStreamFast(entry.track, allowHls = allowHls)
                            .getOrNull()
                            ?.copy(sourceVideoId = entry.track.videoId)
                        PlaybackDiagnostics.recordAlternateEvent(
                            originalTrack.videoId,
                            "Probe ${entry.track.videoId} (score=${entry.score}): ${if (stream != null) "PLAYABLE (${stream.codecLabel})" else "FAILED"}"
                        )
                        stream
                    }
                }
                var picked: Pair<ScoredAlternateCandidate, ResolvedStream>? = null
                for ((entry, deferred) in jobs) {
                    val resolved = runCatching { deferred.await() }.getOrNull()
                    if (resolved != null) {
                        picked = entry to resolved
                        break
                    }
                }
                jobs.forEach { (_, job) ->
                    if (!job.isCompleted) job.cancel()
                }
                picked
            }
        }
    }

    private fun rankAlternatePool(
        originalTrack: Track,
        candidates: List<Pair<Track, Boolean>>,
        excludeVideoIds: Set<String>
    ): List<ScoredAlternateCandidate> {
        val bestByVideoId = linkedMapOf<String, ScoredAlternateCandidate>()
        for ((cand, fromSongs) in candidates) {
            if (cand.videoId.isBlank() || cand.videoId == originalTrack.videoId || cand.videoId in excludeVideoIds) {
                continue
            }
            val scored = scoreAlternateCandidate(originalTrack, cand, fromSongsFilter = fromSongs) ?: continue
            val existing = bestByVideoId[cand.videoId]
            if (existing == null ||
                scored.tier.rank > existing.tier.rank ||
                (scored.tier.rank == existing.tier.rank && scored.score > existing.score)
            ) {
                bestByVideoId[cand.videoId] = scored
            }
        }
        return bestByVideoId.values
            .sortedWith(compareByDescending<ScoredAlternateCandidate> { it.tier.rank }.thenByDescending { it.score })
            .take(5)
    }

    suspend fun findAlternatePlayableStream(
        originalTrack: Track,
        excludeVideoIds: Set<String> = emptySet(),
        allowHls: Boolean = true
    ): ResolvedStream? {
        PlaybackDiagnostics.updateTrackInfo(originalTrack.videoId, originalTrack.title, originalTrack.artist)

        getCachedAlternateVideoId(originalTrack.videoId)
            ?.takeIf { it !in excludeVideoIds }
            ?.let { cachedAltId ->
                Log.i("Sonora", "AltStream cache hit original=${originalTrack.videoId} alt=$cachedAltId")
                PlaybackDiagnostics.recordAlternateEvent(originalTrack.videoId, "Caché 24h hit: $cachedAltId")
                val cachedTrack = originalTrack.copy(videoId = cachedAltId)
                val resolved = streamResolver.resolveAudioStreamFast(cachedTrack, allowHls = allowHls)
                    .getOrNull()
                    ?.copy(sourceVideoId = cachedAltId)
                if (resolved != null) {
                    PlaybackDiagnostics.recordAlternateEvent(originalTrack.videoId, "Probe caché $cachedAltId: PLAYABLE")
                    streamResolver.recordResolvedAlternate(originalTrack.videoId, cachedAltId)
                    return resolved
                }
                PlaybackDiagnostics.recordAlternateEvent(originalTrack.videoId, "Probe caché $cachedAltId: FAILED (descartado)")
                Log.w("Sonora", "AltStream cached alt failed; evicting original=${originalTrack.videoId} alt=$cachedAltId")
                evictAlternateVideoCache(originalTrack.videoId)
            }

        val cleanTitle = CatalogAudioFallback.stripDecorations(originalTrack.title)
            .ifBlank { originalTrack.title }
            .trim()
        if (cleanTitle.isBlank()) return null

        val primaryArtist = originalTrack.artist
            .split("•", "·", ",", "&", " feat.", " feat ", " ft.", " ft ")
            .firstOrNull()
            ?.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?.takeIf { it.isNotBlank() && it.lowercase() !in setOf("youtube music", "artista desconocido", "various artists", "topic") }
            .orEmpty()

        val baseQuery = listOf(primaryArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
        val audioQuery = "$baseQuery audio".trim()
        val lyricsQuery = "$baseQuery lyrics".trim()
        val isMvOriginal = isMusicVideoSource(originalTrack)

        Log.i("Sonora", "AltStream lookup start original=${originalTrack.videoId} title='$cleanTitle' mv=$isMvOriginal")

        val testedIds = excludeVideoIds.toMutableSet()

        if (isMvOriginal) {
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Original detectado como video musical -> buscando versión Song primero"
            )
            val songFirstCandidates = withTimeoutOrNull(3_000L) {
                coroutineScope {
                    val ytmSongsJob = async {
                        runCatching { ytMusicClient.search(baseQuery, SearchFilter.SONGS).songs }
                            .getOrDefault(emptyList())
                            .map { it to true }
                    }
                    val newPipeJob = async {
                        newPipeSearchClient?.let { client ->
                            runCatching { client.search(baseQuery, SearchFilter.SONGS).songs }
                                .getOrDefault(emptyList())
                                .map { it to true }
                        }.orEmpty()
                    }
                    ytmSongsJob.await() + newPipeJob.await()
                }
            }.orEmpty()

            val songRanked = rankAlternatePool(originalTrack, songFirstCandidates, testedIds)
            val songWinner = probeRankedAlternates(originalTrack, songRanked, allowHls)
            if (songWinner != null) {
                val (winningEntry, winningStream) = songWinner
                cacheAlternateVideoId(originalTrack.videoId, winningEntry.track.videoId)
                streamResolver.recordResolvedAlternate(originalTrack.videoId, winningEntry.track.videoId)
                Log.i(
                    "Sonora",
                    "AltStream Song-first success original=${originalTrack.videoId} alt=${winningEntry.track.videoId} score=${winningEntry.score} codec=${winningStream.codecLabel}"
                )
                return winningStream
            }
            testedIds.addAll(songRanked.map { it.track.videoId })
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Búsqueda Song sin match reproducible -> ampliando a audio/lyrics/video"
            )
        } else {
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Buscando alternativas: '$baseQuery' / audio / lyrics"
            )
        }

        val candidateWithOrigin = withTimeoutOrNull(4_500L) {
            coroutineScope {
                val ytmSongsJob = if (!isMvOriginal) {
                    async {
                        runCatching { ytMusicClient.search(baseQuery, SearchFilter.SONGS).songs }
                            .getOrDefault(emptyList())
                            .map { it to true }
                    }
                } else null
                val newPipeJob = if (!isMvOriginal) {
                    async {
                        newPipeSearchClient?.let { client ->
                            runCatching { client.search(baseQuery, SearchFilter.SONGS).songs }
                                .getOrDefault(emptyList())
                                .map { it to true }
                        }.orEmpty()
                    }
                } else null
                val ytmAllJob = async {
                    runCatching { ytMusicClient.search(baseQuery, SearchFilter.ALL).songs }
                        .getOrDefault(emptyList())
                        .map { it to false }
                }
                val audioSearchJob = async {
                    runCatching { ytMusicClient.search(audioQuery, SearchFilter.ALL).songs }
                        .getOrDefault(emptyList())
                        .map { it to false }
                }
                val lyricsSearchJob = async {
                    runCatching { ytMusicClient.search(lyricsQuery, SearchFilter.ALL).songs }
                        .getOrDefault(emptyList())
                        .map { it to false }
                }
                (ytmSongsJob?.await().orEmpty()) +
                    (newPipeJob?.await().orEmpty()) +
                    ytmAllJob.await() +
                    audioSearchJob.await() +
                    lyricsSearchJob.await()
            }
        }.orEmpty()

        val rankedCandidates = rankAlternatePool(originalTrack, candidateWithOrigin, testedIds)
        if (rankedCandidates.isEmpty()) {
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Ningún candidato superó el puntaje mínimo (búsqueda=${candidateWithOrigin.size})"
            )
            Log.w("Sonora", "AltStream no candidates passed scoring for original=${originalTrack.videoId}")
            return null
        }

        val winner = probeRankedAlternates(originalTrack, rankedCandidates, allowHls)
        if (winner == null) {
            PlaybackDiagnostics.recordAlternateEvent(
                originalTrack.videoId,
                "Falló el probe en los ${rankedCandidates.size} candidatos alternos"
            )
            Log.w("Sonora", "AltStream probing failed for all ${rankedCandidates.size} candidates original=${originalTrack.videoId}")
            return null
        }

        val (winningEntry, winningStream) = winner
        cacheAlternateVideoId(originalTrack.videoId, winningEntry.track.videoId)
        streamResolver.recordResolvedAlternate(originalTrack.videoId, winningEntry.track.videoId)
        Log.i(
            "Sonora",
            "AltStream success original=${originalTrack.videoId} alt=${winningEntry.track.videoId} tier=${winningEntry.tier.label} score=${winningEntry.score} codec=${winningStream.codecLabel}"
        )
        return winningStream
    }

    suspend fun resolveTrackMetadata(track: Track): ResolvedTrackMetadata = withContext(Dispatchers.IO) {
        if (track.isLocal || track.videoId.isBlank() || track.videoId.startsWith("local_")) {
            return@withContext ResolvedTrackMetadata(videoId = track.videoId)
        }
        val splitNames = splitArtistNames(track.artist)
        val cached = trackMetadataCache[track.videoId]
        if (cached != null && !cached.artistId.isNullOrBlank() && !cached.albumId.isNullOrBlank() &&
            (splitNames.size <= 1 || cached.artists.count { !it.browseId.isNullOrBlank() } >= splitNames.size)
        ) {
            return@withContext cached
        }
        if (!track.artistId.isNullOrBlank() && !track.albumId.isNullOrBlank() && splitNames.size <= 1) {
            val direct = ResolvedTrackMetadata(
                videoId = track.videoId,
                artistId = track.artistId,
                album = track.album,
                albumId = track.albumId,
                artists = splitNames.map { ArtistCredit(name = it, browseId = track.artistId) }
            )
            trackMetadataCache[track.videoId] = direct
            return@withContext direct
        }

        var resolvedArtistId = track.artistId?.takeIf { it.isNotBlank() } ?: cached?.artistId
        var resolvedAlbum = track.album?.takeIf { it.isNotBlank() } ?: cached?.album
        var resolvedAlbumId = track.albumId?.takeIf { it.isNotBlank() } ?: cached?.albumId
        var nextArtists: List<ArtistCredit> = cached?.artists.orEmpty()

        val fromNext = runCatching { ytMusicClient.resolveTrackMetadataFromNext(track.videoId) }.getOrNull()
        if (fromNext != null) {
            if (resolvedArtistId.isNullOrBlank()) resolvedArtistId = fromNext.artistId
            if (resolvedAlbum.isNullOrBlank()) resolvedAlbum = fromNext.album
            if (resolvedAlbumId.isNullOrBlank()) resolvedAlbumId = fromNext.albumId
            if (fromNext.artists.isNotEmpty()) {
                nextArtists = fromNext.artists
            }
        }

        if (resolvedArtistId.isNullOrBlank() || resolvedAlbumId.isNullOrBlank()) {
            val cleanTitle = CatalogAudioFallback.stripDecorations(track.title).ifBlank { track.title }.trim()
            val primaryArtist = splitNames.firstOrNull().orEmpty()
            val query = listOf(primaryArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
            if (query.isNotBlank()) {
                val songHits = runCatching {
                    ytMusicClient.search(query, SearchFilter.SONGS).songs
                }.getOrDefault(emptyList())

                val exactVideoMatch = songHits.firstOrNull { it.videoId == track.videoId }
                val bestScoredMatch = exactVideoMatch ?: songHits.firstOrNull { cand ->
                    (!cand.artistId.isNullOrBlank() || !cand.albumId.isNullOrBlank()) &&
                        scoreAlternateCandidate(track, cand, fromSongsFilter = true) != null
                } ?: songHits.firstOrNull { cand ->
                    val normTargetTitle = CatalogAudioFallback.normalizeForMatch(cleanTitle)
                    val normCandTitle = CatalogAudioFallback.normalizeForMatch(
                        CatalogAudioFallback.stripDecorations(cand.title).ifBlank { cand.title }
                    )
                    normTargetTitle.isNotBlank() && normCandTitle == normTargetTitle &&
                        (!cand.artistId.isNullOrBlank() || !cand.albumId.isNullOrBlank())
                }

                if (bestScoredMatch != null) {
                    if (resolvedArtistId.isNullOrBlank()) resolvedArtistId = bestScoredMatch.artistId
                    if (resolvedAlbum.isNullOrBlank()) resolvedAlbum = bestScoredMatch.album
                    if (resolvedAlbumId.isNullOrBlank()) resolvedAlbumId = bestScoredMatch.albumId
                }
            }
        }

        val mergedArtists = if (splitNames.isNotEmpty()) {
            splitNames.mapIndexed { idx, displayName ->
                val targetNorm = CatalogAudioFallback.normalizeForMatch(displayName)
                val matchedId = nextArtists.firstOrNull { credit ->
                    val creditNorm = CatalogAudioFallback.normalizeForMatch(credit.name)
                    !credit.browseId.isNullOrBlank() && (
                        creditNorm == targetNorm ||
                            (creditNorm.length >= 3 && targetNorm.length >= 3 &&
                                (creditNorm.contains(targetNorm) || targetNorm.contains(creditNorm)))
                        )
                }?.browseId ?: if (idx == 0) resolvedArtistId else null
                ArtistCredit(name = displayName, browseId = matchedId)
            }
        } else {
            nextArtists
        }

        val result = ResolvedTrackMetadata(
            videoId = track.videoId,
            artistId = resolvedArtistId,
            album = resolvedAlbum,
            albumId = resolvedAlbumId,
            artists = mergedArtists
        )
        if (!resolvedArtistId.isNullOrBlank() || !resolvedAlbumId.isNullOrBlank() || mergedArtists.any { !it.browseId.isNullOrBlank() }) {
            trackMetadataCache[track.videoId] = result
            runCatching {
                libraryDao.updateLikedSongMetadata(track.videoId, resolvedArtistId, resolvedAlbum, resolvedAlbumId)
                libraryDao.updatePlaylistTrackMetadata(track.videoId, resolvedArtistId, resolvedAlbum, resolvedAlbumId)
                libraryDao.updateRecentTrackMetadata(track.videoId, resolvedArtistId, resolvedAlbum, resolvedAlbumId)
            }
        }
        result
    }

    suspend fun resolveArtistBrowseId(artistName: String): String? = withContext(Dispatchers.IO) {
        val clean = artistName.trim()
        if (clean.isBlank()) return@withContext null
        val targetNorm = CatalogAudioFallback.normalizeForMatch(clean)
        val candidates = runCatching {
            ytMusicClient.search(clean, SearchFilter.ARTISTS).artists
        }.getOrDefault(emptyList())
        candidates.firstOrNull {
            CatalogAudioFallback.normalizeForMatch(it.title) == targetNorm
        }?.id ?: candidates.firstOrNull {
            val candNorm = CatalogAudioFallback.normalizeForMatch(it.title)
            candNorm.contains(targetNorm) || targetNorm.contains(candNorm)
        }?.id ?: candidates.firstOrNull()?.id
    }

    fun clearStreamCache() {
        streamResolver.clearCache()
    }

    // --- Local Library & History Delegates ---
    suspend fun clearPlaybackHistory() = localLibraryHelper.clearPlaybackHistory()

    suspend fun clearSearchHistory() = localLibraryHelper.clearSearchHistory()

    fun observeLikedSongs(): Flow<List<Track>> = localLibraryHelper.observeLikedSongs()

    fun observeIsLiked(videoId: String): Flow<Boolean> = localLibraryHelper.observeIsLiked(videoId)

    suspend fun isLikedOnce(videoId: String): Boolean = localLibraryHelper.isLikedOnce(videoId)

    fun observeIsDisliked(videoId: String): Flow<Boolean> = localLibraryHelper.observeIsDisliked(videoId)

    suspend fun isDislikedOnce(videoId: String): Boolean = localLibraryHelper.isDislikedOnce(videoId)

    fun observeDislikedVideoIds(): Flow<Set<String>> = localLibraryHelper.observeDislikedVideoIds()

    suspend fun getDislikedVideoIdsOnce(): Set<String> = localLibraryHelper.getDislikedVideoIdsOnce()

    suspend fun toggleLike(track: Track): Boolean = localLibraryHelper.toggleLike(track)

    suspend fun setLikeStatus(track: Track, liked: Boolean): Boolean =
        localLibraryHelper.setLikeStatus(track, liked)

    suspend fun toggleDislike(track: Track): Boolean = localLibraryHelper.toggleDislike(track)

    suspend fun setDislikeStatus(track: Track, disliked: Boolean): Boolean =
        localLibraryHelper.setDislikeStatus(track, disliked)

    fun observePlaylists(): Flow<List<PlaylistEntity>> = localLibraryHelper.observePlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = localLibraryHelper.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        localLibraryHelper.observePlaylistTracks(playlistId)

    fun observePlaylistTrackCount(playlistId: Long): Flow<Int> =
        localLibraryHelper.observePlaylistTrackCount(playlistId)

    suspend fun createPlaylist(name: String, description: String = ""): Long =
        localLibraryHelper.createPlaylist(name, description)

    suspend fun deletePlaylist(playlistId: Long) = localLibraryHelper.deletePlaylist(playlistId)

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) =
        localLibraryHelper.addTrackToPlaylist(playlistId, track)

    suspend fun removeTrackFromPlaylist(playlistId: Long, videoId: String) =
        localLibraryHelper.removeTrackFromPlaylist(playlistId, videoId)

    fun observeRecentTracks(): Flow<List<Track>> = localLibraryHelper.observeRecentTracks()

    fun observeMostPlayedTracks(): Flow<List<Track>> = localLibraryHelper.observeMostPlayedTracks()

    suspend fun loadInitialYouTubeHistoryIfNeeded() = syncHelper.loadInitialYouTubeHistoryIfNeeded()

    suspend fun loadMoreYouTubeHistory() = syncHelper.loadMoreYouTubeHistory()

    fun observeListeningHistory(): Flow<List<HistoryDayGroup>> = syncHelper.observeListeningHistory()

    fun observeReplayStats(period: StatsPeriod = StatsPeriod.ALL): Flow<ListeningStatsSummary> =
        libraryDao.observeListeningHistory().map { rows ->
            computeStatsSummaryForHistory(
                entries = rows.map { it.toHistoryEntry() },
                period = period
            )
        }.flowOn(Dispatchers.Default)

    fun observeListeningStats(): Flow<ListeningStatsSummary> = observeReplayStats(StatsPeriod.ALL)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observeDetailedStats(period: StatsPeriod = StatsPeriod.MONTH): Flow<DetailedStatsSummary> =
        combine(
            libraryDao.observeListeningHistoryCount(),
            libraryDao.observeDownloadedTracksCount()
        ) { _, _ -> period }
            .mapLatest { selectedPeriod -> loadDetailedStats(selectedPeriod) }
            .flowOn(Dispatchers.IO)

    suspend fun loadDetailedStats(
        period: StatsPeriod = StatsPeriod.MONTH,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DetailedStatsSummary = withContext(Dispatchers.IO) {
        val sinceMs = MusicHistoryStatsHelper.periodCutoffMs(period, nowMs, zoneId)
        val monthStartMs = MusicHistoryStatsHelper.currentMonthStartMs(nowMs, zoneId)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()

        val totals = libraryDao.getStatsTotalsSince(sinceMs)
        val topTrackRows = libraryDao.getTopTracksSince(sinceMs, limit = 25)
        val topArtistRows = libraryDao.getTopArtistsSince(sinceMs, limit = 15)
        val hourlyRows = libraryDao.getHourlyBucketsSince(sinceMs)
        val playDaysAsc = libraryDao.getDistinctPlayDaysAsc()
        val discoveredThisMonth = libraryDao.getNewTracksDiscoveredSince(monthStartMs)
        val downloadStats = libraryDao.getDownloadStorageStats()

        val (currentStreak, longestStreak) = MusicHistoryStatsHelper.computeStreaksFromDayStrings(
            dayKeysAsc = playDaysAsc,
            today = today
        )
        val topTracks = topTrackRows.take(10).map { row ->
            TrackPlayStat(
                track = Track(
                    videoId = row.videoId,
                    title = row.title,
                    artist = row.artist,
                    artistId = row.artistId,
                    album = row.album,
                    albumId = row.albumId,
                    artworkUrl = row.artworkUrl,
                    durationText = row.durationText,
                    durationMs = row.durationMs
                ),
                playCount = row.playCount
            )
        }
        val topArtists = topArtistRows.take(8).map { row ->
            ArtistPlayStat(
                artist = row.artist,
                totalPlays = row.totalPlays,
                estimatedMinutes = row.totalMs / 60_000L
            )
        }
        val topGenres = MusicHistoryStatsHelper.inferTopGenres(topTrackRows)
        val hourly = MusicHistoryStatsHelper.buildHourlyDistribution(hourlyRows)

        DetailedStatsSummary(
            period = period,
            totalPlays = totals.totalPlays,
            uniqueTracks = totals.uniqueTracks,
            estimatedMinutes = totals.totalMs / 60_000L,
            totalListenedMs = totals.totalMs,
            topTracks = topTracks,
            topArtists = topArtists,
            topGenres = topGenres,
            hourlyDistribution = hourly,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            newTracksDiscoveredThisMonth = discoveredThisMonth,
            downloadedTracksCount = downloadStats.count,
            downloadedBytes = downloadStats.totalBytes
        )
    }

    suspend fun recordListeningSession(
        track: Track,
        playedAtMs: Long = System.currentTimeMillis(),
        listenedMs: Long = 0L
    ): Long = localLibraryHelper.recordListeningSession(track, playedAtMs, listenedMs)

    suspend fun updateListeningSessionDuration(rowId: Long, listenedMs: Long) =
        localLibraryHelper.updateListeningSessionDuration(rowId, listenedMs)

    suspend fun recordPlay(track: Track) {
        recordListeningSession(
            track = track,
            playedAtMs = System.currentTimeMillis(),
            listenedMs = track.durationMs.takeIf { it > 0L } ?: 0L
        )
    }

    fun observeSavedCollections(): Flow<List<BrowseCard>> = localLibraryHelper.observeSavedCollections()

    fun observeIsCollectionSaved(browseId: String): Flow<Boolean> =
        localLibraryHelper.observeIsCollectionSaved(browseId)

    suspend fun toggleSaveCollection(card: BrowseCard, currentlySaved: Boolean) =
        localLibraryHelper.toggleSaveCollection(card, currentlySaved)

    suspend fun createYouTubePlaylist(
        title: String,
        description: String = "",
        videoIds: List<String> = emptyList()
    ): Result<String> = runCatching {
        withContext(Dispatchers.IO) {
            ytMusicClient.createYouTubePlaylist(title, description, videoIds)
                ?: throw IllegalStateException("Inicia sesión con YouTube Music para crear playlists en tu cuenta.")
        }
    }

    suspend fun addTrackToYouTubePlaylist(playlistBrowseId: String, videoId: String): Result<Boolean> = runCatching {
        withContext(Dispatchers.IO) {
            ytMusicClient.addVideoToYouTubePlaylist(playlistBrowseId, videoId)
        }
    }

    fun observeSearchHistory(): Flow<List<String>> = localLibraryHelper.observeSearchHistory()

    suspend fun deleteSearchHistory(query: String) = localLibraryHelper.deleteSearchHistory(query)

    fun observeDownloadedTracks(): Flow<List<DownloadedTrackEntity>> =
        localLibraryHelper.observeDownloadedTracks()

    fun observeIsDownloaded(videoId: String): Flow<Boolean> = localLibraryHelper.observeIsDownloaded(videoId)

    fun observePlaylistTransitions(playlistId: Long): Flow<List<PlaylistTransitionSpec>> =
        localLibraryHelper.observePlaylistTransitions(playlistId)

    suspend fun getPlaylistTransitionsOnce(playlistId: Long): List<PlaylistTransitionSpec> =
        localLibraryHelper.getPlaylistTransitionsOnce(playlistId)

    suspend fun savePlaylistTransition(spec: PlaylistTransitionSpec) =
        localLibraryHelper.savePlaylistTransition(spec)

    suspend fun deletePlaylistTransition(playlistId: Long, fromVideoId: String, toVideoId: String) =
        localLibraryHelper.deletePlaylistTransition(playlistId, fromVideoId, toVideoId)
}
