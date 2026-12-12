package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.HomeFeedCacheStore
import com.example.model.BrowseCard
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.ItemKind
import com.example.model.Track
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeFeedCacheStoreTest {

    private lateinit var store: HomeFeedCacheStore

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        store = HomeFeedCacheStore(context)
        store.clear()
    }

    @Test
    fun `save and load preserves home shelves chips personalized shelves and suggested tracks`() = runTest {
        val track = Track(
            videoId = "dQw4w9WgXcQ",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            durationText = "4:03",
            durationMs = 243_000L,
            artworkUrl = "https://example.com/art.jpg"
        )
        val card = BrowseCard(
            id = "VLPL123",
            title = "Noche Electrónica",
            subtitle = "Sonora Mix",
            artworkUrl = "https://example.com/card.jpg",
            kind = ItemKind.PLAYLIST
        )
        val shelf = HomeShelf(
            title = "Selecciones rápidas",
            isQuickPicks = true,
            tracks = listOf(track),
            items = listOf(card)
        )
        val chips = listOf(
            HomeFilterChip(title = "Energía", params = "chip_energy"),
            HomeFilterChip(title = "Relajación", params = "chip_chill")
        )
        val personalized = HomeShelf(
            title = "Para ti",
            items = listOf(card)
        )

        store.save(
            shelves = listOf(shelf),
            chips = chips,
            personalizedShelves = listOf(personalized),
            suggestedSongSet = listOf(track)
        )

        val restored = store.load()
        assertNotNull(restored)
        assertEquals(1, restored!!.shelves.size)
        assertEquals("Selecciones rápidas", restored.shelves.first().title)
        assertEquals("dQw4w9WgXcQ", restored.shelves.first().tracks.first().videoId)
        assertEquals(2, restored.chips.size)
        assertEquals("Energía", restored.chips.first().title)
        assertEquals(1, restored.personalizedShelves.size)
        assertEquals(1, restored.suggestedSongSet.size)

        store.clear()
        assertNull(store.load())
    }

    @Test
    fun `save ignores completely empty payload`() = runTest {
        store.save(
            shelves = emptyList(),
            chips = emptyList(),
            personalizedShelves = emptyList(),
            suggestedSongSet = emptyList()
        )
        assertNull(store.load())
    }
}
