package com.example.data.local

import android.content.Context
import com.example.model.BrowseCard
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.ItemKind
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class CachedHomeFeed(
    val shelves: List<HomeShelf> = emptyList(),
    val chips: List<HomeFilterChip> = emptyList(),
    val personalizedShelves: List<HomeShelf> = emptyList(),
    val suggestedSongSet: List<Track> = emptyList(),
    val savedAtMs: Long = 0L
)

class HomeFeedCacheStore(private val context: Context) {

    @Serializable
    private data class CachedBrowseCardDto(
        val id: String,
        val title: String,
        val subtitle: String,
        val artworkUrl: String,
        val kind: String,
        val params: String? = null,
        val videoId: String? = null
    )

    @Serializable
    private data class CachedHomeShelfDto(
        val title: String,
        val subtitle: String? = null,
        val items: List<CachedBrowseCardDto> = emptyList(),
        val tracks: List<Track> = emptyList(),
        val isQuickPicks: Boolean = false
    )

    @Serializable
    private data class CachedHomeChipDto(
        val title: String,
        val browseId: String = "FEmusic_home",
        val params: String? = null,
        val isSelected: Boolean = false,
        val fallbackSearchQuery: String? = null
    )

    @Serializable
    private data class CachedHomeFeedDto(
        val shelves: List<CachedHomeShelfDto> = emptyList(),
        val chips: List<CachedHomeChipDto> = emptyList(),
        val personalizedShelves: List<CachedHomeShelfDto> = emptyList(),
        val suggestedSongSet: List<Track> = emptyList(),
        val savedAtMs: Long = 0L
    )

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val cacheFile: File
        get() = File(context.applicationContext.filesDir, CACHE_FILE_NAME)

    suspend fun load(): CachedHomeFeed? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = cacheFile
            if (!file.exists()) return@withLock null
            val raw = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: return@withLock null
            val dto = runCatching { json.decodeFromString<CachedHomeFeedDto>(raw) }.getOrNull()
                ?: return@withLock null
            val feed = dto.toModel()
            if (feed.shelves.isEmpty() && feed.personalizedShelves.isEmpty() && feed.suggestedSongSet.isEmpty()) {
                return@withLock null
            }
            feed
        }
    }

    suspend fun save(
        shelves: List<HomeShelf>,
        chips: List<HomeFilterChip>,
        personalizedShelves: List<HomeShelf>,
        suggestedSongSet: List<Track>
    ) = withContext(Dispatchers.IO) {
        if (shelves.isEmpty() && chips.isEmpty() && personalizedShelves.isEmpty() && suggestedSongSet.isEmpty()) {
            return@withContext
        }
        mutex.withLock {
            val dto = CachedHomeFeedDto(
                shelves = shelves.map { it.toDto() },
                chips = chips.map { it.toDto() },
                personalizedShelves = personalizedShelves.map { it.toDto() },
                suggestedSongSet = suggestedSongSet,
                savedAtMs = System.currentTimeMillis()
            )
            runCatching {
                val target = cacheFile
                val temp = File(target.parentFile, "$CACHE_FILE_NAME.tmp")
                temp.writeText(json.encodeToString(dto))
                if (!temp.renameTo(target)) {
                    target.writeText(temp.readText())
                    temp.delete()
                }
            }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { cacheFile.delete() }
        }
    }

    private fun HomeShelf.toDto(): CachedHomeShelfDto = CachedHomeShelfDto(
        title = title,
        subtitle = subtitle,
        items = items.map { card ->
            CachedBrowseCardDto(
                id = card.id,
                title = card.title,
                subtitle = card.subtitle,
                artworkUrl = card.artworkUrl,
                kind = card.kind.name,
                params = card.params,
                videoId = card.videoId
            )
        },
        tracks = tracks,
        isQuickPicks = isQuickPicks
    )

    private fun HomeFilterChip.toDto(): CachedHomeChipDto = CachedHomeChipDto(
        title = title,
        browseId = browseId,
        params = params,
        isSelected = isSelected,
        fallbackSearchQuery = fallbackSearchQuery
    )

    private fun CachedHomeShelfDto.toModel(): HomeShelf = HomeShelf(
        title = title,
        subtitle = subtitle,
        items = items.map { card ->
            BrowseCard(
                id = card.id,
                title = card.title,
                subtitle = card.subtitle,
                artworkUrl = card.artworkUrl,
                kind = runCatching { ItemKind.valueOf(card.kind) }.getOrDefault(ItemKind.PLAYLIST),
                params = card.params,
                videoId = card.videoId
            )
        },
        tracks = tracks,
        isQuickPicks = isQuickPicks
    )

    private fun CachedHomeFeedDto.toModel(): CachedHomeFeed = CachedHomeFeed(
        shelves = shelves.map { it.toModel() },
        chips = chips.map { chip ->
            HomeFilterChip(
                title = chip.title,
                browseId = chip.browseId,
                params = chip.params,
                isSelected = chip.isSelected,
                fallbackSearchQuery = chip.fallbackSearchQuery
            )
        },
        personalizedShelves = personalizedShelves.map { it.toModel() },
        suggestedSongSet = suggestedSongSet,
        savedAtMs = savedAtMs
    )

    companion object {
        private const val CACHE_FILE_NAME = "sonora_home_feed_cache.json"
    }
}
