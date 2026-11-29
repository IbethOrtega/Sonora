package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AccountSessionEntity
import com.example.data.local.LikedSongEntity
import com.example.data.local.PendingLikeOpEntity
import com.example.data.local.RecentTrackEntity
import com.example.data.local.SonoraDatabase
import com.example.data.local.YtLikedSongEntity
import com.example.data.network.PlaybackTracker
import com.example.data.network.WebRemixPlaybackConfig
import com.example.data.network.YouTubeMusicClient
import com.example.data.network.SpotifyImporter
import com.example.data.network.StreamResolver
import com.example.data.repository.MusicRepository
import com.example.model.Track
import com.example.model.YouTubeAuthSessionPayload
import com.example.model.YouTubeHistorySection
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouTubeSyncAndTrackerTest {

    private fun sampleTrack(
        id: String,
        title: String = "Canción $id",
        artist: String = "Artista $id",
        durationMs: Long = 200_000L,
        isLocal: Boolean = false,
        localUri: String? = null
    ) = Track(
        videoId = id,
        title = title,
        artist = artist,
        album = "Álbum $id",
        artworkUrl = "https://example.com/$id.jpg",
        durationText = "3:20",
        durationMs = durationMs,
        isLocal = isLocal,
        localUri = localUri
    )

    private fun testRepository(
        db: SonoraDatabase,
        interceptor: (okhttp3.Interceptor.Chain) -> Response
    ): Pair<MusicRepository, YouTubeMusicClient> {
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val ytClient = YouTubeMusicClient(client)
        val repo = MusicRepository(
            ytMusicClient = ytClient,
            streamResolver = StreamResolver(client),
            spotifyImporter = SpotifyImporter(client),
            libraryDao = db.libraryDao()
        )
        return repo to ytClient
    }

    @Test
    fun `calculateSectionPlayedTimestamps decreases by previous song duration and clamps to section day bounds`() {
        val zone = ZoneId.of("UTC")
        // 2026-11-29T15:00:00Z
        val nowMs = 1795964400000L

        val sections = listOf(
            YouTubeHistorySection(
                title = "Hoy",
                tracks = listOf(
                    sampleTrack("vidHoy11111", durationMs = 180_000L), // 3:00
                    sampleTrack("vidHoy22222", durationMs = 240_000L), // 4:00
                    sampleTrack("vidHoy33333", durationMs = 0L).copy(durationText = "") // fallback 210s
                )
            ),
            YouTubeHistorySection(
                title = "Ayer",
                tracks = listOf(
                    sampleTrack("vidAyer1111", durationMs = 120_000L),
                    sampleTrack("vidAyer2222", durationMs = 150_000L)
                )
            )
        )

        val entities = MusicRepository.calculateSectionPlayedTimestamps(
            sections = sections,
            nowMs = nowMs,
            zoneId = zone
        )
        assertEquals(5, entities.size)
        val hoy1 = entities.first { it.videoId == "vidHoy11111" }
        val hoy2 = entities.first { it.videoId == "vidHoy22222" }
        val hoy3 = entities.first { it.videoId == "vidHoy33333" }
        val ayer1 = entities.first { it.videoId == "vidAyer1111" }
        val ayer2 = entities.first { it.videoId == "vidAyer2222" }

        assertEquals(nowMs, hoy1.playedAt)
        assertEquals(nowMs - 180_000L, hoy2.playedAt)
        assertEquals(nowMs - 180_000L - 240_000L, hoy3.playedAt)

        val (ayerMin, ayerMax) = MusicRepository.sectionDayBounds("Ayer", 1, nowMs, zone)
        assertEquals(ayerMax, ayer1.playedAt)
        assertEquals(ayerMax - 120_000L, ayer2.playedAt)
        assertTrue(ayer2.playedAt in ayerMin..ayerMax)
    }

    @Test
    fun `prepareRecentTrackBatchUpserts respects 30min dedup newer local plays and keeps playCount`() {
        val nowMs = 1_795_964_400_000L
        val existingById = mapOf(
            "recentWithin30m" to RecentTrackEntity(
                videoId = "recentWithin30m",
                title = "Local Recent",
                artist = "A",
                artistId = null,
                album = null,
                albumId = null,
                artworkUrl = "",
                durationText = "3:00",
                durationMs = 180_000L,
                playedAt = nowMs - 10 * 60_000L, // 10 min ago
                playCount = 4
            ),
            "newerLocal" to RecentTrackEntity(
                videoId = "newerLocal",
                title = "Newer Local",
                artist = "B",
                artistId = null,
                album = null,
                albumId = null,
                artworkUrl = "",
                durationText = "3:00",
                durationMs = 180_000L,
                playedAt = nowMs - 40 * 60_000L, // 40 min ago
                playCount = 7
            ),
            "olderLocal" to RecentTrackEntity(
                videoId = "olderLocal",
                title = "Older Local",
                artist = "C",
                artistId = null,
                album = null,
                albumId = null,
                artworkUrl = "",
                durationText = "3:00",
                durationMs = 180_000L,
                playedAt = nowMs - 120 * 60_000L, // 2h ago
                playCount = 5
            )
        )

        val candidates = listOf(
            RecentTrackEntity("recentWithin30m", "T1", "A", null, null, null, "", "3:00", 180_000L, playedAt = nowMs, playCount = 1),
            RecentTrackEntity("newerLocal", "T2", "B", null, null, null, "", "3:00", 180_000L, playedAt = nowMs - 60 * 60_000L, playCount = 1),
            RecentTrackEntity("olderLocal", "T3", "C", null, null, null, "", "3:00", 180_000L, playedAt = nowMs - 45 * 60_000L, playCount = 1),
            RecentTrackEntity("brandNew", "T4", "D", null, null, null, "", "3:00", 180_000L, playedAt = nowMs - 5 * 60_000L, playCount = 1)
        )

        val upserts = MusicRepository.prepareRecentTrackBatchUpserts(candidates, existingById, nowMs)
        assertEquals(2, upserts.size)

        val updatedOlder = upserts.first { it.videoId == "olderLocal" }
        assertEquals(nowMs - 45 * 60_000L, updatedOlder.playedAt)
        assertEquals(5, updatedOlder.playCount) // never inflated

        val insertedNew = upserts.first { it.videoId == "brandNew" }
        assertEquals(1, insertedNew.playCount)
    }

    @Test
    fun `batch insertRecentTracks triggers single Room emission for batch`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.libraryDao()
            val emissions = CopyOnWriteArrayList<List<RecentTrackEntity>>()
            val collector = launch {
                dao.observeRecentTracks().collect { list ->
                    emissions.add(list)
                }
            }
            delay(80L)
            val initialEmissions = emissions.size
            val batch = (1..25).map { idx ->
                RecentTrackEntity(
                    videoId = "batch_vid_${idx.toString().padStart(2, '0')}",
                    title = "Track $idx",
                    artist = "Artist $idx",
                    artistId = null,
                    album = null,
                    albumId = null,
                    artworkUrl = "",
                    durationText = "3:00",
                    durationMs = 180_000L,
                    playedAt = 1_700_000_000_000L - idx * 1000L,
                    playCount = 1
                )
            }
            dao.insertRecentTracks(batch)
            delay(120L)
            collector.cancel()

            assertEquals(initialEmissions + 1, emissions.size)
            assertEquals(25, emissions.last().size)
        } finally {
            db.close()
        }
    }

    @OptIn(FlowPreview::class)
    @Test
    fun `debounced distinct recent flow collapses burst updates into one emission`() = runBlocking {
        val source = MutableSharedFlow<List<String>>(replay = 0)
        val collected = CopyOnWriteArrayList<List<String>>()
        val job = launch {
            source.debounce(400L).distinctUntilChanged().collect { collected.add(it) }
        }
        delay(40L)
        source.emit(listOf("v1"))
        delay(80L)
        source.emit(listOf("v1", "v2"))
        delay(80L)
        source.emit(listOf("v1", "v2", "v3"))
        delay(500L)
        // Duplicate same value shouldn't re-emit
        source.emit(listOf("v1", "v2", "v3"))
        delay(500L)
        job.cancel()

        assertEquals(1, collected.size)
        assertEquals(listOf("v1", "v2", "v3"), collected.first())
    }

    @Test
    fun `PlaybackTracker generates unique 16-char cpn and builds valid tracking URLs`() {
        val cpns = (1..50).map { PlaybackTracker.generateCpn() }.toSet()
        assertEquals(50, cpns.size)
        cpns.forEach { cpn ->
            assertEquals(16, cpn.length)
            assertTrue(cpn.all { it in "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_" })
        }

        val playbackUrl = PlaybackTracker.buildPlaybackTrackingUrl(
            baseUrl = "https://s.youtube.com/api/stats/playback?ns=yt&el=detailpage&docid=dQw4w9WgXcQ",
            cpn = "AbCdEfGh12345678",
            clientVersion = "1.20260101.01.00",
            hl = "es",
            gl = "MX"
        ).toHttpUrl()
        assertEquals("2", playbackUrl.queryParameter("ver"))
        assertEquals("WEB_REMIX", playbackUrl.queryParameter("c"))
        assertEquals("1.20260101.01.00", playbackUrl.queryParameter("cver"))
        assertEquals("AbCdEfGh12345678", playbackUrl.queryParameter("cpn"))
        assertEquals("UNIPLAYER", playbackUrl.queryParameter("cplayer"))
        assertEquals("Chrome", playbackUrl.queryParameter("cbr"))
        assertEquals("141.0.0.0", playbackUrl.queryParameter("cbrver"))
        assertEquals("Windows", playbackUrl.queryParameter("cos"))
        assertEquals("10.0", playbackUrl.queryParameter("cosver"))
        assertEquals("es", playbackUrl.queryParameter("hl"))
        assertEquals("MX", playbackUrl.queryParameter("cr"))

        val atrUrl = PlaybackTracker.buildAtrTrackingUrl(
            baseUrl = "https://music.youtube.com/api/stats/atr?ns=yt&el=detailpage",
            cpn = "AbCdEfGh12345678"
        ).toHttpUrl()
        assertEquals("AbCdEfGh12345678", atrUrl.queryParameter("cpn"))

        val watchUrl = PlaybackTracker.buildWatchtimeTrackingUrl(
            baseUrl = "https://music.youtube.com/api/stats/watchtime?ns=yt",
            cpn = "AbCdEfGh12345678",
            clientVersion = "1.20260101.01.00",
            listenedSeconds = 42L,
            isPaused = true,
            isFinal = true,
            hl = "es",
            gl = "US"
        ).toHttpUrl()
        assertEquals("0", watchUrl.queryParameter("st"))
        assertEquals("42", watchUrl.queryParameter("et"))
        assertEquals("42", watchUrl.queryParameter("cmt"))
        assertEquals("paused", watchUrl.queryParameter("state"))
        assertEquals("1", watchUrl.queryParameter("final"))
        assertEquals("WEB_REMIX", watchUrl.queryParameter("c"))
    }

    @Test
    fun `PlaybackTracker validates 11-char IDs filters local tracks and records diagnostics on test ping`() = runBlocking {
        assertTrue(PlaybackTracker.isValidYouTubeVideoId("dQw4w9WgXcQ"))
        assertTrue(PlaybackTracker.isValidYouTubeVideoId("a_b-C123459"))
        assertFalse(PlaybackTracker.isValidYouTubeVideoId("local_track_123"))
        assertFalse(PlaybackTracker.isValidYouTubeVideoId("too_short"))

        val requestedUrls = CopyOnWriteArrayList<String>()
        var capturedPlayerBody: String? = null
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            requestedUrls.add(req.url.toString())
            if (req.url.encodedPath.endsWith("/youtubei/v1/player")) {
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                capturedPlayerBody = buf.readUtf8()
                val body = """
                    {
                      "playabilityStatus": { "status": "OK" },
                      "playbackTracking": {
                        "videostatsPlaybackUrl": { "baseUrl": "https://music.youtube.com/api/stats/playback?docid=dQw4w9WgXcQ" },
                        "videostatsWatchtimeUrl": { "baseUrl": "https://music.youtube.com/api/stats/watchtime?docid=dQw4w9WgXcQ" },
                        "atrUrl": { "baseUrl": "https://music.youtube.com/api/stats/atr?docid=dQw4w9WgXcQ", "elapsedMediaTimeSeconds": 5 }
                      }
                    }
                """.trimIndent()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            } else {
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(204)
                    .message("No Content")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }.build()

        val tracker = PlaybackTracker(
            httpClient = client,
            sessionProvider = {
                YouTubeAuthSessionPayload(
                    cookies = "SAPISID=test_sapisid_value; SID=test_sid",
                    visitorData = "Cgt0ZXN0"
                )
            },
            webRemixConfigProvider = {
                WebRemixPlaybackConfig(
                    signatureTimestamp = 20450,
                    clientVersion = "1.20260101.01.00",
                    visitorData = "Cgt0ZXN0"
                )
            }
        )

        // Local tracks and invalid IDs should not hit network
        tracker.startTracking(sampleTrack("dQw4w9WgXcQ", isLocal = true), enabled = true)
        tracker.startTracking(sampleTrack("bad_id"), enabled = true)
        delay(80L)
        assertTrue(requestedUrls.isEmpty())

        // Valid test ping calls /player (with signatureTimestamp) and /api/stats/playback
        val pingRes = tracker.sendTestPing(sampleTrack("dQw4w9WgXcQ", title = "Never Gonna Give You Up"))
        assertTrue(pingRes.success)
        assertTrue(pingRes.signatureTimestampValid)
        assertEquals(204, pingRes.httpCode)
        assertNotNull(capturedPlayerBody)
        val playerJson = JSONObject(capturedPlayerBody!!)
        val stsInBody = playerJson.getJSONObject("playbackContext")
            .getJSONObject("contentPlaybackContext")
            .getInt("signatureTimestamp")
        assertEquals(20450, stsInBody)
        assertTrue(requestedUrls.any { it.contains("/youtubei/v1/player") })
        assertTrue(requestedUrls.any { it.contains("/api/stats/playback") })

        val diag = tracker.diagnostics.value
        assertEquals(20450, diag.signatureTimestamp)
        assertTrue(diag.signatureTimestampValid)
        assertEquals(2, diag.recentPings.size)
        assertNotEquals(PlaybackTracker.generateCpn(), PlaybackTracker.generateCpn())
    }

    @Test
    fun `unified likes observeIsLiked merges liked_songs and yt_liked_songs and toggleLike updates both`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.libraryDao()
            dao.saveAccountSession(
                AccountSessionEntity(
                    id = 1,
                    accountName = "Tester",
                    accountHandle = "@tester",
                    avatarUrl = "",
                    cookies = "SAPISID=sapi123; SID=sid123",
                    visitorData = "visitor123"
                )
            )
            val (repo, ytClient) = testRepository(db) { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"actions":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            ytClient.setSessionContext(
                YouTubeAuthSessionPayload(
                    cookies = "SAPISID=sapi123; SID=sid123",
                    visitorData = "visitor123"
                )
            )

            // Pre-existing YT-only like
            dao.upsertYtLikedSong(
                YtLikedSongEntity(
                    videoId = "yt_only_1111",
                    title = "YT Only",
                    artist = "Artist YT",
                    artistId = null,
                    album = null,
                    albumId = null,
                    artworkUrl = "",
                    durationText = "3:10",
                    durationMs = 190_000L,
                    positionIndex = 0,
                    syncedAtMs = 1000L
                )
            )
            assertTrue(dao.isLiked("yt_only_1111"))
            assertTrue(dao.observeIsLiked("yt_only_1111").first())

            // Toggle a new track liked -> present in both tables + unified flow
            val trackA = sampleTrack("new_like_111")
            val likedResult = repo.toggleLike(trackA)
            assertTrue(likedResult)
            assertTrue(dao.isLiked(trackA.videoId))
            assertTrue(dao.getAllLikedSongsOnce().any { it.videoId == trackA.videoId })
            assertTrue(dao.getYtLikedSongsOnce().any { it.videoId == trackA.videoId })

            // Immediate call succeeded so pending queue is cleared
            assertTrue(dao.getPendingLikeOpsOnce().isEmpty())

            val unified = repo.observeAllLikedSongs().first()
            assertTrue(unified.any { it.videoId == "new_like_111" })
            assertTrue(unified.any { it.videoId == "yt_only_1111" })

            // Toggle unlike -> removed from both tables
            val unlikeResult = repo.toggleLike(trackA)
            assertFalse(unlikeResult)
            assertFalse(dao.isLiked(trackA.videoId))
            assertFalse(dao.getAllLikedSongsOnce().any { it.videoId == trackA.videoId })
            assertFalse(dao.getYtLikedSongsOnce().any { it.videoId == trackA.videoId })
        } finally {
            db.close()
        }
    }

    @Test
    fun `server sync preserves unconfirmed pending like and unlike while removing server-deleted unpending likes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.libraryDao()
            val (repo, _) = testRepository(db) { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }

            // Previous synced songs on device
            dao.upsertYtLikedSongs(
                listOf(
                    YtLikedSongEntity("kept_srv_111", "Kept", "A", null, null, null, "", "3:00", 180_000L, false, 0, 100L),
                    YtLikedSongEntity("del_srv_2222", "Deleted Remotely", "B", null, null, null, "", "3:00", 180_000L, false, 1, 100L),
                    YtLikedSongEntity("pend_unlk_33", "Pending Unlike", "C", null, null, null, "", "3:00", 180_000L, false, 2, 100L)
                )
            )
            dao.insertLikedSong(
                LikedSongEntity("del_srv_2222", "Deleted Remotely", "B", null, null, null, "", "3:00", 180_000L, likedAt = 100L)
            )

            // Pending local ops not yet confirmed by YTM server
            dao.upsertPendingLikeOp(
                PendingLikeOpEntity(
                    videoId = "pend_like_44",
                    liked = true,
                    title = "Pending Like",
                    artist = "D",
                    artistId = null,
                    album = null,
                    albumId = null,
                    artworkUrl = "",
                    durationText = "3:15",
                    durationMs = 195_000L,
                    createdAtMs = 5000L
                )
            )
            dao.upsertPendingLikeOp(
                PendingLikeOpEntity(
                    videoId = "pend_unlk_33",
                    liked = false,
                    title = "Pending Unlike",
                    artist = "C",
                    artistId = null,
                    album = null,
                    albumId = null,
                    artworkUrl = "",
                    durationText = "3:00",
                    durationMs = 180_000L,
                    createdAtMs = 5100L
                )
            )

            // Server returns kept_srv_111 and pend_unlk_33 (doesn't know about local unlike yet, nor pend_like_44, and deleted del_srv_2222)
            repo.applyServerLikedSongsWithPendingOverlay(
                serverLiked = listOf(
                    sampleTrack("kept_srv_111"),
                    sampleTrack("pend_unlk_33")
                ),
                nowMs = 6000L
            )

            val unified = repo.observeAllLikedSongs().first()
            val ids = unified.map { it.videoId }
            assertTrue(ids.contains("pend_like_44"))
            assertTrue(ids.contains("kept_srv_111"))
            assertFalse(ids.contains("pend_unlk_33"))
            assertFalse(ids.contains("del_srv_2222"))
            assertFalse(dao.isLiked("del_srv_2222"))
            assertFalse(dao.isLiked("pend_unlk_33"))
            assertTrue(dao.isLiked("pend_like_44"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `pending like retry uses exponential backoff 1s 2s 4s 8s 16s and succeeds on recovery`() = runBlocking {
        assertEquals(1_000L, MusicRepository.computeLikeBackoffMs(1))
        assertEquals(2_000L, MusicRepository.computeLikeBackoffMs(2))
        assertEquals(4_000L, MusicRepository.computeLikeBackoffMs(3))
        assertEquals(8_000L, MusicRepository.computeLikeBackoffMs(4))
        assertEquals(16_000L, MusicRepository.computeLikeBackoffMs(5))

        assertFalse(YouTubeMusicClient.parseLikeActionResponse(500, "{}"))
        assertFalse(YouTubeMusicClient.parseLikeActionResponse(200, """{"error":{"code":401,"message":"UNAUTHENTICATED"}}"""))
        assertTrue(YouTubeMusicClient.parseLikeActionResponse(200, """{"actions":[{"addToPlaylistCommand":{}}]}"""))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val attempts = AtomicInteger(0)
            val (repo, ytClient) = testRepository(db) { chain ->
                val path = chain.request().url.encodedPath
                if (!path.contains("/like/")) {
                    return@testRepository Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                val count = attempts.incrementAndGet()
                if (count < 3) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(503)
                        .message("Unavailable")
                        .body("""{"error":{"message":"down"}}""".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("""{"actions":[]}""".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            ytClient.setSessionContext(
                YouTubeAuthSessionPayload(
                    cookies = "SAPISID=sapi123; SID=sid123",
                    visitorData = "visitor123"
                )
            )

            val dao = db.libraryDao()
            dao.upsertPendingLikeOp(
                PendingLikeOpEntity(
                    videoId = "retry_vid_11",
                    liked = true,
                    title = "Retry Track",
                    artist = "Artist",
                    artistId = null,
                    album = null,
                    albumId = null,
                    artworkUrl = "",
                    durationText = "3:00",
                    durationMs = 180_000L,
                    createdAtMs = 1_000L,
                    attempts = 0,
                    nextAttemptAtMs = 1_000L
                )
            )

            // Attempt 1 fails -> +1_000ms
            assertEquals(0, repo.processPendingLikeOps(nowMs = 1_000L))
            val after1 = dao.getPendingLikeOpsOnce().single()
            assertEquals(1, after1.attempts)
            assertEquals(2_000L, after1.nextAttemptAtMs)
            assertNull(after1.lastError?.takeIf { it.isBlank() })

            // Too early at 1_500L -> skipped
            assertEquals(0, repo.processPendingLikeOps(nowMs = 1_500L))
            assertEquals(1, dao.getPendingLikeOpsOnce().single().attempts)

            // Attempt 2 fails at 2_000L -> +2_000ms -> 4_000L
            assertEquals(0, repo.processPendingLikeOps(nowMs = 2_000L))
            val after2 = dao.getPendingLikeOpsOnce().single()
            assertEquals(2, after2.attempts)
            assertEquals(4_000L, after2.nextAttemptAtMs)

            // Attempt 3 succeeds at 4_000L -> queue cleared
            assertEquals(1, repo.processPendingLikeOps(nowMs = 4_000L))
            assertTrue(dao.getPendingLikeOpsOnce().isEmpty())
            assertNull(repo.syncDiagnostics.value.lastLikeError)
        } finally {
            db.close()
        }
    }
}
