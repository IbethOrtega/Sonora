package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HourlyBucketSqlRow
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.SonoraDatabase
import com.example.data.local.TopTrackSqlRow
import com.example.data.network.SpotifyImporter
import com.example.data.network.StreamResolver
import com.example.data.network.YouTubeMusicClient
import com.example.data.repository.MusicHistoryStatsHelper
import com.example.data.repository.MusicRepository
import com.example.model.ListeningHistoryEntry
import com.example.model.StatsPeriod
import com.example.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DetailedStatsTest {

    private lateinit var db: SonoraDatabase
    private lateinit var repo: MusicRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val client = OkHttpClient()
        repo = MusicRepository(
            ytMusicClient = YouTubeMusicClient(client),
            streamResolver = StreamResolver(client),
            spotifyImporter = SpotifyImporter(client),
            libraryDao = db.libraryDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `detailed stats SQL queries aggregate totals top artists top tracks storage and streaks`() = runBlocking {
        val dao = db.libraryDao()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 12, 10)
        val nowMs = today.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

        val tToday1 = today.atTime(18, 15).atZone(zone).toInstant().toEpochMilli()
        val tToday2 = today.atTime(18, 45).atZone(zone).toInstant().toEpochMilli()
        val tYesterday = today.minusDays(1).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        val tTwoDaysAgo = today.minusDays(2).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val tOldMonth = today.minusDays(45).atTime(22, 0).atZone(zone).toInstant().toEpochMilli()

        // Bad Bunny -> Urbano y Reggaetón; Daft Punk -> Electrónica y Dance
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_bb_1",
                title = "DtMF",
                artist = "Bad Bunny",
                album = "DeBÍ TiRAR MáS FOToS",
                durationMs = 200_000L,
                playedAtMs = tToday1,
                listenedMs = 180_000L
            )
        )
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_bb_1",
                title = "DtMF",
                artist = "Bad Bunny",
                album = "DeBÍ TiRAR MáS FOToS",
                durationMs = 200_000L,
                playedAtMs = tToday2,
                listenedMs = 120_000L
            )
        )
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_dp_1",
                title = "Instant Crush",
                artist = "Daft Punk",
                album = "Random Access Memories",
                durationMs = 300_000L,
                playedAtMs = tYesterday,
                listenedMs = 240_000L
            )
        )
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_dp_1",
                title = "Instant Crush",
                artist = "Daft Punk",
                album = "Random Access Memories",
                durationMs = 300_000L,
                playedAtMs = tTwoDaysAgo,
                listenedMs = 180_000L
            )
        )
        // Old play from previous month for "trk_dp_1" (so it's not newly discovered this month) and old track "trk_old"
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_dp_1",
                title = "Instant Crush",
                artist = "Daft Punk",
                album = "Random Access Memories",
                durationMs = 300_000L,
                playedAtMs = tOldMonth,
                listenedMs = 300_000L
            )
        )
        dao.insertListeningHistory(
            ListeningHistoryEntity(
                videoId = "trk_old",
                title = "Old Song",
                artist = "Soda Stereo",
                album = "Signos",
                durationMs = 240_000L,
                playedAtMs = tOldMonth,
                listenedMs = 240_000L
            )
        )

        dao.insertDownloadedTrack(
            DownloadedTrackEntity(
                videoId = "trk_bb_1",
                title = "DtMF",
                artist = "Bad Bunny",
                artistId = null,
                album = "DeBÍ TiRAR MáS FOToS",
                albumId = null,
                artworkUrl = "",
                durationText = "3:20",
                durationMs = 200_000L,
                filePath = "/tmp/dtmf.m4a",
                fileSizeBytes = 4_500_000L
            )
        )
        dao.insertDownloadedTrack(
            DownloadedTrackEntity(
                videoId = "trk_dp_1",
                title = "Instant Crush",
                artist = "Daft Punk",
                artistId = null,
                album = "Random Access Memories",
                albumId = null,
                artworkUrl = "",
                durationText = "5:00",
                durationMs = 300_000L,
                filePath = "/tmp/crush.m4a",
                fileSizeBytes = 6_500_000L
            )
        )

        // TODAY stats
        val todayStats = repo.loadDetailedStats(StatsPeriod.TODAY, nowMs = nowMs, zoneId = zone)
        assertEquals(2, todayStats.totalPlays)
        assertEquals(1, todayStats.uniqueTracks)
        assertEquals(5L, todayStats.estimatedMinutes) // (180k + 120k) / 60k = 5
        assertEquals(18, todayStats.hourlyDistribution.maxByOrNull { it.playCount }?.hour)
        assertEquals("Bad Bunny", todayStats.topArtists.first().artist)
        assertEquals("trk_bb_1", todayStats.topTracks.first().track.videoId)
        assertEquals(2, todayStats.topTracks.first().playCount)

        // MONTH stats
        val monthStats = repo.loadDetailedStats(StatsPeriod.MONTH, nowMs = nowMs, zoneId = zone)
        assertEquals(4, monthStats.totalPlays)
        assertEquals(2, monthStats.uniqueTracks)
        assertEquals(12L, monthStats.estimatedMinutes) // (180+120+240+180)k / 60k = 12
        assertEquals(3, monthStats.currentStreakDays) // today, today-1, today-2
        assertEquals(3, monthStats.longestStreakDays)
        // Only trk_bb_1 has MIN(playedAtMs) >= monthStartMs (trk_dp_1 and trk_old played 45 days ago)
        assertEquals(1, monthStats.newTracksDiscoveredThisMonth)
        assertEquals(2, monthStats.downloadedTracksCount)
        assertEquals(11_000_000L, monthStats.downloadedBytes)
        assertTrue(monthStats.topGenres.any { it.genre == "Urbano y Reggaetón" })
        assertTrue(monthStats.topGenres.any { it.genre == "Electrónica y Dance" })
        assertEquals(24, monthStats.hourlyDistribution.size)
        assertEquals(2, monthStats.hourlyDistribution[18].playCount)

        // ALL stats
        val allStats = repo.loadDetailedStats(StatsPeriod.ALL, nowMs = nowMs, zoneId = zone)
        assertEquals(6, allStats.totalPlays)
        assertEquals(3, allStats.uniqueTracks)
    }

    @Test
    fun `streak helper handles empty gaps yesterday continuation and broken streaks`() {
        val today = LocalDate.of(2026, 12, 10)

        assertEquals(0 to 0, MusicHistoryStatsHelper.computeStreaksFromDayStrings(emptyList(), today))

        // Streak ended yesterday (still active) vs longer historical streak
        val days = listOf(
            "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04",
            "2026-12-08", "2026-12-09"
        )
        val (current, longest) = MusicHistoryStatsHelper.computeStreaksFromDayStrings(days, today)
        assertEquals(2, current)
        assertEquals(4, longest)

        // Broken streak (last played 3 days ago)
        val broken = MusicHistoryStatsHelper.computeStreaksFromDayStrings(
            listOf("2026-12-05", "2026-12-06", "2026-12-07"),
            today
        )
        assertEquals(0 to 3, broken)
    }

    @Test
    fun `hourly distribution and genre inference produce normalized 24h buckets and shares`() {
        val dist = MusicHistoryStatsHelper.buildHourlyDistribution(
            listOf(
                HourlyBucketSqlRow(hourOfDay = 0, playCount = 1, totalMs = 180_000L),
                HourlyBucketSqlRow(hourOfDay = 23, playCount = 4, totalMs = 600_000L)
            )
        )
        assertEquals(24, dist.size)
        assertEquals(1, dist[0].playCount)
        assertEquals(3L, dist[0].estimatedMinutes)
        assertEquals(4, dist[23].playCount)
        assertEquals(10L, dist[23].estimatedMinutes)
        assertEquals(0, dist[12].playCount)

        val genres = MusicHistoryStatsHelper.inferTopGenres(
            listOf(
                TopTrackSqlRow("1", "Song 1", "Taylor Swift", null, null, null, "", "", 0L, 3, 600_000L),
                TopTrackSqlRow("2", "Song 2", "Arctic Monkeys", null, null, null, "", "", 0L, 1, 200_000L)
            )
        )
        assertEquals(2, genres.size)
        assertEquals("Pop Global", genres[0].genre)
        assertEquals(0.75f, genres[0].shareFraction, 0.01f)
        assertEquals("Rock y Alternativo", genres[1].genre)
    }

    @Test
    fun `today period filter includes only today entries in history stats summary`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 10)
        val todayMs = today.atTime(14, 0).toInstant(zone).toEpochMilli()
        val yesterdayMs = today.minusDays(1).atTime(23, 0).toInstant(zone).toEpochMilli()

        val entries = listOf(
            ListeningHistoryEntry(1L, Track("a", "A", "Artist"), todayMs, 180_000L),
            ListeningHistoryEntry(2L, Track("b", "B", "Artist"), yesterdayMs, 180_000L)
        )
        val nowMs = today.atTime(20, 0).toInstant(zone).toEpochMilli()
        val stats = MusicHistoryStatsHelper.computeStatsSummaryForHistory(entries, StatsPeriod.TODAY, zone, nowMs)
        assertEquals(1, stats.totalPlays)
        assertEquals(1, stats.uniqueTracks)
    }
}
