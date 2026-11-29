package com.example.data.network

import android.util.Log
import com.example.model.Track
import com.example.model.YouTubeAuthSessionPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

data class PlaybackTrackingUrls(
    val playbackUrl: String?,
    val watchtimeUrl: String?,
    val atrUrl: String?,
    val atrElapsedSeconds: Int = 5
)

enum class PlaybackPingType(val label: String) {
    PLAYER("PLAYER"),
    PLAYBACK("PLAYBACK"),
    ATR("ATR"),
    WATCHTIME("WATCHTIME"),
    WATCHTIME_FINAL("FINAL")
}

data class PlaybackPingLogEntry(
    val timestampMs: Long,
    val videoId: String,
    val trackTitle: String,
    val pingType: PlaybackPingType,
    val httpCode: Int,
    val signatureTimestampValid: Boolean,
    val detail: String = ""
)

data class PlaybackTrackerDiagnostics(
    val signatureTimestamp: Int? = null,
    val signatureTimestampValid: Boolean = false,
    val clientVersion: String = "",
    val recentPings: List<PlaybackPingLogEntry> = emptyList(),
    val lastWarning: String? = null
)

data class PlaybackTestPingResult(
    val success: Boolean,
    val message: String,
    val httpCode: Int = 0,
    val signatureTimestampValid: Boolean = false
)

