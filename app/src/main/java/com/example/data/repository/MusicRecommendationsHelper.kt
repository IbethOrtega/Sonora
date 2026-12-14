package com.example.data.repository

import com.example.data.local.LibraryDao
import com.example.data.local.toTrack
import com.example.data.network.YouTubeMusicClient
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.MoodCategory
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class MusicRecommendationsHelper(
    private val ytMusicClient: YouTubeMusicClient,
    private val libraryDao: LibraryDao
) {
    @Volatile
    private var cachedDefaultFeed: Pair<List<HomeShelf>, List<HomeFilterChip>>? = null

    @Volatile
    private var lastHomeFetchedAtMs: Long = 0L

    suspend fun getHomeShelves(): Result<List<HomeShelf>> =
        getHomeFeed(chip = null, forceRefresh = false).map { it.first }

    suspend fun getHomeFeed(
        chip: HomeFilterChip? = null,
        forceRefresh: Boolean = false
    ): Result<Pair<List<HomeShelf>, List<HomeFilterChip>>> = runCatching {
        withContext(Dispatchers.IO) {
            val isDefaultChip = chip == null ||
                (chip.params.isNullOrBlank() && chip.fallbackSearchQuery.isNullOrBlank())
            val nowMs = System.currentTimeMillis()
            val cached = cachedDefaultFeed
            if (isDefaultChip && !forceRefresh && cached != null && !isHomeFeedCacheStale(nowMs)) {
                return@withContext cached
            }

            val dislikedIds = runCatching { libraryDao.getDislikedVideoIdsOnce().toSet() }.getOrDefault(emptySet())
            val (rawShelves, chips) = if (isDefaultChip) {
                ytMusicClient.getHomeFeed(params = null)
            } else {
                ytMusicClient.getHomeFeedForChip(chip!!)
            }

            val cleanShelves = filterDislikedFromShelves(rawShelves, dislikedIds)
            val result = cleanShelves to chips
            if (isDefaultChip && cleanShelves.isNotEmpty()) {
                cachedDefaultFeed = result
                lastHomeFetchedAtMs = nowMs
            }
            result
        }
    }

    fun isHomeFeedCacheStale(nowMs: Long = System.currentTimeMillis()): Boolean {
        return lastHomeFetchedAtMs > 0L && (nowMs - lastHomeFetchedAtMs >= HOME_CACHE_TTL_MS)
    }

    suspend fun getExploreData(): Result<Pair<List<HomeShelf>, List<MoodCategory>>> = runCatching {
        withContext(Dispatchers.IO) {
            val dislikedIds = runCatching { libraryDao.getDislikedVideoIdsOnce().toSet() }.getOrDefault(emptySet())
            val (shelves, moods) = ytMusicClient.getExploreData()
            filterDislikedFromShelves(shelves, dislikedIds) to moods
        }
    }

    suspend fun getPersonalizedRecommendations(
        seedTracks: List<Track>,
        mostPlayedTracks: List<Track> = emptyList(),
        likedTracks: List<Track> = emptyList(),
        homeShelves: List<HomeShelf> = emptyList(),
        refreshSeed: Int = 0
    ): List<HomeShelf> = withContext(Dispatchers.IO) {
        val dislikedIds = runCatching { libraryDao.getDislikedVideoIdsOnce().toSet() }.getOrDefault(emptySet())
        val historyRows = runCatching { libraryDao.getAllListeningHistoryOnce() }.getOrDefault(emptyList())
        val recentRows = runCatching { libraryDao.getRecentTracksOnce() }.getOrDefault(emptyList())
        val nowMs = System.currentTimeMillis()
        val seed = HomeFeedCurator.dailyRotationSeed(nowMs, refreshSeed)
        val (excluded24hIds, excluded24hKeys) = HomeFeedCurator.buildPlayedLast24hExclusion(
            historyRows = historyRows,
            recentRows = recentRows,
            nowMs = nowMs
        )

        val result = mutableListOf<HomeShelf>()
        val slot = HomeFeedCurator.timeOfDaySlot(nowMs)
        val slotTracks = HomeFeedCurator.findTimeOfDayTracks(
            historyRows = historyRows,
            slot = slot,
            excluded24hIds = excluded24hIds + dislikedIds,
            excluded24hDedupeKeys = excluded24hKeys,
            seed = seed,
            limit = 12
        )
        if (slotTracks.isNotEmpty()) {
            result.add(
                HomeShelf(
                    title = slot.title,
                    subtitle = slot.subtitle,
                    tracks = slotTracks,
                    isQuickPicks = true
                )
            )
        }

        val rediscover = HomeFeedCurator.findRediscoverTracks(
            likedTracks = likedTracks,
            historyRows = historyRows,
            excluded24hIds = excluded24hIds + dislikedIds,
            excluded24hDedupeKeys = excluded24hKeys,
            nowMs = nowMs,
            seed = seed,
            limit = 12
        )
        if (rediscover.isNotEmpty()) {
            result.add(
                HomeShelf(
                    title = "Redescubrir favoritos",
                    subtitle = "Canciones que te gustan y hace tiempo no suenan",
                    tracks = rediscover,
                    isQuickPicks = true
                )
            )
        }

        val rotatedSeeds = HomeFeedCurator.rotateDeterministically(
            seedTracks.filter { it.videoId.isNotBlank() && it.videoId !in dislikedIds }.distinctBy { it.videoId },
            seed
        )
        val ytPersonalized = runCatching {
            ytMusicClient.getPersonalizedRecommendations(
                seedTracks = rotatedSeeds,
                mostPlayedTracks = mostPlayedTracks.filter { it.videoId !in dislikedIds },
                likedTracks = likedTracks.filter { it.videoId !in dislikedIds }
            )
        }.getOrDefault(emptyList())

        result.addAll(filterDislikedFromShelves(ytPersonalized, dislikedIds))
        HomeFeedCurator.deduplicateHomeShelves(
            shelves = result,
            excluded24hIds = excluded24hIds + dislikedIds,
            excluded24hDedupeKeys = excluded24hKeys
        )
    }

    suspend fun buildSuggestedSongSet(
        homeShelves: List<HomeShelf>,
        personalizedShelves: List<HomeShelf>,
        recentTracks: List<Track>,
        mostPlayedTracks: List<Track>,
        likedTracks: List<Track>,
        refreshSeed: Int = 0
    ): List<Track> = withContext(Dispatchers.Default) {
        val dislikedIds = withContext(Dispatchers.IO) {
            runCatching { libraryDao.getDislikedVideoIdsOnce().toSet() }.getOrDefault(emptySet())
        }
        val personalizedTracks = personalizedShelves.flatMap { it.tracks }.filter { it.videoId !in dislikedIds }
        val homeTracks = homeShelves.flatMap { it.tracks }.filter { it.videoId !in dislikedIds }
        val expanded = (likedTracks + mostPlayedTracks).filter { it.videoId !in dislikedIds }
        MusicSuggestionsEngine.curateSuggestedSongs(
            personalizedTracks = personalizedTracks,
            expandedTracks = expanded,
            homeTracks = homeTracks,
            userHistoryTracks = recentTracks,
            refreshSeed = refreshSeed,
            limit = 12
        )
    }

    suspend fun getExcludedLast24hForHome(): Pair<Set<String>, Set<String>> = withContext(Dispatchers.IO) {
        val historyRows = runCatching { libraryDao.getAllListeningHistoryOnce() }.getOrDefault(emptyList())
        val recentRows = runCatching { libraryDao.getRecentTracksOnce() }.getOrDefault(emptyList())
        HomeFeedCurator.buildPlayedLast24hExclusion(historyRows = historyRows, recentRows = recentRows)
    }

    suspend fun loadTasteProfile(): TasteProfile = withContext(Dispatchers.IO) {
        val historyRows = runCatching { libraryDao.getAllListeningHistoryOnce() }.getOrDefault(emptyList())
        val likedLocal = runCatching { libraryDao.getAllLikedSongsOnce().map { it.toTrack() } }.getOrDefault(emptyList())
        val ytLiked = runCatching { libraryDao.getYtLikedSongsOnce().map { it.toTrack() } }.getOrDefault(emptyList())
        val recentEntities = runCatching { libraryDao.getRecentTracksOnce() }.getOrDefault(emptyList())
        val combinedLiked = (likedLocal + ytLiked).distinctBy { it.videoId }
        TasteProfileBuilder.build(
            historyRows = historyRows,
            likedTracks = combinedLiked,
            recentTrackEntities = recentEntities
        )
    }

    private fun filterDislikedFromShelves(
        shelves: List<HomeShelf>,
        dislikedIds: Set<String>
    ): List<HomeShelf> {
        if (dislikedIds.isEmpty()) return shelves
        return shelves.mapNotNull { shelf ->
            val cleanTracks = shelf.tracks.filter { it.videoId !in dislikedIds }
            if (cleanTracks.isEmpty() && shelf.items.isEmpty()) null else shelf.copy(tracks = cleanTracks)
        }
    }

    companion object {
        private const val HOME_CACHE_TTL_MS: Long = 30L * 60_000L
    }
}
