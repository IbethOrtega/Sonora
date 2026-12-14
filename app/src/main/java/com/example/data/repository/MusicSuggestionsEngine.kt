package com.example.data.repository

import com.example.data.local.LikedSongEntity
import com.example.data.local.PendingLikeOpEntity
import com.example.data.local.YtLikedSongEntity
import com.example.data.local.toTrack
import com.example.model.HomeShelf
import com.example.model.QueueMoodFilter
import com.example.model.Track
import kotlin.random.Random

object MusicSuggestionsEngine {

    const val ALTERNATE_CACHE_TTL_MS: Long = 24L * 60L * 60L * 1000L

    fun mergeUnifiedLikedSongs(
        localRows: List<LikedSongEntity>,
        ytRows: List<YtLikedSongEntity>,
        pendingOps: List<PendingLikeOpEntity>
    ): List<Track> {
        val excludedIds = pendingOps.filter { !it.liked }.map { it.videoId }.toSet()
        val pendingAdds = pendingOps
            .filter { it.liked }
            .sortedByDescending { it.createdAtMs }
            .map { it.toTrack() }

        val combined = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()

        fun appendAll(tracks: List<Track>) {
            for (t in tracks) {
                if (t.videoId.isBlank() || t.videoId in excludedIds) continue
                if (seenIds.add(t.videoId)) {
                    combined.add(t)
                }
            }
        }

        appendAll(pendingAdds)
        appendAll(localRows.map { it.toTrack() })
        appendAll(ytRows.map { it.toTrack() })
        return combined
    }

    fun curateSuggestedSongs(
        personalizedTracks: List<Track>,
        expandedTracks: List<Track>,
        homeTracks: List<Track>,
        userHistoryTracks: List<Track>,
        refreshSeed: Int = 0,
        limit: Int = 12
    ): List<Track> {
        val historyIds = userHistoryTracks.mapNotNull { it.videoId.takeIf(String::isNotBlank) }.toSet()
        val rawPool = (personalizedTracks + expandedTracks + homeTracks)
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
        if (rawPool.isEmpty()) return emptyList()

        val unseen = rawPool.filter { it.videoId !in historyIds }
        val seen = rawPool.filter { it.videoId in historyIds }

        val rotatedUnseen = if (refreshSeed != 0 && unseen.size > 1) {
            val shift = (kotlin.math.abs(refreshSeed) * 3) % unseen.size
            val base = if (shift == 0) unseen.drop(1) + unseen.first() else unseen.drop(shift) + unseen.take(shift)
            val shuffled = base.shuffled(Random(refreshSeed.toLong() * 7_919L + 13L))
            if (shuffled.first().videoId == unseen.first().videoId) {
                shuffled.drop(1) + shuffled.first()
            } else {
                shuffled
            }
        } else {
            unseen
        }
        val rotatedSeen = if (refreshSeed != 0 && seen.size > 1) {
            val shuffled = seen.shuffled(Random(refreshSeed.toLong() * 3_571L + 29L))
            if (shuffled.first().videoId == seen.first().videoId) {
                shuffled.drop(1) + shuffled.first()
            } else {
                shuffled
            }
        } else {
            seen
        }

        val selected = (rotatedUnseen + rotatedSeen).take(limit)
        if (refreshSeed != 0 && selected.size > 1 && unseen.isEmpty()) {
            val shuffled = selected.shuffled(Random(refreshSeed.toLong() * 1_009L))
            return if (shuffled.first().videoId == selected.first().videoId) {
                shuffled.drop(1) + shuffled.first()
            } else {
                shuffled
            }
        }
        return selected
    }

    fun curateHomeShelves(
        shelves: List<HomeShelf>,
        excludedIds: Set<String> = emptySet(),
        excludedDedupeKeys: Set<String> = emptySet()
    ): List<HomeShelf> {
        return HomeFeedCurator.deduplicateHomeShelves(
            shelves = shelves,
            excluded24hIds = excludedIds,
            excluded24hDedupeKeys = excludedDedupeKeys
        )
    }

    fun isVideoHeavyUpload(track: Track): Boolean = QueueBuilder.isVideoHeavyUpload(track)

    fun prioritizeAudioOnly(candidates: List<Track>, audioOnlyEnabled: Boolean): List<Track> {
        if (!audioOnlyEnabled || candidates.size <= 1) return candidates
        val (audio, video) = candidates.partition { !isVideoHeavyUpload(it) }
        return audio + video
    }

