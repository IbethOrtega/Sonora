package com.example.player

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.SonoraApplication
import com.example.data.local.LocalMusicRepository
import com.example.data.network.StreamResolver
import com.example.model.AudioOutputRoute
import com.example.model.ResolvedStream
import com.example.model.Track
import com.example.widget.SonoraMediaWidgetProvider
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

class SonoraPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var audioEffectsController: AudioEffectsController? = null
    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeJob: Job? = null
    private var preCueJob: Job? = null
    private var primaryPlayerRef: ExoPlayer? = null
    private var preCuedVideoId: String? = null
    private var preCuedStartMs: Long = 0L
    private var streamResolverRef: StreamResolver? = null
    private var offlineManagerRef: com.example.data.repository.OfflineDownloadManager? = null
    private var visualizer: Visualizer? = null
    private var visualizerSessionId: Int = 0
    private var sharedAudioSessionId: Int = 0
    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val activeMediaIdFlow = MutableStateFlow<String?>(null)
    private var skipSilenceGuardJob: Job? = null

    @Volatile
    private var preferredSkipSilence: Boolean = false

    @Volatile
    private var isInSkipSilenceGuard: Boolean = false

    @Volatile
    private var lastKnownOutputCodec: String = "--"

    @Volatile
    private var lastKnownOutputSampleRateHz: Int = 0

    private val transitionTracker = TransitionDiagnosticTracker { entries ->
        SonoraPlaybackBridge.updateTransitionDiagnostics(entries)
    }

    @Volatile
    private var currentTrackIsLiked: Boolean = false

    @Volatile
    private var currentDuckMultiplier: Float = 1.0f

    @Volatile
    private var activeFadeMultiplier: Float = 1.0f

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as SonoraApplication
        val streamResolver = app.streamResolver
        val offlineManager = app.offlineDownloadManager
        val localMusicRepo = app.localMusicRepository
        val repository = app.repository
        streamResolverRef = streamResolver
        offlineManagerRef = offlineManager

        // Set Sonora's miniature emblem icon for system media controls & lockscreen badge
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_sonora_notification)
                }
        )

        val mediaCache = getOrCreateMediaCache(this)
        val okHttpFactory = OkHttpDataSource.Factory(app.okHttpClient)
        val chunkedHttpFactory = ChunkedDataSource.Factory(okHttpFactory)
        val localFactory = DefaultDataSource.Factory(this, okHttpFactory)

        val preResolvedOnlineSpecs = ConcurrentHashMap<String, ResolvedStream>()
        val resolveOnlineWithFallback: suspend (String) -> ResolvedStream? = { videoId ->
            streamResolver.getCachedStream(videoId, allowHls = false)
                ?: streamResolver.resolveAudioStream(videoId, allowHls = false).getOrNull()
                ?: run {
                    Log.w("Sonora", "Service primary failed for video=$videoId; trying alternate fallback")
                    val hint = streamResolver.getTrackMetadataHint(videoId)
                    if (hint != null && hint.title.isNotBlank()) {
                        repository.findAlternatePlayableStream(
                            originalTrack = Track(
                                videoId = videoId,
                                title = hint.title,
                                artist = hint.artist,
                                durationMs = hint.durationMs
                            ),
                            allowHls = false
                        )
                    } else null
                }
        }

        val resolveOnlineAudioSpec: (DataSpec) -> DataSpec = { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == "sonora") {
                val videoId = uri.host ?: uri.lastPathSegment
                    ?: throw IOException("ID de pista inválido")
                val resolved = preResolvedOnlineSpecs.remove(videoId)
                    ?: runBlocking { resolveOnlineWithFallback(videoId) }
                    ?: throw IOException("Error al obtener audio")
                if (!resolved.sourceVideoId.isNullOrBlank() && resolved.sourceVideoId != videoId) {
                    streamResolver.recordResolvedAlternate(videoId, resolved.sourceVideoId)
                    Log.i("Sonora", "Service using alternate video=${resolved.sourceVideoId} for original=$videoId")
                } else {
                    streamResolver.recordResolvedAlternate(videoId, null)
                }
                val headers = streamResolver.getHeadersForUrl(resolved.url)
                val mergedHeaders = dataSpec.httpRequestHeaders.toMutableMap().apply {
                    putAll(headers)
                    putAll(resolved.headers)
                    if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                        put("User-Agent", resolved.userAgent)
                    }
                }
                val builder = dataSpec.buildUpon()
                    .setUri(Uri.parse(resolved.url))
                    .setHttpRequestHeaders(mergedHeaders)
                if (dataSpec.key == null) {
                    val mimeSlug = resolved.mimeType
                        .substringBefore(';')
                        .trim()
                        .lowercase()
                        .replace('/', '_')
                        .ifBlank { "raw" }
                    val discriminator = resolved.sourceVideoId
                        ?.takeIf { it.isNotBlank() && it != videoId }
                        ?: resolved.url.substringBefore('?').hashCode().toUInt().toString(16)
                    builder.setKey("sonora_audio_${videoId}_${mimeSlug}_$discriminator")
                }
                builder.build()
            } else {
                val headers = streamResolver.getHeadersForUrl(uri.toString())
                val mergedHeaders = dataSpec.httpRequestHeaders.toMutableMap().apply {
                    putAll(headers)
                    if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                        put("User-Agent", StreamResolver.BROWSER_USER_AGENT)
                    }
                }
                dataSpec.buildUpon()
                    .setHttpRequestHeaders(mergedHeaders)
                    .build()
            }
        }

        val resolvingHttpFactory = androidx.media3.datasource.ResolvingDataSource.Factory(
            chunkedHttpFactory,
            resolveOnlineAudioSpec
        )
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(mediaCache)
            .setUpstreamDataSourceFactory(resolvingHttpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val smartDataSourceFactory = DataSource.Factory {
            SonoraRoutingDataSource(
                localDataSource = localFactory.createDataSource(),
                resolvingHttpDataSource = resolvingHttpFactory.createDataSource(),
                cacheDataSource = cacheDataSourceFactory.createDataSource(),
                mediaCache = mediaCache,
                streamResolver = streamResolver,
                offlineManager = offlineManager,
                localMusicRepo = localMusicRepo,
                preResolvedOnlineSpecs = preResolvedOnlineSpecs,
                onlineSpecResolver = resolveOnlineWithFallback
            )
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(smartDataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 850, 1_600)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioOffloadSupportProvider { _, _ -> AudioOffloadSupport.DEFAULT_UNSUPPORTED }
                    .build()
            }
        }

        val offloadDisabledPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
            .build()

        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = audioMgr
        sharedAudioSessionId = audioMgr?.generateAudioSessionId()
            ?.takeIf { it != AudioManager.ERROR && it > 0 }
            ?: C.generateAudioSessionIdV21(this)

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        primaryPlayerRef = player
        player.audioSessionId = sharedAudioSessionId
        player.skipSilenceEnabled = false

        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .setAudioOffloadPreferences(offloadDisabledPrefs)
            .build()

        val auxLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(6_000, 18_000, 500, 1_000)
            .build()
        val auxPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(auxLoadControl)
            .setAudioAttributes(audioAttributes, false)
            .build().apply {
                audioSessionId = sharedAudioSessionId
                skipSilenceEnabled = false
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setAudioOffloadPreferences(offloadDisabledPrefs)
                    .build()
            }
        crossfadePlayer = auxPlayer

        val effects = AudioEffectsController(app.preferences)
        audioEffectsController = effects
        effects.attachToSession(sharedAudioSessionId)
        attachVisualizerSafe(sharedAudioSessionId)
        setupAudioRouteObserver(effects)

        fun pushTelemetrySnapshot() {
            val fmt = player.audioFormat
            val bufferedAhead = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            val params = player.playbackParameters
            SonoraPlaybackBridge.updateLiveTelemetry(
                LiveAudioTelemetry(
                    codec = fmt?.codecs?.takeIf { it.isNotBlank() }
                        ?: fmt?.sampleMimeType?.substringAfter("/")?.uppercase()
                        ?: "--",
                    sampleMimeType = fmt?.sampleMimeType ?: "--",
                    bitrateBps = fmt?.bitrate?.takeIf { it > 0 } ?: 0,
                    sampleRateHz = fmt?.sampleRate?.takeIf { it > 0 } ?: 0,
                    channelCount = fmt?.channelCount?.takeIf { it > 0 } ?: 0,
                    pcmEncoding = fmt?.pcmEncoding ?: 0,
                    audioSessionId = player.audioSessionId,
                    bufferedMs = bufferedAhead,
                    bufferPercent = player.bufferedPercentage.coerceIn(0, 100),
                    playbackSpeed = params.speed,
                    playbackPitch = params.pitch
                )
            )
        }

        fun formatLabel(fmt: Format?): String {
            if (fmt == null) return "--"
            return fmt.codecs?.takeIf { it.isNotBlank() }
                ?: fmt.sampleMimeType?.substringAfter("/")?.uppercase()
                ?: "--"
        }

        fun transitionReasonLabel(reason: Int): String = when (reason) {
            Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO"
            Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SEEK"
            Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "PLAYLIST"
            else -> "REASON($reason)"
        }

        fun beginTrackTransitionGuard(mediaItem: MediaItem?, reason: Int) {
            val item = mediaItem ?: return
            val id = item.mediaId.takeIf { it.isNotBlank() } ?: return
            val title = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: id
            val incomingFmt = player.audioFormat
            val params = player.playbackParameters

            // Freeze AudioFX parameters during the initial seconds of the song.
            effects.notifyTrackTransitionStarted(4_000L)

            // Disable skipSilence for the first 4 seconds of each song, then re-enable if configured.
            skipSilenceGuardJob?.cancel()
            val shouldGuardSkipSilence = preferredSkipSilence
            isInSkipSilenceGuard = shouldGuardSkipSilence
            player.skipSilenceEnabled = false
            auxPlayer.skipSilenceEnabled = false

            val currentSessionId = player.audioSessionId
            val sessionChanged = sharedAudioSessionId > 0 && currentSessionId != sharedAudioSessionId
            val effectsRecreatedNow = if (currentSessionId > 0) {
                effects.attachToSession(currentSessionId) || attachVisualizerSafe(currentSessionId)
            } else {
                false
            }

            transitionTracker.recordTransition(
                videoId = id,
                trackTitle = title,
                reason = transitionReasonLabel(reason),
                outputCodec = lastKnownOutputCodec,
                outputSampleRateHz = lastKnownOutputSampleRateHz,
                incomingCodec = formatLabel(incomingFmt),
                incomingSampleRateHz = incomingFmt?.sampleRate?.takeIf { it > 0 } ?: 0,
                audioSessionId = currentSessionId,
                audioSessionChanged = sessionChanged,
                effectsRecreated = effectsRecreatedNow,
                skipSilenceConfigured = preferredSkipSilence,
                skipSilenceActiveAtStart = player.skipSilenceEnabled,
                playbackSpeed = params.speed,
                playbackPitch = params.pitch,
                offloadDisabled = true,
                floatOutputDisabled = true
            )

            if (shouldGuardSkipSilence) {
                skipSilenceGuardJob = serviceScope.launch {
                    var playedGuardMs = 0L
                    while (isActive) {
                        delay(200L)
                        if (player.isPlaying) {
                            playedGuardMs += 200L
                        }
                        val posMs = player.currentPosition
                        val pastFourSeconds = (posMs >= 4_000L && playedGuardMs >= 1_500L) || playedGuardMs >= 4_000L
                        if (pastFourSeconds) {
                            break
                        }
                    }
                    isInSkipSilenceGuard = false
                    if (preferredSkipSilence) {
                        player.skipSilenceEnabled = true
                        transitionTracker.markSkipSilenceReenabled()
                    }
                }
            }
        }

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                val changed = sharedAudioSessionId > 0 && audioSessionId != sharedAudioSessionId
                val recreated = if (audioSessionId > 0) {
                    effects.attachToSession(audioSessionId) || attachVisualizerSafe(audioSessionId)
                } else {
                    false
                }
                transitionTracker.recordSessionIdChange(
                    newSessionId = audioSessionId,
                    changedFromExpected = changed,
                    effectsRecreated = recreated
                )
                pushTelemetrySnapshot()
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                transitionTracker.updateCurrentInputFormat(
                    codec = formatLabel(format),
                    sampleRateHz = format.sampleRate.takeIf { it > 0 } ?: 0
                )
                pushTelemetrySnapshot()
            }

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig
            ) {
                val outCodec = encodingLabel(audioTrackConfig.encoding)
                val outRate = audioTrackConfig.sampleRate.takeIf { it > 0 } ?: 0
                lastKnownOutputCodec = outCodec
                lastKnownOutputSampleRateHz = outRate
                transitionTracker.updateCurrentOutputFormat(outCodec, outRate)
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                transitionTracker.recordAudioUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                transitionTracker.recordAudioSinkError(
                    audioSinkError.localizedMessage ?: audioSinkError.javaClass.simpleName
                )
            }
        })

        auxPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                val changed = sharedAudioSessionId > 0 && audioSessionId != sharedAudioSessionId
                val recreated = if (audioSessionId > 0) {
                    effects.attachToSession(audioSessionId) || attachVisualizerSafe(audioSessionId)
                } else {
                    false
                }
                if (changed || recreated) {
                    transitionTracker.recordSessionIdChange(
                        newSessionId = audioSessionId,
                        changedFromExpected = changed,
                        effectsRecreated = recreated
                    )
                }
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                transitionTracker.recordAudioUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                transitionTracker.recordAudioSinkError(
                    audioSinkError.localizedMessage ?: audioSinkError.javaClass.simpleName
                )
            }
        })

        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                pushTelemetrySnapshot()
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                pushTelemetrySnapshot()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                pushTelemetrySnapshot()
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    SonoraPlaybackBridge.updateVisualizerBars(List(24) { 0f })
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                effects.isPlaybackActive = isPlaying
                if (!isPlaying) {
                    SonoraPlaybackBridge.updateVisualizerBars(List(24) { 0f })
                } else {
                    if (player.audioSessionId > 0) {
                        attachVisualizerSafe(player.audioSessionId)
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val resolvedItem = mediaItem ?: player.currentMediaItem
                activeMediaIdFlow.value = resolvedItem?.mediaId?.takeIf { it.isNotBlank() }
                beginTrackTransitionGuard(resolvedItem, reason)
                pushSessionCustomLayout(player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                pushSessionCustomLayout(player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                pushSessionCustomLayout(player)
            }
        })

        serviceScope.launch {
            while (isActive) {
                if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
                    pushTelemetrySnapshot()
                }
                delay(900L)
            }
        }

        serviceScope.launch {
            SonoraPlaybackBridge.prePlaybackPrepareNonce.collect { nonce ->
                if (nonce > 0L) {
                    effects.ensurePreparedBeforePlayback()
                }
            }
        }

        serviceScope.launch {
            app.preferences.settingsFlow
                .map { it.skipSilence }
                .distinctUntilChanged()
                .collect { skipSilence ->
                    preferredSkipSilence = skipSilence
                    auxPlayer.skipSilenceEnabled = false
                    if (!skipSilence) {
                        skipSilenceGuardJob?.cancel()
                        isInSkipSilenceGuard = false
                        player.skipSilenceEnabled = false
                    } else if (!isInSkipSilenceGuard) {
                        if (player.isPlaying && player.currentPosition < 4_000L) {
                            beginTrackTransitionGuard(player.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
                        } else {
                            player.skipSilenceEnabled = true
                        }
                    }
                }
        }

        serviceScope.launch {
            app.preferences.settingsFlow
                .map { it.playbackSpeed to it.playbackPitch }
                .distinctUntilChanged()
                .collect { (speed, pitch) ->
                    val params = PlaybackParameters(
                        speed.coerceIn(0.5f, 2.0f),
                        pitch.coerceIn(0.5f, 2.0f)
                    )
                    player.playbackParameters = params
                    auxPlayer.playbackParameters = params
                    pushTelemetrySnapshot()
                }
        }

        serviceScope.launch {
            app.preferences.settingsFlow
                .map { it.spatialAudioEnabled || it.dolbyAtmosEnabled }
                .distinctUntilChanged()
                .collect { spatialEnabled ->
                    val behavior = if (spatialEnabled) {
                        C.SPATIALIZATION_BEHAVIOR_AUTO
                    } else {
                        C.SPATIALIZATION_BEHAVIOR_NEVER
                    }
                    val updatedAttrs = AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .setSpatializationBehavior(behavior)
                        .build()
                    player.setAudioAttributes(updatedAttrs, true)
                    auxPlayer.setAudioAttributes(updatedAttrs, false)
                }
        }

        serviceScope.launch {
            SonoraPlaybackBridge.volumeMultiplier.collect { mult ->
                currentDuckMultiplier = mult.coerceIn(0f, 1f)
                player.volume = (currentDuckMultiplier * activeFadeMultiplier).coerceIn(0f, 1f)
            }
        }

        serviceScope.launch {
            SonoraPlaybackBridge.pendingPreCue.collect { preCue ->
                if (preCue != null) {
                    SonoraPlaybackBridge.consumePreCue(preCue.id)
                    preCueIncomingTrack(auxPlayer, preCue.incomingTrack.videoId, preCue.startPositionMs)
                }
            }
        }

        serviceScope.launch {
            SonoraPlaybackBridge.pendingTransition.collect { request ->
                if (request != null) {
                    SonoraPlaybackBridge.consumePendingTransition(request.id)
                    performAutoMixCrossfade(player, auxPlayer, request)
                }
            }
        }

        @kotlin.OptIn(ExperimentalCoroutinesApi::class)
        serviceScope.launch {
            activeMediaIdFlow
                .flatMapLatest { id ->
                    if (id.isNullOrBlank()) flowOf(false) else app.database.libraryDao().observeIsLiked(id)
                }
                .distinctUntilChanged()
                .collect { liked ->
                    currentTrackIsLiked = liked
                    pushSessionCustomLayout(player)
                    SonoraMediaWidgetProvider.updateLikedState(
                        context = this@SonoraPlaybackService,
                        videoId = activeMediaIdFlow.value,
                        isLiked = liked
                    )
                }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            putExtra(MainActivity.EXTRA_FROM_MEDIA_NOTIFICATION, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(CMD_TOGGLE_LIKE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CYCLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(
                        buildNotificationCustomLayout(
                            isLiked = currentTrackIsLiked,
                            shuffleEnabled = player.shuffleModeEnabled,
                            repeatMode = player.repeatMode
                        )
                    )
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_TOGGLE_LIKE -> toggleActiveTrackLike(player)
                    CMD_CYCLE_SHUFFLE -> {
                        player.shuffleModeEnabled = !player.shuffleModeEnabled
                        pushSessionCustomLayout(player)
                    }
                    CMD_CYCLE_REPEAT -> {
                        player.repeatMode = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        pushSessionCustomLayout(player)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()
        pushSessionCustomLayout(player)
    }

    private fun buildNotificationCustomLayout(
        isLiked: Boolean,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ): List<CommandButton> {
        val likeButton = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isLiked) "Quitar Me gusta" else "Me gusta")
            .setIconResId(
                if (isLiked) R.drawable.ic_notif_favorite_filled else R.drawable.ic_notif_favorite_border
            )
            .setSessionCommand(SessionCommand(CMD_TOGGLE_LIKE, Bundle.EMPTY))
            .setEnabled(true)
            .build()

        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(if (shuffleEnabled) "Aleatorio activado" else "Aleatorio desactivado")
            .setIconResId(
                if (shuffleEnabled) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off
            )
            .setSessionCommand(SessionCommand(CMD_CYCLE_SHUFFLE, Bundle.EMPTY))
            .setEnabled(true)
            .build()

        val repeatIconConst = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val repeatDrawable = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> R.drawable.ic_notif_repeat_one
            Player.REPEAT_MODE_ALL -> R.drawable.ic_notif_repeat_all
            else -> R.drawable.ic_notif_repeat_off
        }
        val repeatLabel = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> "Repetir una"
            Player.REPEAT_MODE_ALL -> "Repetir todas"
            else -> "No repetir"
        }
        val repeatButton = CommandButton.Builder(repeatIconConst)
            .setDisplayName(repeatLabel)
            .setIconResId(repeatDrawable)
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .setEnabled(true)
            .build()

        return listOf(likeButton, shuffleButton, repeatButton)
    }

    private fun pushSessionCustomLayout(player: Player) {
        val session = mediaSession ?: return
        session.setCustomLayout(
            buildNotificationCustomLayout(
                isLiked = currentTrackIsLiked,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode
            )
        )
    }

    private fun resolveActiveTrackForLike(player: Player?): Track? {
        val item = player?.currentMediaItem
        val mediaId = item?.mediaId?.takeIf { it.isNotBlank() }
        if (mediaId != null) {
            val meta = item.mediaMetadata
            val hint = streamResolverRef?.getTrackMetadataHint(mediaId)
            val title = meta.title?.toString()?.takeIf { it.isNotBlank() }
                ?: hint?.title?.takeIf { it.isNotBlank() }
                ?: return SonoraMediaWidgetProvider.readLatestTrack(this)
            val artist = meta.artist?.toString()?.takeIf { it.isNotBlank() }
                ?: hint?.artist.orEmpty()
            val album = meta.albumTitle?.toString()
            val artwork = meta.artworkUri?.toString().orEmpty()
            return Track(
                videoId = mediaId,
                title = title,
                artist = artist,
                album = album,
                artworkUrl = artwork,
                durationMs = hint?.durationMs ?: 0L,
                isLocal = mediaId.startsWith(LocalMusicRepository.LOCAL_ID_PREFIX)
            )
        }
        return SonoraMediaWidgetProvider.readLatestTrack(this)
    }

    private fun toggleActiveTrackLike(player: Player?) {
        val track = resolveActiveTrackForLike(player) ?: return
        val app = applicationContext as? SonoraApplication ?: return
        serviceScope.launch(Dispatchers.IO) {
            val newLiked = runCatching { app.repository.toggleLike(track) }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main.immediate) {
                currentTrackIsLiked = newLiked
                primaryPlayerRef?.let { pushSessionCustomLayout(it) }
                SonoraMediaWidgetProvider.updateLikedState(
                    context = this@SonoraPlaybackService,
                    videoId = track.videoId,
                    isLiked = newLiked
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = primaryPlayerRef
        if (intent != null && player != null) {
            when (intent.action) {
                ACTION_WIDGET_PLAY_PAUSE -> {
                    if (player.mediaItemCount > 0) {
                        if (player.isPlaying) player.pause() else player.play()
                        SonoraMediaWidgetProvider.requestRefreshFromService(this, player.isPlaying)
                    } else {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    }
                }
                ACTION_WIDGET_NEXT -> {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                        player.play()
                    }
                }
                ACTION_WIDGET_PREV -> {
                    if (player.currentPosition > 3500L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    }
                }
                ACTION_WIDGET_TOGGLE_LIKE -> {
                    toggleActiveTrackLike(player)
                }
            }
        } else if (intent?.action == ACTION_WIDGET_TOGGLE_LIKE) {
            toggleActiveTrackLike(null)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun setupAudioRouteObserver(effects: AudioEffectsController) {
        val mgr = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = mgr
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                effects.onAudioRouteChanged(detectActiveRoute(mgr))
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                effects.onAudioRouteChanged(detectActiveRoute(mgr))
            }
        }
        audioDeviceCallback = callback
        runCatching {
            mgr.registerAudioDeviceCallback(callback, null)
            effects.onAudioRouteChanged(detectActiveRoute(mgr))
        }
    }

    private fun detectActiveRoute(mgr: AudioManager): AudioOutputRoute {
        val outputs = runCatching {
            mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull().orEmpty()

        val hasBt = outputs.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        if (hasBt) return AudioOutputRoute.BLUETOOTH

        val hasWired = outputs.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        return if (hasWired) AudioOutputRoute.WIRED else AudioOutputRoute.SPEAKER
    }

    private fun encodingLabel(encoding: Int): String = when (encoding) {
        C.ENCODING_PCM_16BIT -> "PCM 16-bit"
        C.ENCODING_PCM_FLOAT -> "PCM Float"
        C.ENCODING_PCM_24BIT -> "PCM 24-bit"
        C.ENCODING_PCM_32BIT -> "PCM 32-bit"
        C.ENCODING_PCM_8BIT -> "PCM 8-bit"
        C.ENCODING_AAC_LC -> "AAC-LC"
        C.ENCODING_AC3 -> "AC3"
        C.ENCODING_E_AC3 -> "E-AC3"
        C.ENCODING_MP3 -> "MP3"
        else -> "Enc($encoding)"
    }

    private fun attachVisualizerSafe(audioSessionId: Int): Boolean {
        if (audioSessionId <= 0 || audioSessionId == visualizerSessionId) return false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        releaseVisualizer()
        var attached = false
        runCatching {
            val vis = Visualizer(audioSessionId)
            val range = Visualizer.getCaptureSizeRange()
            val targetSize = range.getOrNull(1)?.coerceAtMost(512) ?: 256
            vis.captureSize = targetSize
            vis.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                        if (fft == null || fft.size < 8) return
                        val barCount = 24
                        val step = ((fft.size / 2) / barCount).coerceAtLeast(1)
                        val bars = MutableList(barCount) { idx ->
                            val i = (idx * step * 2).coerceIn(2, fft.size - 2)
                            val re = fft[i].toDouble()
                            val im = fft[i + 1].toDouble()
                            val mag = hypot(re, im)
                            (mag / 48.0).toFloat().coerceIn(0.05f, 1f)
                        }
                        SonoraPlaybackBridge.updateVisualizerBars(bars)
                    }
                },
                (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(10000),
                false,
                true
            )
            vis.enabled = true
            visualizer = vis
            visualizerSessionId = audioSessionId
            attached = true
        }
        return attached
    }

    private fun releaseVisualizer() {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
        visualizerSessionId = 0
    }

    private suspend fun resolvePreResolvedMediaItem(videoId: String): MediaItem? {
        val localFile = withContext(Dispatchers.IO) {
            offlineManagerRef?.getLocalAudioFile(videoId)
        }
        if (localFile != null) {
            return MediaItem.Builder()
                .setMediaId(videoId)
                .setUri(Uri.fromFile(localFile))
                .build()
        }
        val resolver = streamResolverRef ?: return null
        val app = applicationContext as? SonoraApplication
        val resolved = withContext(Dispatchers.IO) {
            resolver.resolveAudioStream(videoId, allowHls = true).getOrNull()
                ?: run {
                    val hint = resolver.getTrackMetadataHint(videoId)
                    if (app != null && hint != null && hint.title.isNotBlank()) {
                        app.repository.findAlternatePlayableStream(
                            originalTrack = Track(
                                videoId = videoId,
                                title = hint.title,
                                artist = hint.artist,
                                durationMs = hint.durationMs
                            ),
                            allowHls = true
                        )
                    } else null
                }
        } ?: return null
        if (!resolved.sourceVideoId.isNullOrBlank() && resolved.sourceVideoId != videoId) {
            resolver.recordResolvedAlternate(videoId, resolved.sourceVideoId)
        }
        return buildMediaItemForResolvedStream(videoId, resolved)
    }

    private fun buildMediaItemForResolvedStream(videoId: String, stream: ResolvedStream): MediaItem {
        val isHls = stream.mimeType.contains("mpegURL", ignoreCase = true) ||
            stream.url.contains(".m3u8", ignoreCase = true)
        val builder = MediaItem.Builder()
            .setMediaId(videoId)
            .setUri(Uri.parse(stream.url))
        if (isHls) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        } else {
            val baseMime = stream.mimeType.substringBefore(";").trim()
            if (baseMime.isNotBlank() && baseMime != "audio/*") {
                builder.setMimeType(baseMime)
            }
            if (stream.url.startsWith("http", ignoreCase = true) && videoId.isNotBlank()) {
                val altSuffix = stream.sourceVideoId?.takeIf { it.isNotBlank() && it != videoId }
                val cacheKey = if (altSuffix != null) {
                    "sonora_audio_${videoId}_alt_$altSuffix"
                } else {
                    "sonora_audio_$videoId"
                }
                builder.setCustomCacheKey(cacheKey)
            }
        }
        return builder.build()
    }

    private fun preCueIncomingTrack(aux: ExoPlayer, videoId: String, startPositionMs: Long = 0L) {
        if (videoId.isBlank()) return
        if (preCuedVideoId == videoId && kotlin.math.abs(preCuedStartMs - startPositionMs) < 500L) return
        if (crossfadeJob?.isActive == true) return
        preCuedVideoId = videoId
        preCuedStartMs = startPositionMs.coerceAtLeast(0L)
        preCueJob?.cancel()
        preCueJob = serviceScope.launch {
            val incomingItem = resolvePreResolvedMediaItem(videoId) ?: return@launch
            if (preCuedVideoId != videoId || crossfadeJob?.isActive == true) return@launch
            runCatching {
                aux.pause()
                aux.stop()
                aux.clearMediaItems()
                aux.volume = 0f
                aux.setMediaItem(incomingItem, startPositionMs.coerceAtLeast(0L))
                aux.playWhenReady = false
                aux.prepare()
            }
        }
    }

    private fun performAutoMixCrossfade(
        primary: ExoPlayer,
        aux: ExoPlayer,
        request: AutoMixTransitionRequest
    ) {
        preCueJob?.cancel()
        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            val overlapMs = request.plan.overlapMs.coerceIn(1_500L, 16_000L)
            val entryMs = request.incomingStartPositionMs.coerceAtLeast(0L)
            var handedOffToPrimary = false
            try {
                SonoraPlaybackBridge.updateAutoMixState(
                    active = true,
                    status = "Mezclando • ${request.plan.transitionStyleLabel}"
                )

                val incomingId = request.incomingTrack.videoId
                if (preCuedVideoId != incomingId || aux.currentMediaItem?.mediaId != incomingId) {
                    preCuedVideoId = incomingId
                    preCuedStartMs = entryMs
                    val incomingItem = resolvePreResolvedMediaItem(incomingId) ?: return@launch
                    aux.pause()
                    aux.stop()
                    aux.clearMediaItems()
                    aux.volume = 0f
                    aux.setMediaItem(incomingItem, entryMs)
                    aux.playWhenReady = false
                    aux.prepare()
                } else if (kotlin.math.abs(aux.currentPosition - entryMs) > 400L) {
                    aux.seekTo(entryMs)
                }

                val auxReady = withTimeoutOrNull(2_600L) {
                    while (isActive &&
                        aux.playbackState != Player.STATE_READY &&
                        aux.playbackState != Player.STATE_ENDED
                    ) {
                        delay(25L)
                    }
                    aux.playbackState == Player.STATE_READY
                } ?: false

                if (!auxReady || !primary.playWhenReady) {
                    return@launch
                }

                if (kotlin.math.abs(aux.currentPosition - entryMs) > 400L) {
                    aux.seekTo(entryMs)
                }
                aux.volume = 0f
                aux.play()

                val startTimeMs = System.currentTimeMillis()
                val stepMs = 35L
                while (isActive) {
                    val activeId = primary.currentMediaItem?.mediaId
                    if (!primary.playWhenReady || (activeId != null && activeId != request.outgoingTrack.videoId && primary.playbackState != Player.STATE_ENDED)) {
                        break
                    }
                    val elapsed = System.currentTimeMillis() - startTimeMs
                    val progress = (elapsed.toFloat() / overlapMs.toFloat()).coerceIn(0f, 1f)
                    val (outGain, inGain) = AutoMixEngine.curveGains(progress, request.curveType)

                    if (primary.playbackState != Player.STATE_ENDED) {
                        activeFadeMultiplier = outGain
                        primary.volume = (activeFadeMultiplier * currentDuckMultiplier).coerceIn(0f, 1f)
                    }
                    aux.volume = (inGain * currentDuckMultiplier).coerceIn(0f, 1f)

                    if (progress >= 1f) break
                    delay(stepMs)
                }

                if (isActive && aux.isPlaying) {
                    handedOffToPrimary = true
                    activeFadeMultiplier = 0f
                    primary.volume = 0f

                    val handoffPos = aux.currentPosition.coerceAtLeast(entryMs) + 45L
                    if (request.nextQueueIndex in 0 until primary.mediaItemCount) {
                        primary.seekTo(request.nextQueueIndex, handoffPos)
                    } else if (primary.hasNextMediaItem()) {
                        primary.seekToNextMediaItem()
                        primary.seekTo(handoffPos)
                    }
                    primary.play()

                    withTimeoutOrNull(1_400L) {
                        while (isActive && primary.playbackState != Player.STATE_READY) {
                            delay(25L)
                        }
                    }

                    val microSteps = 5
                    for (i in 1..microSteps) {
                        val frac = i.toFloat() / microSteps.toFloat()
                        activeFadeMultiplier = frac
                        primary.volume = (activeFadeMultiplier * currentDuckMultiplier).coerceIn(0f, 1f)
                        aux.volume = ((1f - frac) * currentDuckMultiplier).coerceIn(0f, 1f)
                        delay(40L)
                    }
                }
            } finally {
                runCatching {
                    aux.pause()
                    aux.stop()
                    aux.clearMediaItems()
                }
                preCuedVideoId = null
                preCuedStartMs = 0L
                activeFadeMultiplier = 1.0f
                primary.volume = currentDuckMultiplier
                if (handedOffToPrimary && !primary.playWhenReady) {
                    primary.play()
                }
                SonoraPlaybackBridge.updateAutoMixState(active = false, status = null)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        skipSilenceGuardJob?.cancel()
        preCueJob?.cancel()
        crossfadeJob?.cancel()
        releaseVisualizer()
        audioDeviceCallback?.let { cb ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
        audioManager = null
        runCatching {
            crossfadePlayer?.release()
            crossfadePlayer = null
        }
        primaryPlayerRef = null
        audioEffectsController?.releaseEffects()
        audioEffectsController = null
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.sonora.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.example.sonora.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREV = "com.example.sonora.action.WIDGET_PREV"
        const val ACTION_WIDGET_TOGGLE_LIKE = "com.example.sonora.action.WIDGET_TOGGLE_LIKE"

        const val CMD_TOGGLE_LIKE = "com.example.sonora.cmd.TOGGLE_LIKE"
        const val CMD_CYCLE_SHUFFLE = "com.example.sonora.cmd.CYCLE_SHUFFLE"
        const val CMD_CYCLE_REPEAT = "com.example.sonora.cmd.CYCLE_REPEAT"

        @Volatile
        private var sharedMediaCache: SimpleCache? = null

        @OptIn(UnstableApi::class)
        private fun getOrCreateMediaCache(context: Context): SimpleCache {
            sharedMediaCache?.let { return it }
            return synchronized(this) {
                sharedMediaCache ?: SimpleCache(
                    File(context.applicationContext.cacheDir, "sonora_media_cache"),
                    LeastRecentlyUsedCacheEvictor(220L * 1024L * 1024L),
                    StandaloneDatabaseProvider(context.applicationContext)
                ).also { sharedMediaCache = it }
            }
        }

        @OptIn(UnstableApi::class)
        fun evictCacheForVideo(context: Context, videoId: String) {
            if (videoId.isBlank()) return
            runCatching {
                val cache = getOrCreateMediaCache(context)
                val prefix = "sonora_audio_${videoId}_"
                val exactLegacyKey = "sonora_audio_$videoId"
                cache.keys
                    .filter { it == exactLegacyKey || it.startsWith(prefix) }
                    .forEach { key -> cache.removeResource(key) }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private class SonoraRoutingDataSource(
    private val localDataSource: DataSource,
    private val resolvingHttpDataSource: DataSource,
    private val cacheDataSource: DataSource,
    private val mediaCache: SimpleCache,
    private val streamResolver: StreamResolver,
    private val offlineManager: com.example.data.repository.OfflineDownloadManager,
    private val localMusicRepo: LocalMusicRepository,
    private val preResolvedOnlineSpecs: ConcurrentHashMap<String, ResolvedStream>,
    private val onlineSpecResolver: suspend (String) -> ResolvedStream?
) : DataSource {
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        localDataSource.addTransferListener(transferListener)
        resolvingHttpDataSource.addTransferListener(transferListener)
        cacheDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        val (delegate, finalSpec) = when (uri.scheme) {
            "content", "file" -> localDataSource to dataSpec
            "sonora" -> {
                val videoId = uri.host ?: uri.lastPathSegment
                    ?: throw IOException("ID de pista inválido")
                val localSafTrack = if (videoId.startsWith(LocalMusicRepository.LOCAL_ID_PREFIX)) {
                    runBlocking { localMusicRepo.getLocalTrack(videoId) }
                } else null
                if (localSafTrack != null) {
                    localDataSource to dataSpec.buildUpon()
                        .setUri(Uri.parse(localSafTrack.contentUri))
                        .build()
                } else {
                    val localFile = runBlocking { offlineManager.getLocalAudioFile(videoId) }
                    if (localFile != null) {
                        localDataSource to dataSpec.buildUpon()
                            .setUri(Uri.fromFile(localFile))
                            .build()
                    } else {
                        val resolved = streamResolver.getCachedStream(videoId, allowHls = false)
                            ?: runBlocking { onlineSpecResolver(videoId) }
                                ?.also { preResolvedOnlineSpecs[videoId] = it }
                        if (dataSpec.key == null && resolved != null) {
                            val mimeSlug = resolved.mimeType
                                .substringBefore(';')
                                .trim()
                                .lowercase()
                                .replace('/', '_')
                                .ifBlank { "raw" }
                            val discriminator = resolved.sourceVideoId
                                ?.takeIf { it.isNotBlank() && it != videoId }
                                ?: resolved.url.substringBefore('?').hashCode().toUInt().toString(16)
                            cacheDataSource to dataSpec.buildUpon()
                                .setKey("sonora_audio_${videoId}_${mimeSlug}_$discriminator")
                                .build()
                        } else {
                            val cacheKey = dataSpec.key ?: "sonora_audio_$videoId"
                            val cacheSpec = if (dataSpec.key == null) {
                                dataSpec.buildUpon().setKey(cacheKey).build()
                            } else {
                                dataSpec
                            }
                            cacheDataSource to cacheSpec
                        }
                    }
                }
            }
            else -> {
                val urlStr = uri.toString()
                if (urlStr.contains(".m3u8", ignoreCase = true)) {
                    resolvingHttpDataSource to dataSpec
                } else {
                    cacheDataSource to dataSpec
                }
            }
        }
        activeDelegate = delegate
        return delegate.open(finalSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}
