package com.example.data.repository

import com.example.data.local.DislikedSongEntity
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.LibraryDao
import com.example.data.local.LikedSongEntity
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.PendingDislikeOpEntity
import com.example.data.local.PendingLikeOpEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.PlaylistTransitionEntity
import com.example.data.local.RecentTrackEntity
import com.example.data.local.SavedCollectionEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.toBrowseCard
import com.example.data.local.toSpec
import com.example.data.local.toTrack
import com.example.data.network.CatalogAudioFallback
import com.example.data.network.SpotifyImporter
import com.example.data.network.YouTubeMusicClient
import com.example.model.BrowseCard
import com.example.model.ItemKind
import com.example.model.PlaylistTransitionSpec
import com.example.model.SearchFilter
import com.example.model.SpotifyImportState
import com.example.model.SpotifyParsedPlaylist
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal class MusicLibraryLocalHelper(
    private val ytMusicClient: YouTubeMusicClient,
    private val spotifyImporter: SpotifyImporter,
    private val libraryDao: LibraryDao,
    private val syncHelper: MusicYouTubeSyncHelper,
    private val clockMs: () -> Long
) {
    fun observeAccountSession() = libraryDao.observeAccountSession()

    fun observeYtLikedSongs(): Flow<List<Track>> =
        libraryDao.observeYtLikedSongs().map { rows -> rows.map { it.toTrack() } }

    fun observeAllLikedSongs(): Flow<List<Track>> = combine(
        libraryDao.observeLikedSongs(),
        libraryDao.observeYtLikedSongs(),
        libraryDao.observePendingLikeOps()
    ) { localRows, ytRows, pendingOps ->
        MusicSuggestionsEngine.mergeUnifiedLikedSongs(
            localRows = localRows,
            ytRows = ytRows,
            pendingOps = pendingOps
        )
    }.flowOn(Dispatchers.Default)

    fun observeAllLikedCount(): Flow<Int> = observeAllLikedSongs().map { it.size }

    fun observeLikedSongs(): Flow<List<Track>> =
        libraryDao.observeLikedSongs().map { list -> list.map { it.toTrack() } }

    fun observeIsLiked(videoId: String): Flow<Boolean> = libraryDao.observeIsLiked(videoId)

    suspend fun isLikedOnce(videoId: String): Boolean = withContext(Dispatchers.IO) {
        libraryDao.isLiked(videoId)
    }

    fun observeIsDisliked(videoId: String): Flow<Boolean> = libraryDao.observeIsDisliked(videoId)

    suspend fun isDislikedOnce(videoId: String): Boolean = withContext(Dispatchers.IO) {
        libraryDao.isDisliked(videoId)
    }

    fun observeDislikedVideoIds(): Flow<Set<String>> =
        libraryDao.observeDislikedVideoIds().map { it.toSet() }

    suspend fun getDislikedVideoIdsOnce(): Set<String> = withContext(Dispatchers.IO) {
        runCatching { libraryDao.getDislikedVideoIdsOnce().toSet() }.getOrDefault(emptySet())
    }

    suspend fun toggleLike(track: Track): Boolean = withContext(Dispatchers.IO) {
        val currentlyLiked = libraryDao.isLiked(track.videoId)
        setLikeStatus(track, liked = !currentlyLiked)
    }

    suspend fun setLikeStatus(track: Track, liked: Boolean): Boolean = withContext(Dispatchers.IO) {
        val nowMs = clockMs()
        val newLiked = syncHelper.likesSyncMutex.withLock {
            if (!liked) {
                libraryDao.deleteLikedSong(track.videoId)
                libraryDao.deleteYtLikedSong(track.videoId)
                false
            } else {
                libraryDao.deleteDislikedSong(track.videoId)
                libraryDao.deletePendingDislikeOp(track.videoId)
                libraryDao.insertLikedSong(
                    LikedSongEntity(
                        videoId = track.videoId,
                        title = track.title,
                        artist = track.artist,
                        artistId = track.artistId,
                        album = track.album,
                        albumId = track.albumId,
                        artworkUrl = track.artworkUrl,
                        durationText = track.durationText,
                        durationMs = track.durationMs,
                        likedAt = nowMs
                    )
                )
                val minPos = libraryDao.getMinYtLikedPosition() ?: 0
                libraryDao.upsertYtLikedSong(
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
                        positionIndex = minPos - 1,
                        syncedAtMs = nowMs
                    )
                )
                true
            }
        }
        val isLocalTrack = track.isLocal || !track.localUri.isNullOrBlank() || track.videoId.startsWith("local_")
        if (!isLocalTrack && ytMusicClient.getCurrentSessionContext()?.cookies?.isNotBlank() == true) {
            libraryDao.upsertPendingLikeOp(
                PendingLikeOpEntity(
                    videoId = track.videoId,
                    liked = newLiked,
                    title = track.title,
                    artist = track.artist,
                    artistId = track.artistId,
                    album = track.album,
                    albumId = track.albumId,
                    artworkUrl = track.artworkUrl,
                    durationText = track.durationText,
                    durationMs = track.durationMs,
                    isExplicit = track.isExplicit,
                    createdAtMs = nowMs,
                    attempts = 0,
                    nextAttemptAtMs = 0L,
                    lastError = null
                )
            )
            syncHelper.processPendingLikeOps(nowMs = nowMs)
        }
        newLiked
    }

    suspend fun toggleDislike(track: Track): Boolean = withContext(Dispatchers.IO) {
        val currentlyDisliked = libraryDao.isDisliked(track.videoId)
        setDislikeStatus(track, disliked = !currentlyDisliked)
    }

    suspend fun setDislikeStatus(track: Track, disliked: Boolean): Boolean = withContext(Dispatchers.IO) {
        val nowMs = clockMs()
        val newDisliked = syncHelper.likesSyncMutex.withLock {
            if (!disliked) {
                libraryDao.deleteDislikedSong(track.videoId)
                false
            } else {
                libraryDao.deleteLikedSong(track.videoId)
                libraryDao.deleteYtLikedSong(track.videoId)
                libraryDao.deletePendingLikeOp(track.videoId)
                libraryDao.insertDislikedSong(
                    DislikedSongEntity(
                        videoId = track.videoId,
                        title = track.title,
                        artist = track.artist,
                        artistId = track.artistId,
                        album = track.album,
                        albumId = track.albumId,
                        artworkUrl = track.artworkUrl,
                        durationText = track.durationText,
                        durationMs = track.durationMs,
                        dislikedAtMs = nowMs
                    )
                )
                true
            }
        }
        val isLocalTrack = track.isLocal || !track.localUri.isNullOrBlank() || track.videoId.startsWith("local_")
        if (!isLocalTrack && ytMusicClient.getCurrentSessionContext()?.cookies?.isNotBlank() == true) {
            libraryDao.upsertPendingDislikeOp(
                PendingDislikeOpEntity(
                    videoId = track.videoId,
                    disliked = newDisliked,
                    title = track.title,
                    artist = track.artist,
                    artistId = track.artistId,
                    album = track.album,
                    albumId = track.albumId,
                    artworkUrl = track.artworkUrl,
                    durationText = track.durationText,
                    durationMs = track.durationMs,
                    isExplicit = track.isExplicit,
                    createdAtMs = nowMs,
                    attempts = 0,
                    nextAttemptAtMs = 0L,
                    lastError = null
                )
            )
            syncHelper.processPendingDislikeOps(nowMs = nowMs)
        }
        newDisliked
    }

    fun observePlaylists(): Flow<List<PlaylistEntity>> = libraryDao.observePlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = libraryDao.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        libraryDao.observePlaylistTracks(playlistId).map { list -> list.map { it.toTrack() } }

    fun observePlaylistTrackCount(playlistId: Long): Flow<Int> =
        libraryDao.observePlaylistTrackCount(playlistId)

    suspend fun createPlaylist(name: String, description: String = ""): Long = withContext(Dispatchers.IO) {
        libraryDao.insertPlaylist(
            PlaylistEntity(name = name.trim(), description = description.trim())
        )
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        libraryDao.clearPlaylistTracks(playlistId)
        libraryDao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) = withContext(Dispatchers.IO) {
        libraryDao.insertPlaylistTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                artistId = track.artistId,
                album = track.album,
                albumId = track.albumId,
                artworkUrl = track.artworkUrl,
                durationText = track.durationText,
                durationMs = track.durationMs
            )
        )
        if (track.artworkUrl.isNotBlank()) {
            libraryDao.updatePlaylistCoverIfEmpty(playlistId, track.artworkUrl)
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, videoId: String) = withContext(Dispatchers.IO) {
        libraryDao.removeTrackFromPlaylist(playlistId, videoId)
    }

    fun observeRecentTracks(): Flow<List<Track>> =
        libraryDao.observeRecentTracks().map { list -> list.map { it.toTrack() } }

    fun observeMostPlayedTracks(): Flow<List<Track>> =
        libraryDao.observeMostPlayedTracks().map { list -> list.map { it.toTrack() } }

    suspend fun recordListeningSession(
        track: Track,
        playedAtMs: Long = clockMs(),
        listenedMs: Long = 0L
    ): Long = withContext(Dispatchers.IO) {
        val currentCount = libraryDao.getRecentPlayCount(track.videoId) ?: 0
        libraryDao.insertRecentTrack(
            RecentTrackEntity(
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                artistId = track.artistId,
                album = track.album,
                albumId = track.albumId,
                artworkUrl = track.artworkUrl,
                durationText = track.durationText,
                durationMs = track.durationMs,
                playedAt = playedAtMs,
                playCount = currentCount + 1
            )
        )
        libraryDao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                artistId = track.artistId,
                album = track.album,
                albumId = track.albumId,
                artworkUrl = track.artworkUrl,
                durationText = track.durationText,
                durationMs = track.durationMs,
                playedAtMs = playedAtMs,
                listenedMs = listenedMs.coerceAtLeast(0L)
            )
        )
    }

    suspend fun updateListeningSessionDuration(rowId: Long, listenedMs: Long) = withContext(Dispatchers.IO) {
        libraryDao.updateListeningHistoryDuration(rowId, listenedMs.coerceAtLeast(0L))
    }

    suspend fun clearPlaybackHistory() = withContext(Dispatchers.IO) {
        libraryDao.clearRecentTracks()
        libraryDao.clearListeningHistory()
    }

    suspend fun insertSearchHistoryIfNeeded(query: String) = withContext(Dispatchers.IO) {
        if (query.isNotBlank()) {
            libraryDao.insertSearchHistory(SearchHistoryEntity(query = query.trim()))
        }
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        libraryDao.clearSearchHistory()
    }

    fun observeSearchHistory(): Flow<List<String>> =
        libraryDao.observeSearchHistory().map { list -> list.map { it.query } }

    suspend fun deleteSearchHistory(query: String) = withContext(Dispatchers.IO) {
        libraryDao.deleteSearchHistory(query)
    }

    fun observeSavedCollections(): Flow<List<BrowseCard>> =
        libraryDao.observeSavedCollections().map { list -> list.map { it.toBrowseCard() } }

    fun observeIsCollectionSaved(browseId: String): Flow<Boolean> =
        libraryDao.observeIsCollectionSaved(browseId)

    suspend fun toggleSaveCollection(card: BrowseCard, currentlySaved: Boolean) = withContext(Dispatchers.IO) {
        val shouldSave = !currentlySaved
        if (currentlySaved) {
            libraryDao.deleteSavedCollection(card.id)
        } else {
            libraryDao.insertSavedCollection(
                SavedCollectionEntity(
                    browseId = card.id,
                    title = card.title,
                    subtitle = card.subtitle,
                    artworkUrl = card.artworkUrl,
                    kind = card.kind.name
                )
            )
        }
        if (ytMusicClient.getCurrentSessionContext() != null) {
            runCatching {
                if (card.kind == ItemKind.ARTIST || card.id.startsWith("UC")) {
                    ytMusicClient.setArtistSubscription(card.id, shouldSave)
                } else {
                    val targetPlaylistId = if (card.id.startsWith("VL") || card.id.startsWith("PL")) {
                        card.id.removePrefix("VL")
                    } else {
                        ytMusicClient.getBrowseDetail(card.id, card.params, maxContinuationPages = 0).playlistId
                    }
                    if (!targetPlaylistId.isNullOrBlank()) {
                        ytMusicClient.setCollectionLikeStatus(targetPlaylistId, shouldSave)
                    }
                }
            }
        }
    }

    fun observeDownloadedTracks(): Flow<List<DownloadedTrackEntity>> = libraryDao.observeDownloadedTracks()

    fun observeIsDownloaded(videoId: String): Flow<Boolean> = libraryDao.observeIsDownloaded(videoId)

    fun observePlaylistTransitions(playlistId: Long): Flow<List<PlaylistTransitionSpec>> =
        libraryDao.observePlaylistTransitions(playlistId).map { list -> list.map { it.toSpec() } }

    suspend fun getPlaylistTransitionsOnce(playlistId: Long): List<PlaylistTransitionSpec> =
        withContext(Dispatchers.IO) {
            libraryDao.getPlaylistTransitionsOnce(playlistId).map { it.toSpec() }
        }

    suspend fun savePlaylistTransition(spec: PlaylistTransitionSpec) = withContext(Dispatchers.IO) {
        libraryDao.upsertPlaylistTransition(
            PlaylistTransitionEntity(
                playlistId = spec.playlistId,
                fromVideoId = spec.fromVideoId,
                toVideoId = spec.toVideoId,
                fromExitMs = spec.fromExitMs.coerceAtLeast(0L),
                toEntryMs = spec.toEntryMs.coerceAtLeast(0L),
                crossfadeMs = spec.crossfadeMs.coerceIn(1_500, 16_000),
                curveType = spec.curveType.name,
                updatedAtMs = clockMs()
            )
        )
    }

    suspend fun deletePlaylistTransition(playlistId: Long, fromVideoId: String, toVideoId: String) =
        withContext(Dispatchers.IO) {
            libraryDao.deletePlaylistTransition(playlistId, fromVideoId, toVideoId)
        }

    fun importSpotifyUrl(url: String): Flow<SpotifyImportState> = flow {
        emit(SpotifyImportState.FetchingSpotify())
        val parsed = withContext(Dispatchers.IO) {
            spotifyImporter.fetchSpotifyPlaylist(url)
        }.getOrElse { err ->
            emit(SpotifyImportState.Failed(err.localizedMessage ?: "No se pudo leer la playlist de Spotify."))
            return@flow
        }
        matchAndSaveSpotifyPlaylist(parsed).collect { emit(it) }
    }

    fun importSpotifyText(playlistName: String, rawText: String): Flow<SpotifyImportState> = flow {
        emit(SpotifyImportState.FetchingSpotify("Procesando lista de canciones..."))
        val parsed = withContext(Dispatchers.Default) {
            spotifyImporter.parsePlainTextTracklist(playlistName, rawText)
        }
        if (parsed.tracks.isEmpty()) {
            emit(SpotifyImportState.Failed("No se detectaron canciones en el texto ingresado."))
            return@flow
        }
        matchAndSaveSpotifyPlaylist(parsed).collect { emit(it) }
    }

    private fun matchAndSaveSpotifyPlaylist(parsed: SpotifyParsedPlaylist): Flow<SpotifyImportState> = flow {
        val total = parsed.tracks.size
        val semaphore = Semaphore(4)
        var processed = 0
        var matched = 0

        emit(
            SpotifyImportState.MatchingTracks(
                playlistTitle = parsed.title,
                matchedCount = 0,
                processedCount = 0,
                totalCount = total,
                currentTrackName = parsed.tracks.firstOrNull()?.title.orEmpty()
            )
        )

        val matchedTracks = mutableListOf<Track>()
        for (batch in parsed.tracks.chunked(4)) {
            val batchResults = coroutineScope {
                batch.map { spTrack ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val query = listOf(spTrack.title, spTrack.artist)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                            val searchResult = runCatching {
                                ytMusicClient.search(query, SearchFilter.SONGS)
                            }.getOrNull()
                            pickBestMatch(
                                title = spTrack.title,
                                artist = spTrack.artist,
                                durationMs = spTrack.durationMs,
                                candidates = searchResult?.songs.orEmpty()
                            )
                        }
                    }
                }.awaitAll()
            }

            batchResults.forEachIndexed { idx, ytTrack ->
                processed++
                if (ytTrack != null) {
                    matched++
                    matchedTracks.add(ytTrack)
                }
                val currentName = batch[idx].title
                emit(
                    SpotifyImportState.MatchingTracks(
                        playlistTitle = parsed.title,
                        matchedCount = matched,
                        processedCount = processed,
                        totalCount = total,
                        currentTrackName = currentName
                    )
                )
            }
        }

        if (matchedTracks.isEmpty()) {
            emit(SpotifyImportState.Failed("No se encontraron coincidencias en YouTube Music para esta lista."))
            return@flow
        }

        val playlistId = withContext(Dispatchers.IO) {
            val id = libraryDao.insertPlaylist(
                PlaylistEntity(
                    name = parsed.title,
                    description = "Importada desde Spotify (${matchedTracks.size}/$total canciones)",
                    coverUrl = parsed.coverUrl.ifBlank { matchedTracks.first().artworkUrl }
                )
            )
            matchedTracks.asReversed().forEach { track ->
                addTrackToPlaylist(id, track)
            }
            id
        }

        emit(
            SpotifyImportState.Completed(
                playlistId = playlistId,
                playlistTitle = parsed.title,
                matchedCount = matchedTracks.size,
                totalCount = total
            )
        )
    }

    private fun pickBestMatch(
        title: String,
        artist: String,
        durationMs: Long,
        candidates: List<Track>
    ): Track? {
        if (candidates.isEmpty()) return null
        val minScore = if (artist.isNotBlank()) 120 else 80
        return candidates
            .map { it to scoreTrackMatch(title, artist, durationMs, it) }
            .filter { it.second >= minScore }
            .maxByOrNull { it.second }
            ?.first
    }

    fun scoreTrackMatch(
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        candidate: Track
    ): Int {
        return CatalogAudioFallback.scoreCatalogCandidate(
            targetTitle = targetTitle,
            targetArtist = targetArtist,
            targetDurationMs = targetDurationMs,
            candTitle = candidate.title,
            candArtist = candidate.artist,
            candDurationSec = (candidate.durationMs / 1000L).toInt(),
            isVerified = true
        )
    }
}