    fun filterRelatedCleanTracks(seedTrack: Track?, candidates: List<Track>): List<Track> {
        val seedId = seedTrack?.videoId.orEmpty()
        val seedBase = seedTrack?.let { cleanBaseTitleForDedupe(it.title) }.orEmpty()
        val seenIds = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()
        return candidates.filter { cand ->
            if (cand.videoId.isBlank() || cand.videoId == seedId) return@filter false
            val low = "${cand.title} ${cand.artist}".lowercase()
            if (low.contains("karaoke") || low.contains("tributo") || low.contains("nightcore") ||
                low.contains("(cover)") || low.contains("[cover]")
            ) {
                return@filter false
            }
            val candBase = cleanBaseTitleForDedupe(cand.title)
            if (seedBase.isNotBlank() && candBase == seedBase) return@filter false
            val key = QueueBuilder.normalizeDedupeKey(cand.title, cand.artist)
            if (!seenIds.add(cand.videoId)) return@filter false
            if (key.isNotBlank() && !seenKeys.add(key)) return@filter false
            true
        }
    }

    fun sharesArtistWithSeed(seedTrack: Track, candidate: Track): Boolean {
        val seedTokens = splitArtistTokens(seedTrack.artist)
        val candTokens = splitArtistTokens(candidate.artist)
        if (seedTokens.isEmpty() || candTokens.isEmpty()) return false
        return seedTokens.any { s ->
            candTokens.any { c ->
                s == c || (s.length >= 4 && c.length >= 4 && s.replace(" ", "") == c.replace(" ", ""))
            }
        }
    }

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
    ): List<Track> {
        val curatedTail = QueueBuilder.buildCohesiveQueue(
            QueueBuilder.CohesiveQueueInput(
                seedTrack = seedTrack,
                recentContextTracks = emptyList(),
                upNextTracks = upNextTracks,
                artistSongs = artistSongs,
                previouslyShownIds = previouslyShownIds,
                lastGenerationIds = lastGenerationIds,
                moodFilter = moodFilter,
                rotationSeed = rotationSeed,
                limit = (limit - 1).coerceAtLeast(1),
                minAffinityScore = 10
            )
        ).toMutableList()

        // Preserve any clean same-artist / radio tracks when small test or sparse pools hit the consecutive-artist cap
        if (curatedTail.size < limit - 1) {
            val usedIds = HashSet<String>().apply {
                add(seedTrack.videoId)
                curatedTail.forEach { add(it.videoId) }
            }
            val usedKeys = HashSet<String>().apply {
                QueueBuilder.normalizeDedupeKey(seedTrack.title, seedTrack.artist).takeIf { it.isNotBlank() }?.let(::add)
                curatedTail.forEach { t ->
                    QueueBuilder.normalizeDedupeKey(t.title, t.artist).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val cleanExtras = filterRelatedCleanTracks(
                seedTrack = seedTrack,
                candidates = upNextTracks + artistSongs
            ).filter { cand ->
                cand.videoId !in usedIds &&
                    !FOREIGN_SCRIPT_REGEX.containsMatchIn("${cand.title} ${cand.artist}") &&
                    QueueBuilder.normalizeDedupeKey(cand.title, cand.artist).let { k -> k.isBlank() || k !in usedKeys }
            }.sortedWith(
                compareBy<Track>(
                    { if (it.videoId in lastGenerationIds) 2 else if (it.videoId in previouslyShownIds) 1 else 0 }
                )
            )
            for (extra in cleanExtras) {
                if (curatedTail.size >= limit - 1) break
                val key = QueueBuilder.normalizeDedupeKey(extra.title, extra.artist)
                if (usedIds.add(extra.videoId)) {
                    if (key.isNotBlank()) usedKeys.add(key)
                    curatedTail.add(extra)
                }
            }
        }
        return (listOf(seedTrack) + curatedTail).distinctBy { it.videoId }.take(limit)
    }

    private val FOREIGN_SCRIPT_REGEX =
        Regex("[\\u0600-\\u06FF\\u0900-\\u0D7F\\u0E00-\\u0E7F\\u4E00-\\u9FFF\\u3040-\\u30FF\\uAC00-\\uD7AF\\u0400-\\u04FF]")

    fun splitArtistTokens(artistRaw: String): List<String> = QueueBuilder.splitArtistTokens(artistRaw)

    fun cleanBaseTitleForDedupe(title: String): String = QueueBuilder.cleanBaseTitleForDedupe(title)
}