class PlaybackTracker(
    private val httpClient: OkHttpClient,
    private val sessionProvider: () -> YouTubeAuthSessionPayload?,
    private val webRemixConfigProvider: suspend (String) -> WebRemixPlaybackConfig = { videoId ->
        InnerTubeXResolver.getWebRemixPlaybackConfig(videoId)
    },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private val random = SecureRandom()

    private data class ActivePlaySession(
        val sessionNonce: Long,
        val track: Track,
        val cpn: String,
        val clientVersion: String,
        val sessionSnapshot: YouTubeAuthSessionPayload,
        val signatureTimestamp: Int?,
        val signatureTimestampValid: Boolean,
        var urls: PlaybackTrackingUrls? = null,
        var atrSent: Boolean = false,
        var lastWatchtimeSentSec: Long = 0L,
        var maxListenedSec: Long = 0L,
        var finalized: Boolean = false,
        var watchtimeInFlight: Boolean = false
    )

    @Volatile
    private var activeSession: ActivePlaySession? = null

    @Volatile
    private var resolveJob: Job? = null

    private var nonceCounter = 0L

    private val _diagnostics = MutableStateFlow(PlaybackTrackerDiagnostics())
    val diagnostics: StateFlow<PlaybackTrackerDiagnostics> = _diagnostics.asStateFlow()

    fun startTracking(track: Track, enabled: Boolean) {
        val videoId = track.videoId.trim()
        if (!enabled) {
            safeLogD("Tracking disabled by user for ${track.title}")
            return
        }
        if (track.isLocal || !track.localUri.isNullOrBlank()) {
            safeLogD("Skipping local track: ${track.title} ($videoId)")
            return
        }
        if (!isValidYouTubeVideoId(videoId)) {
            safeLogD("Skipping non-11-char videoId=$videoId")
            return
        }
        val session = sessionProvider()?.takeIf { it.cookies.isNotBlank() }
        if (session == null) {
            safeLogD("Skipping YTM history tracking: not signed in")
            return
        }

        val cpn = generateCpn(random)
        val nonce = ++nonceCounter
        resolveJob?.cancel()

        val previous = activeSession
        val newSession = ActivePlaySession(
            sessionNonce = nonce,
            track = track,
            cpn = cpn,
            clientVersion = session.clientVersion.ifBlank { DEFAULT_WEB_REMIX_VERSION },
            sessionSnapshot = session,
            signatureTimestamp = null,
            signatureTimestampValid = false
        )
        activeSession = newSession

        resolveJob = scope.launch {
            if (previous != null && !previous.finalized && previous.urls != null) {
                sendWatchtimeInternal(previous, previous.maxListenedSec, isPaused = true, isFinal = true)
            }
            prepareAndSendInitialPing(newSession)
        }
    }

    fun onProgressTick(videoId: String, listenedSeconds: Long, isPlaying: Boolean) {
        val current = activeSession ?: return
        if (current.finalized || current.track.videoId != videoId) return
        val sec = listenedSeconds.coerceAtLeast(0L)
        if (sec > current.maxListenedSec) {
            current.maxListenedSec = sec
        }
        if (!isPlaying) return
        val urls = current.urls ?: return

        if (!current.atrSent && !urls.atrUrl.isNullOrBlank() && sec >= urls.atrElapsedSeconds) {
            current.atrSent = true
            scope.launch {
                sendAtrInternal(current, urls.atrUrl)
            }
        }

        if (!current.watchtimeInFlight &&
            !urls.watchtimeUrl.isNullOrBlank() &&
            sec - current.lastWatchtimeSentSec >= WATCHTIME_INTERVAL_SECONDS
        ) {
            current.watchtimeInFlight = true
            scope.launch {
                try {
                    sendWatchtimeInternal(current, sec, isPaused = false, isFinal = false)
                } finally {
                    current.watchtimeInFlight = false
                }
            }
        }
    }

    fun onPaused(videoId: String?, listenedSeconds: Long) {
        val current = activeSession ?: return
        if (current.finalized) return
        if (!videoId.isNullOrBlank() && current.track.videoId != videoId) return
        val sec = maxOf(current.maxListenedSec, listenedSeconds.coerceAtLeast(0L))
        current.maxListenedSec = sec
        if (current.urls == null || sec <= current.lastWatchtimeSentSec) return
        scope.launch {
            sendWatchtimeInternal(current, sec, isPaused = true, isFinal = false)
        }
    }

    fun finishTracking(videoId: String? = null, listenedSeconds: Long? = null) {
        val current = activeSession ?: return
        if (current.finalized) return
        if (!videoId.isNullOrBlank() && current.track.videoId != videoId) return
        val sec = maxOf(current.maxListenedSec, (listenedSeconds ?: current.maxListenedSec).coerceAtLeast(0L))
        current.maxListenedSec = sec
        current.finalized = true
        if (current.urls == null) return
        scope.launch {
            sendWatchtimeInternal(current, sec, isPaused = true, isFinal = true)
        }
    }

    suspend fun sendTestPing(track: Track): PlaybackTestPingResult {
        val videoId = track.videoId.trim()
        if (track.isLocal || !track.localUri.isNullOrBlank()) {
            return PlaybackTestPingResult(false, "La canción actual es un archivo local.")
        }
        if (!isValidYouTubeVideoId(videoId)) {
            return PlaybackTestPingResult(false, "videoId inválido ($videoId): se requieren 11 caracteres.")
        }
        val session = sessionProvider()?.takeIf { it.cookies.isNotBlank() }
            ?: return PlaybackTestPingResult(false, "No hay sesión activa de YouTube Music.")

        val cpn = generateCpn(random)
        val config = webRemixConfigProvider(videoId)
        val resolvedClientVersion = config.clientVersion.ifBlank {
            session.clientVersion.ifBlank { DEFAULT_WEB_REMIX_VERSION }
        }
        val effectiveSession = if (!config.visitorData.isNullOrBlank() && session.visitorData.isBlank()) {
            session.copy(visitorData = config.visitorData)
        } else {
            session
        }
        val playerResult = requestPlayerTracking(
            videoId = videoId,
            trackTitle = track.title,
            session = effectiveSession,
            clientVersion = resolvedClientVersion,
            signatureTimestamp = config.signatureTimestamp
        )
        val urls = playerResult.urls
            ?: return PlaybackTestPingResult(
                success = false,
                message = playerResult.warning ?: "No se recibió playbackTracking (HTTP ${playerResult.httpCode}).",
                httpCode = playerResult.httpCode,
                signatureTimestampValid = playerResult.signatureTimestampValid
            )
        val playbackBase = urls.playbackUrl
            ?: return PlaybackTestPingResult(
                success = false,
                message = "playbackTracking sin videostatsPlaybackUrl.",
                httpCode = playerResult.httpCode,
                signatureTimestampValid = playerResult.signatureTimestampValid
            )
        val locale = Locale.getDefault()
        val hl = locale.language.takeIf { it.isNotBlank() } ?: "es"
        val gl = locale.country.takeIf { it.length == 2 } ?: "US"
        val pingUrl = buildPlaybackTrackingUrl(
            baseUrl = playbackBase,
            cpn = cpn,
            clientVersion = resolvedClientVersion,
            hl = hl,
            gl = gl
        )
        val pingCode = executeTrackedGet(
            url = pingUrl,
            session = effectiveSession,
            clientVersion = resolvedClientVersion,
            videoId = videoId,
            trackTitle = track.title,
            pingType = PlaybackPingType.PLAYBACK,
            signatureTimestampValid = playerResult.signatureTimestampValid
        )
        return PlaybackTestPingResult(
            success = pingCode in 200..299,
            message = if (pingCode in 200..299) {
                "Ping de prueba enviado (HTTP $pingCode, sts=${config.signatureTimestamp ?: "null"})."
            } else {
                "Ping de prueba falló (HTTP $pingCode)."
            },
            httpCode = pingCode,
            signatureTimestampValid = playerResult.signatureTimestampValid
        )
    }

    private suspend fun prepareAndSendInitialPing(sessionState: ActivePlaySession) {
        val videoId = sessionState.track.videoId
        val config = webRemixConfigProvider(videoId)
        if (activeSession?.sessionNonce != sessionState.sessionNonce || sessionState.finalized) return

        val resolvedVersion = config.clientVersion.ifBlank { sessionState.clientVersion }
        val effectiveSession = if (!config.visitorData.isNullOrBlank() && sessionState.sessionSnapshot.visitorData.isBlank()) {
            sessionState.sessionSnapshot.copy(visitorData = config.visitorData)
        } else {
            sessionState.sessionSnapshot
        }

        if (config.signatureTimestamp == null) {
            safeLogW("Missing signatureTimestamp for $videoId; YouTube /player may reject playbackTracking")
        }

        var result: PlayerTrackingResponse? = null
        for (attempt in 1..MAX_PLAYER_ATTEMPTS) {
            if (activeSession?.sessionNonce != sessionState.sessionNonce || sessionState.finalized) return
            val attemptRes = requestPlayerTracking(
                videoId = videoId,
                trackTitle = sessionState.track.title,
                session = effectiveSession,
                clientVersion = resolvedVersion,
                signatureTimestamp = config.signatureTimestamp
            )
            result = attemptRes
            if (attemptRes.urls != null) break
            if (attempt < MAX_PLAYER_ATTEMPTS) {
                delay(RETRY_DELAY_MS)
            }
        }

        val finalPlayerRes = result ?: return
        val urls = finalPlayerRes.urls ?: return
        if (activeSession?.sessionNonce != sessionState.sessionNonce) return

        sessionState.urls = urls

        if (!urls.playbackUrl.isNullOrBlank()) {
            val locale = Locale.getDefault()
            val hl = locale.language.takeIf { it.isNotBlank() } ?: "es"
            val gl = locale.country.takeIf { it.length == 2 } ?: "US"
            val playbackUrl = buildPlaybackTrackingUrl(
                baseUrl = urls.playbackUrl,
                cpn = sessionState.cpn,
                clientVersion = resolvedVersion,
                hl = hl,
                gl = gl
            )
            executeTrackedGet(
                url = playbackUrl,
                session = effectiveSession,
                clientVersion = resolvedVersion,
                videoId = videoId,
                trackTitle = sessionState.track.title,
                pingType = PlaybackPingType.PLAYBACK,
                signatureTimestampValid = finalPlayerRes.signatureTimestampValid
            )
        }

        if (sessionState.finalized) {
            sendWatchtimeInternal(sessionState, sessionState.maxListenedSec, isPaused = true, isFinal = true)
        }
    }

    private suspend fun sendAtrInternal(sessionState: ActivePlaySession, atrBaseUrl: String) {
        val atrUrl = buildAtrTrackingUrl(atrBaseUrl, sessionState.cpn)
        executeTrackedGet(
            url = atrUrl,
            session = sessionState.sessionSnapshot,
            clientVersion = sessionState.clientVersion,
            videoId = sessionState.track.videoId,
            trackTitle = sessionState.track.title,
            pingType = PlaybackPingType.ATR,
            signatureTimestampValid = sessionState.signatureTimestampValid
        )
    }

    private suspend fun sendWatchtimeInternal(
        sessionState: ActivePlaySession,
        listenedSeconds: Long,
        isPaused: Boolean,
        isFinal: Boolean
    ) {
        val watchBase = sessionState.urls?.watchtimeUrl ?: return
        val sec = listenedSeconds.coerceAtLeast(0L)
        if (!isFinal && sec <= sessionState.lastWatchtimeSentSec) return
        val locale = Locale.getDefault()
        val hl = locale.language.takeIf { it.isNotBlank() } ?: "es"
        val gl = locale.country.takeIf { it.length == 2 } ?: "US"
        val url = buildWatchtimeTrackingUrl(
            baseUrl = watchBase,
            cpn = sessionState.cpn,
            clientVersion = sessionState.clientVersion,
            listenedSeconds = sec,
            isPaused = isPaused,
            isFinal = isFinal,
            hl = hl,
            gl = gl
        )
        val code = executeTrackedGet(
            url = url,
            session = sessionState.sessionSnapshot,
            clientVersion = sessionState.clientVersion,
            videoId = sessionState.track.videoId,
            trackTitle = sessionState.track.title,
            pingType = if (isFinal) PlaybackPingType.WATCHTIME_FINAL else PlaybackPingType.WATCHTIME,
            signatureTimestampValid = sessionState.signatureTimestampValid
        )
        if (code in 200..299 && sec > sessionState.lastWatchtimeSentSec) {
            sessionState.lastWatchtimeSentSec = sec
        }
    }

    private data class PlayerTrackingResponse(
        val httpCode: Int,
        val urls: PlaybackTrackingUrls?,
        val signatureTimestampValid: Boolean,
        val warning: String?
    )

    private suspend fun requestPlayerTracking(
        videoId: String,
        trackTitle: String,
        session: YouTubeAuthSessionPayload,
        clientVersion: String,
        signatureTimestamp: Int?
    ): PlayerTrackingResponse {
        val locale = Locale.getDefault()
        val hl = locale.language.takeIf { it.isNotBlank() } ?: "es"
        val gl = locale.country.takeIf { it.length == 2 } ?: "US"

        val clientJson = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", clientVersion)
            .put("hl", hl)
            .put("gl", gl)
        if (session.visitorData.isNotBlank()) {
            clientJson.put("visitorData", session.visitorData)
        }
        val userJson = JSONObject().put("lockedSafetyMode", false)
        if (session.delegatedSessionId.isNotBlank()) {
            userJson.put("onBehalfOfUser", session.delegatedSessionId.trim())
        }
        val contextJson = JSONObject()
            .put("client", clientJson)
            .put("user", userJson)

        val contentPlaybackContext = JSONObject()
            .put("html5Preference", "HTML5_PREF_WANTS")
            .put("referer", "https://music.youtube.com/watch?v=$videoId")
        if (signatureTimestamp != null) {
            contentPlaybackContext.put("signatureTimestamp", signatureTimestamp)
        }

        val bodyJson = JSONObject()
            .put("context", contextJson)
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .put(
                "playbackContext",
                JSONObject().put("contentPlaybackContext", contentPlaybackContext)
            )

        val reqBuilder = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Origin", YTM_ORIGIN)
            .header("X-Origin", YTM_ORIGIN)
            .header("Referer", "$YTM_ORIGIN/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", clientVersion)
            .header("Cookie", session.cookies)
            .header("X-Goog-AuthUser", session.authUser.ifBlank { "0" })

        if (session.visitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", session.visitorData)
        }
        if (session.delegatedSessionId.isNotBlank()) {
            reqBuilder.header("X-Goog-PageId", session.delegatedSessionId)
        }
        YouTubeMusicClient.buildAuthorizationHeaderForSession(session.cookies, YTM_ORIGIN)?.let { auth ->
            reqBuilder.header("Authorization", auth)
        }

        val request = reqBuilder
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                val playabilityStatus = json?.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                val urls = json?.let { parsePlaybackTrackingUrls(it) }
                val hasUrls = urls != null && (!urls.playbackUrl.isNullOrBlank() || !urls.watchtimeUrl.isNullOrBlank())
                val stsValid = signatureTimestamp != null && hasUrls
                val warning = when {
                    signatureTimestamp == null && !hasUrls ->
                        "signatureTimestamp nulo y respuesta $playabilityStatus sin playbackTracking"
                    playabilityStatus.equals("UNPLAYABLE", ignoreCase = true) && !hasUrls ->
                        "YouTube respondió UNPLAYABLE sin playbackTracking (revisa signatureTimestamp=$signatureTimestamp)"
                    !hasUrls ->
                        "HTTP $code ($playabilityStatus) sin bloque playbackTracking"
                    else -> null
                }
                if (warning != null) {
                    safeLogW("/player [$videoId] HTTP $code: $warning")
                } else {
                    safeLogI("/player [$videoId] HTTP $code OK (sts=$signatureTimestamp, atrElapsed=${urls?.atrElapsedSeconds ?: 5}s)")
                }
                recordDiagnosticPing(
                    PlaybackPingLogEntry(
                        timestampMs = clockMs(),
                        videoId = videoId,
                        trackTitle = trackTitle,
                        pingType = PlaybackPingType.PLAYER,
                        httpCode = code,
                        signatureTimestampValid = stsValid,
                        detail = warning ?: "sts=${signatureTimestamp ?: "none"}"
                    ),
                    sts = signatureTimestamp,
                    stsValid = stsValid,
                    clientVersion = clientVersion,
                    warning = warning
                )
                PlayerTrackingResponse(
                    httpCode = code,
                    urls = if (hasUrls) urls else null,
                    signatureTimestampValid = stsValid,
                    warning = warning
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            safeLogW("/player [$videoId] failed: $msg")
            recordDiagnosticPing(
                PlaybackPingLogEntry(
                    timestampMs = clockMs(),
                    videoId = videoId,
                    trackTitle = trackTitle,
                    pingType = PlaybackPingType.PLAYER,
                    httpCode = 0,
                    signatureTimestampValid = false,
                    detail = msg
                ),
                sts = signatureTimestamp,
                stsValid = false,
                clientVersion = clientVersion,
                warning = msg
            )
            PlayerTrackingResponse(
                httpCode = 0,
                urls = null,
                signatureTimestampValid = false,
                warning = msg
            )
        }
    }

    private suspend fun executeTrackedGet(
        url: String,
        session: YouTubeAuthSessionPayload,
        clientVersion: String,
        videoId: String,
        trackTitle: String,
        pingType: PlaybackPingType,
        signatureTimestampValid: Boolean
    ): Int {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Origin", YTM_ORIGIN)
            .header("X-Origin", YTM_ORIGIN)
            .header("Referer", "$YTM_ORIGIN/")
            .header("Cookie", session.cookies)
            .header("X-Goog-AuthUser", session.authUser.ifBlank { "0" })
        if (session.visitorData.isNotBlank()) {
            builder.header("X-Goog-Visitor-Id", session.visitorData)
        }
        if (session.delegatedSessionId.isNotBlank()) {
            builder.header("X-Goog-PageId", session.delegatedSessionId)
        }
        YouTubeMusicClient.buildAuthorizationHeaderForSession(session.cookies, YTM_ORIGIN)?.let { auth ->
            builder.header("Authorization", auth)
        }
        return try {
            httpClient.newCall(builder.get().build()).execute().use { resp ->
                val code = resp.code
                safeLogI("${pingType.label} [$videoId] HTTP $code")
                recordDiagnosticPing(
                    PlaybackPingLogEntry(
                        timestampMs = clockMs(),
                        videoId = videoId,
                        trackTitle = trackTitle,
                        pingType = pingType,
                        httpCode = code,
                        signatureTimestampValid = signatureTimestampValid,
                        detail = "HTTP $code"
                    ),
                    sts = null,
                    stsValid = signatureTimestampValid,
                    clientVersion = clientVersion,
                    warning = if (code in 200..299) null else "${pingType.label} HTTP $code"
                )
                code
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            safeLogW("${pingType.label} [$videoId] error: $msg")
            recordDiagnosticPing(
                PlaybackPingLogEntry(
                    timestampMs = clockMs(),
                    videoId = videoId,
                    trackTitle = trackTitle,
                    pingType = pingType,
                    httpCode = 0,
                    signatureTimestampValid = signatureTimestampValid,
                    detail = msg
                ),
                sts = null,
                stsValid = signatureTimestampValid,
                clientVersion = clientVersion,
                warning = msg
            )
            0
        }
    }

    private suspend fun recordDiagnosticPing(
        entry: PlaybackPingLogEntry,
        sts: Int?,
        stsValid: Boolean,
        clientVersion: String,
        warning: String?
    ) {
        stateMutex.withLock {
            val prev = _diagnostics.value
            val updatedList = (listOf(entry) + prev.recentPings).take(MAX_DIAGNOSTIC_PINGS)
            _diagnostics.value = prev.copy(
                signatureTimestamp = sts ?: prev.signatureTimestamp,
                signatureTimestampValid = stsValid,
                clientVersion = clientVersion.ifBlank { prev.clientVersion },
                recentPings = updatedList,
                lastWarning = warning ?: if (entry.httpCode in 200..299) null else prev.lastWarning
            )
        }
    }

    private fun safeLogD(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    private fun safeLogI(msg: String) {
        runCatching { Log.i(TAG, msg) }
    }

    private fun safeLogW(msg: String) {
        runCatching { Log.w(TAG, msg) }
    }

    companion object {
        const val TAG = "YTHistory"
        private const val YTM_ORIGIN = "https://music.youtube.com"
        private const val DEFAULT_WEB_REMIX_VERSION = "1.20250115.01.00"
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val WATCHTIME_INTERVAL_SECONDS = 30L
        private const val MAX_PLAYER_ATTEMPTS = 3
        private const val RETRY_DELAY_MS = 2_000L
        private const val MAX_DIAGNOSTIC_PINGS = 20

        private const val CPN_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

        fun isValidYouTubeVideoId(videoId: String?): Boolean {
            val trimmed = videoId?.trim().orEmpty()
            return VIDEO_ID_REGEX.matches(trimmed)
        }

        fun generateCpn(random: java.util.Random = SecureRandom()): String {
            return buildString(16) {
                repeat(16) {
                    append(CPN_ALPHABET[random.nextInt(CPN_ALPHABET.length)])
                }
            }
        }

        fun parsePlaybackTrackingUrls(json: JSONObject): PlaybackTrackingUrls? {
            val pt = json.optJSONObject("playbackTracking") ?: return null
            val playbackUrl = pt.optJSONObject("videostatsPlaybackUrl")?.optString("baseUrl")?.takeIf { it.isNotBlank() }
            val watchtimeUrl = pt.optJSONObject("videostatsWatchtimeUrl")?.optString("baseUrl")?.takeIf { it.isNotBlank() }
            val atrObj = pt.optJSONObject("atrUrl")
            val atrUrl = atrObj?.optString("baseUrl")?.takeIf { it.isNotBlank() }
            val atrElapsed = atrObj?.optInt("elapsedMediaTimeSeconds", 5)?.takeIf { it > 0 } ?: 5
            if (playbackUrl == null && watchtimeUrl == null && atrUrl == null) return null
            return PlaybackTrackingUrls(
                playbackUrl = playbackUrl,
                watchtimeUrl = watchtimeUrl,
                atrUrl = atrUrl,
                atrElapsedSeconds = atrElapsed
            )
        }

        fun buildPlaybackTrackingUrl(
            baseUrl: String,
            cpn: String,
            clientVersion: String,
            hl: String = "es",
            gl: String = "US"
        ): String {
            val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
            val builder = parsed.newBuilder()
                .setQueryParameter("ver", "2")
                .setQueryParameter("c", "WEB_REMIX")
                .setQueryParameter("cver", clientVersion)
                .setQueryParameter("cpn", cpn)
                .setQueryParameter("cplayer", "UNIPLAYER")
                .setQueryParameter("cbr", "Chrome")
                .setQueryParameter("cbrver", "141.0.0.0")
                .setQueryParameter("cos", "Windows")
                .setQueryParameter("cosver", "10.0")
                .setQueryParameter("hl", hl)
                .setQueryParameter("cr", gl)
            return builder.build().toString()
        }

        fun buildAtrTrackingUrl(
            baseUrl: String,
            cpn: String
        ): String {
            val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
            return parsed.newBuilder()
                .setQueryParameter("cpn", cpn)
                .build()
                .toString()
        }

        fun buildWatchtimeTrackingUrl(
            baseUrl: String,
            cpn: String,
            clientVersion: String,
            listenedSeconds: Long,
            isPaused: Boolean,
            isFinal: Boolean,
            hl: String = "es",
            gl: String = "US"
        ): String {
            val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
            val secStr = listenedSeconds.coerceAtLeast(0L).toString()
            val builder = parsed.newBuilder()
                .setQueryParameter("ver", "2")
                .setQueryParameter("c", "WEB_REMIX")
                .setQueryParameter("cver", clientVersion)
                .setQueryParameter("cpn", cpn)
                .setQueryParameter("cplayer", "UNIPLAYER")
                .setQueryParameter("cbr", "Chrome")
                .setQueryParameter("cbrver", "141.0.0.0")
                .setQueryParameter("cos", "Windows")
                .setQueryParameter("cosver", "10.0")
                .setQueryParameter("hl", hl)
                .setQueryParameter("cr", gl)
                .setQueryParameter("st", "0")
                .setQueryParameter("et", secStr)
                .setQueryParameter("cmt", secStr)
                .setQueryParameter("state", if (isPaused) "paused" else "playing")
            if (isFinal) {
                builder.setQueryParameter("final", "1")
            }
            return builder.build().toString()
        }
    }
}
