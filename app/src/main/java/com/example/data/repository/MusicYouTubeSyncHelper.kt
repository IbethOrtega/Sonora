package com.example.data.repository

import com.example.data.local.AccountSessionEntity
import com.example.data.local.LibraryDao
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.PendingDislikeOpEntity
import com.example.data.local.PendingLikeOpEntity
import com.example.data.local.toHistoryEntry
import com.example.data.local.toTrack
import com.example.data.local.toYtLikedSongEntity
import com.example.data.network.StreamResolver
import com.example.data.network.YouTubeMusicClient
import com.example.model.HistoryDayGroup
import com.example.model.Track
import com.example.model.YouTubeAccountInfo
import com.example.model.YouTubeAuthSessionPayload
import com.example.model.YouTubeHistorySection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId

internal class MusicYouTubeSyncHelper(
    private val ytMusicClient: YouTubeMusicClient,
    private val streamResolver: StreamResolver,
    private val libraryDao: LibraryDao,
    private val clockMs: () -> Long
) {
    private val _isLoadingMoreHistory = MutableStateFlow(false)
    val isLoadingMoreHistory: StateFlow<Boolean> = _isLoadingMoreHistory.asStateFlow()

    private val _hasMoreYouTubeHistory = MutableStateFlow(false)
    val hasMoreYouTubeHistory: Flow<Boolean> = _hasMoreYouTubeHistory.asStateFlow()

    private val _syncDiagnostics = MutableStateFlow(YouTubeSyncDiagnostics())
    val syncDiagnostics: StateFlow<YouTubeSyncDiagnostics> = _syncDiagnostics.asStateFlow()

    private val _likeQueuedNotices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val likeQueuedNotices: SharedFlow<String> = _likeQueuedNotices.asSharedFlow()

    val likesSyncMutex = Mutex()
    private val historyPaginationMutex = Mutex()

    @Volatile
    private var historyContinuationToken: String? = null

    @Volatile
    private var initialHistoryLoadedForSession = false

    suspend fun restoreSessionOnStartup(): AccountSessionEntity? = withContext(Dispatchers.IO) {
        val session = runCatching { libraryDao.getAccountSession() }.getOrNull() ?: return@withContext null
        val payload = YouTubeAuthSessionPayload(
            cookies = session.cookies,
            visitorData = session.visitorData,
            dataSyncId = session.dataSyncId,
            delegatedSessionId = session.delegatedSessionId,
            authUser = session.authUser,
            clientVersion = session.clientVersion
        )
        ytMusicClient.setSessionContext(payload)
        streamResolver.setSessionContext(payload)
        session
    }

    suspend fun connectYouTubeAccount(payload: YouTubeAuthSessionPayload): Result<YouTubeAccountInfo> = runCatching {
        withContext(Dispatchers.IO) {
            if (payload.cookies.isBlank()) {
                throw IllegalArgumentException("No se recibieron cookies de sesión válidas.")
            }
            ytMusicClient.setSessionContext(payload)
            streamResolver.setSessionContext(payload)
            val refreshedPayload = ytMusicClient.ensureSessionBootstrapped() ?: payload
            streamResolver.setSessionContext(refreshedPayload)

            val account = ytMusicClient.getAccountInfo()
                ?: YouTubeAccountInfo(name = "Cuenta de YouTube Music")
            libraryDao.saveAccountSession(
                AccountSessionEntity(
                    id = 1,
                    cookies = refreshedPayload.cookies,
                    accountName = account.name,
                    accountHandle = account.handle,
                    avatarUrl = account.avatarUrl,
                    visitorData = refreshedPayload.visitorData,
                    dataSyncId = refreshedPayload.dataSyncId,
                    delegatedSessionId = refreshedPayload.delegatedSessionId,
                    authUser = refreshedPayload.authUser,
                    clientVersion = refreshedPayload.clientVersion,
                    connectedAt = clockMs()
                )
            )
            initialHistoryLoadedForSession = false
            historyContinuationToken = null
            account
        }
    }

    suspend fun disconnectYouTubeAccount() = withContext(Dispatchers.IO) {
        ytMusicClient.setSessionContext(null)
        streamResolver.setSessionContext(null)
        libraryDao.clearAccountSession()
        libraryDao.clearYtLikedSongs()
        libraryDao.clearPendingLikeOps()
        libraryDao.clearPendingDislikeOps()
        historyContinuationToken = null
        initialHistoryLoadedForSession = false
        _hasMoreYouTubeHistory.value = false
        _syncDiagnostics.value = YouTubeSyncDiagnostics()
    }

    suspend fun syncYouTubeLibrary(): Result<SyncedYouTubeLibrary> = runCatching {
        withContext(Dispatchers.IO) {
            if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
                restoreSessionOnStartup()
            }
            if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
                throw IllegalStateException("Inicia sesión en YouTube Music para sincronizar tu biblioteca.")
            }

            processPendingLikeOps(nowMs = clockMs())
            processPendingDislikeOps(nowMs = clockMs())

            coroutineScope {
                val playlistsDef = async { runCatching { ytMusicClient.getLibraryPlaylists() }.getOrDefault(emptyList()) }
                val collectionsDef = async { runCatching { ytMusicClient.getLibrarySavedCollections() }.getOrDefault(emptyList()) }
                val artistsDef = async { runCatching { ytMusicClient.getLibraryArtists() }.getOrDefault(emptyList()) }
                val likedDef = async { runCatching { ytMusicClient.getLibraryLikedSongs() }.getOrDefault(emptyList()) }
                val uploadedDef = async { runCatching { ytMusicClient.getLibraryUploadedSongs() }.getOrDefault(emptyList()) }
                val historyDef = async { runCatching { ytMusicClient.getYouTubeHistoryPage(null) }.getOrNull() }

                val likedSongs = likedDef.await()
                if (likedSongs.isNotEmpty() || ytMusicClient.getCurrentSessionContext()?.cookies?.isNotBlank() == true) {
                    applyServerLikedSongsWithPendingOverlay(likedSongs, nowMs = clockMs())
                    _syncDiagnostics.update { it.copy(lastLikesSyncAtMs = clockMs()) }
                }

                val historyPage = historyDef.await()
                val insertedCount = if (historyPage != null && historyPage.sections.isNotEmpty()) {
                    historyContinuationToken = historyPage.nextContinuationToken
                    _hasMoreYouTubeHistory.value = !historyContinuationToken.isNullOrBlank()
                    initialHistoryLoadedForSession = true
                    insertHistorySectionsBatch(historyPage.sections, nowMs = clockMs())
                } else {
                    0
                }

                _syncDiagnostics.update {
                    it.copy(
                        lastHistorySyncAtMs = clockMs(),
                        lastHistoryInsertedCount = insertedCount,
                        lastHistoryError = null
                    )
                }

                SyncedYouTubeLibrary(
                    playlists = playlistsDef.await(),
                    likedSongs = libraryDao.getYtLikedSongsOnce().map { it.toTrack() }.ifEmpty { likedSongs },
                    historyTracks = historyPage?.flatTracks.orEmpty(),
                    savedCollections = collectionsDef.await(),
                    artists = artistsDef.await(),
                    uploadedSongs = uploadedDef.await(),
                    newlyInsertedHistoryCount = insertedCount
                )
            }
        }
    }.onFailure { err ->
        _syncDiagnostics.update { it.copy(lastHistoryError = err.localizedMessage ?: "Error al sincronizar") }
    }

    suspend fun syncYouTubeHistoryOnly(maxPages: Int = 3): Result<YouTubeHistorySyncResult> = runCatching {
        withContext(Dispatchers.IO) {
            if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
                restoreSessionOnStartup()
            }
            val nowMs = clockMs()
            val allSections = mutableListOf<YouTubeHistorySection>()
            var fetchedCount = 0
            var token: String? = null
            var pagesFetched = 0

            while (pagesFetched < maxPages.coerceAtLeast(1)) {
                val page = ytMusicClient.getYouTubeHistoryPage(token)
                pagesFetched++
                if (page.sections.isEmpty()) {
                    token = null
                    break
                }
                allSections.addAll(page.sections)
                fetchedCount += page.flatTracks.size
                token = page.nextContinuationToken
                if (token.isNullOrBlank()) break
            }

            if (pagesFetched > 0) {
                historyContinuationToken = token
                _hasMoreYouTubeHistory.value = !token.isNullOrBlank()
                initialHistoryLoadedForSession = true
            }

            val inserted = insertHistorySectionsBatch(allSections, nowMs = nowMs)
            _syncDiagnostics.update {
                it.copy(
                    lastHistorySyncAtMs = nowMs,
                    lastHistoryInsertedCount = inserted,
                    lastHistoryError = null
                )
            }
            YouTubeHistorySyncResult(
                insertedOrUpdatedCount = inserted,
                fetchedTrackCount = fetchedCount,
                sections = allSections,
                syncedAtMs = nowMs
            )
        }
    }.onFailure { err ->
        _syncDiagnostics.update { it.copy(lastHistoryError = err.localizedMessage ?: "Error en historial") }
    }

    suspend fun syncYouTubeLikesOnly(): Result<List<Track>> = runCatching {
        withContext(Dispatchers.IO) {
            if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
                restoreSessionOnStartup()
            }
            processPendingLikeOps(nowMs = clockMs())
            val serverLiked = ytMusicClient.getLibraryLikedSongs()
            applyServerLikedSongsWithPendingOverlay(serverLiked, nowMs = clockMs())
            _syncDiagnostics.update { it.copy(lastLikesSyncAtMs = clockMs(), lastLikeError = null) }
            libraryDao.getYtLikedSongsOnce().map { it.toTrack() }.ifEmpty { serverLiked }
        }
    }

    suspend fun insertHistorySectionsBatch(
        sections: List<YouTubeHistorySection>,
        nowMs: Long = clockMs(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int = withContext(Dispatchers.IO) {
        if (sections.isEmpty()) return@withContext 0
        val candidates = MusicHistoryStatsHelper.calculateSectionPlayedTimestamps(sections, nowMs, zoneId)
        if (candidates.isEmpty()) return@withContext 0
        val existingById = libraryDao.getRecentTracksOnce().associateBy { it.videoId }
        val upserts = MusicHistoryStatsHelper.prepareRecentTrackBatchUpserts(candidates, existingById, nowMs)
        if (upserts.isNotEmpty()) {
            libraryDao.insertRecentTracks(upserts)
            val existingHistory = libraryDao.getAllListeningHistoryOnce()
            val recentThreshold = nowMs - MusicHistoryStatsHelper.HISTORY_DEDUP_WINDOW_MS
            val recentKeys = existingHistory
                .filter { it.playedAtMs >= recentThreshold }
                .map { it.videoId }
                .toHashSet()
            upserts.forEach { recent ->
                if (recent.videoId !in recentKeys && recent.videoId !in existingById.keys) {
                    libraryDao.insertListeningHistory(
                        ListeningHistoryEntity(
                            videoId = recent.videoId,
                            title = recent.title,
                            artist = recent.artist,
                            artistId = recent.artistId,
                            album = recent.album,
                            albumId = recent.albumId,
                            artworkUrl = recent.artworkUrl,
                            durationText = recent.durationText,
                            durationMs = recent.durationMs,
                            playedAtMs = recent.playedAt,
                            listenedMs = MusicHistoryStatsHelper.resolveStepDurationMs(recent.toTrack())
                        )
                    )
                }
            }
        }
        upserts.size
    }

    suspend fun applyServerLikedSongsWithPendingOverlay(
        serverLiked: List<Track>,
        nowMs: Long = clockMs()
    ) = withContext(Dispatchers.IO) {
        likesSyncMutex.withLock {
            val previousYtIds = libraryDao.getYtLikedSongsOnce().map { it.videoId }.toSet()
            val pendingOps = libraryDao.getPendingLikeOpsOnce()
            val pendingLikedOps = pendingOps.filter { it.liked }.sortedByDescending { it.createdAtMs }
            val pendingLikedIds = pendingLikedOps.map { it.videoId }.toSet()
            val pendingUnlikedIds = pendingOps.filter { !it.liked }.map { it.videoId }.toSet()

            val serverFiltered = serverLiked.filter { it.videoId.isNotBlank() && it.videoId !in pendingUnlikedIds }
            val serverIds = serverFiltered.map { it.videoId }.toSet()

            val combinedEntities = mutableListOf<com.example.data.local.YtLikedSongEntity>()
            val seenIds = mutableSetOf<String>()
            var pos = -pendingLikedOps.size

            pendingLikedOps.forEach { op ->
                if (op.videoId.isNotBlank() && seenIds.add(op.videoId)) {
                    combinedEntities.add(op.toYtLikedSongEntity(positionIndex = pos++))
                }
            }
            serverFiltered.forEachIndexed { idx, track ->
                if (seenIds.add(track.videoId)) {
                    combinedEntities.add(
                        com.example.data.local.YtLikedSongEntity(
                            videoId = track.videoId,
                            title = track.title,
                            artist = track.artist,
                            artistId = track.artistId,
                            album = track.album,
                            albumId = track.albumId,
                            artworkUrl = track.artworkUrl,
                            durationText = track.durationText,
                            durationMs = track.durationMs,
                            isExplicit = track.isExplicit,
                            positionIndex = idx,
                            syncedAtMs = nowMs
                        )
                    )
                }
            }

            libraryDao.replaceYtLikedSongs(combinedEntities)

            // Sync removals against local liked_songs mirror
            pendingUnlikedIds.forEach { id ->
                libraryDao.deleteLikedSong(id)
            }
            previousYtIds.forEach { oldId ->
                if (oldId !in serverIds && oldId !in pendingLikedIds) {
                    libraryDao.deleteLikedSong(oldId)
                }
            }
        }
    }

    suspend fun processPendingLikeOps(
        includeExhausted: Boolean = false,
        nowMs: Long = clockMs()
    ): Int = withContext(Dispatchers.IO) {
        if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
            return@withContext 0
        }
        val ops = libraryDao.getPendingLikeOpsOnce()
        var succeeded = 0
        for (op in ops) {
            if (!includeExhausted && op.attempts >= MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS) continue
            if (op.nextAttemptAtMs > nowMs) continue

            val ok = runCatching { ytMusicClient.setTrackLikeStatus(op.videoId, op.liked) }.getOrDefault(false)
            if (ok) {
                libraryDao.deletePendingLikeOp(op.videoId)
                succeeded++
                _syncDiagnostics.update { it.copy(lastLikeError = null) }
            } else {
                val nextAttempts = op.attempts + 1
                val delayMs = MusicHistoryStatsHelper.computeLikeBackoffMs(nextAttempts)
                val updated: PendingLikeOpEntity = op.copy(
                    attempts = nextAttempts,
                    nextAttemptAtMs = nowMs + delayMs,
                    lastError = if (nextAttempts >= MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS) {
                        "No se pudo confirmar en YouTube Music"
                    } else {
                        null
                    }
                )
                libraryDao.upsertPendingLikeOp(updated)
                _syncDiagnostics.update { it.copy(lastLikeError = "Error al sincronizar Me gusta con YouTube Music") }
                if (nextAttempts == 1) {
                    _likeQueuedNotices.tryEmit("Me gusta guardado localmente; se reintentará en segundo plano")
                }
            }
        }
        succeeded
    }

    suspend fun getNextPendingLikeRetryDelayMs(nowMs: Long = clockMs()): Long? = withContext(Dispatchers.IO) {
        val nextAt = libraryDao.getPendingLikeOpsOnce()
            .filter { it.attempts < MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS }
            .minOfOrNull { it.nextAttemptAtMs }
            ?: return@withContext null
        (nextAt - nowMs).coerceAtLeast(250L)
    }

    suspend fun processPendingDislikeOps(
        includeExhausted: Boolean = false,
        nowMs: Long = clockMs()
    ): Int = withContext(Dispatchers.IO) {
        if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
            return@withContext 0
        }
        val ops = libraryDao.getPendingDislikeOpsOnce()
        var succeeded = 0
        for (op in ops) {
            if (!includeExhausted && op.attempts >= MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS) continue
            if (op.nextAttemptAtMs > nowMs) continue

            val ok = runCatching { ytMusicClient.setTrackDislikeStatus(op.videoId, op.disliked) }.getOrDefault(false)
            if (ok) {
                libraryDao.deletePendingDislikeOp(op.videoId)
                succeeded++
            } else {
                val nextAttempts = op.attempts + 1
                val delayMs = MusicHistoryStatsHelper.computeLikeBackoffMs(nextAttempts)
                val updated: PendingDislikeOpEntity = op.copy(
                    attempts = nextAttempts,
                    nextAttemptAtMs = nowMs + delayMs,
                    lastError = if (nextAttempts >= MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS) {
                        "No se pudo confirmar en YouTube Music"
                    } else {
                        null
                    }
                )
                libraryDao.upsertPendingDislikeOp(updated)
            }
        }
        succeeded
    }

    suspend fun getNextPendingDislikeRetryDelayMs(nowMs: Long = clockMs()): Long? = withContext(Dispatchers.IO) {
        val nextAt = libraryDao.getPendingDislikeOpsOnce()
            .filter { it.attempts < MusicHistoryStatsHelper.MAX_LIKE_RETRY_ATTEMPTS }
            .minOfOrNull { it.nextAttemptAtMs }
            ?: return@withContext null
        (nextAt - nowMs).coerceAtLeast(250L)
    }

    suspend fun loadInitialYouTubeHistoryIfNeeded() = withContext(Dispatchers.IO) {
        if (initialHistoryLoadedForSession) return@withContext
        if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) {
            restoreSessionOnStartup()
        }
        if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) return@withContext
        historyPaginationMutex.withLock {
            if (initialHistoryLoadedForSession) return@withLock
            _isLoadingMoreHistory.value = true
            try {
                val page = runCatching { ytMusicClient.getYouTubeHistoryPage(null) }.getOrNull()
                if (page != null) {
                    if (page.sections.isNotEmpty()) {
                        insertHistorySectionsBatch(page.sections, nowMs = clockMs())
                    }
                    historyContinuationToken = page.nextContinuationToken
                    _hasMoreYouTubeHistory.value = !page.nextContinuationToken.isNullOrBlank()
                    initialHistoryLoadedForSession = true
                }
            } finally {
                _isLoadingMoreHistory.value = false
            }
        }
    }

    suspend fun loadMoreYouTubeHistory() = withContext(Dispatchers.IO) {
        val token = historyContinuationToken?.takeIf { it.isNotBlank() } ?: run {
            _hasMoreYouTubeHistory.value = false
            return@withContext
        }
        if (ytMusicClient.getCurrentSessionContext()?.cookies.isNullOrBlank()) return@withContext
        historyPaginationMutex.withLock {
            val currentToken = historyContinuationToken?.takeIf { it.isNotBlank() } ?: return@withLock
            _isLoadingMoreHistory.value = true
            try {
                val page = runCatching { ytMusicClient.getYouTubeHistoryPage(currentToken) }.getOrNull()
                if (page != null) {
                    if (page.sections.isNotEmpty()) {
                        insertHistorySectionsBatch(page.sections, nowMs = clockMs())
                    }
                    historyContinuationToken = page.nextContinuationToken
                    _hasMoreYouTubeHistory.value = !page.nextContinuationToken.isNullOrBlank()
                }
            } finally {
                _isLoadingMoreHistory.value = false
            }
        }
    }

    fun observeListeningHistory(): Flow<List<HistoryDayGroup>> =
        libraryDao.observeListeningHistory().map { rows ->
            MusicHistoryStatsHelper.groupHistoryEntriesByDay(
                entries = rows.map { it.toHistoryEntry() }
            )
        }.flowOn(Dispatchers.Default)
}
