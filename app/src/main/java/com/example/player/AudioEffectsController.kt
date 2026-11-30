package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import com.example.data.local.SonoraPreferences
import com.example.model.AudioOutputRoute
import com.example.model.DeviceEqProfile
import com.example.model.EqPreset
import com.example.model.Track
import com.example.model.TransitionCurveType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AudioEffectsController(
    private val preferences: SonoraPreferences,
    private val elapsedMsProvider: () -> Long = {
        runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }
    }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var virtualizer: Virtualizer? = null

    private var eqEnabled: Boolean = false
    private var eqPreset: EqPreset = EqPreset.FLAT
    private var bassStrength: Int = 0
    private var normalizeVolume: Boolean = false
    private var dolbyAtmosEnabled: Boolean = false
    private var spatialAudioEnabled: Boolean = false
    private var savedProfilesJson: String = ""
    private var activeRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER

    @Volatile
    var isPlaybackActive: Boolean = false

    private var transitionFreezeUntilMs: Long = 0L
    private var deferredApplyJob: Job? = null
    private var loudnessRampJob: Job? = null

    private var lastAppliedVirtActive: Boolean? = null
    private var lastAppliedVirtStrength: Short? = null
    private var lastAppliedEqActive: Boolean? = null
    private var lastAppliedEqBands: List<Short>? = null
    private var lastAppliedBassActive: Boolean? = null
    private var lastAppliedBassStrength: Short? = null
    private var lastAppliedLoudnessActive: Boolean? = null
    private var lastAppliedLoudnessGainMb: Int = 0

    var attachRecreationCount: Int = 0
        private set

    init {
        scope.launch {
            preferences.settingsFlow.collectLatest { settings ->
                eqEnabled = settings.eqEnabled
                eqPreset = settings.eqPreset
                bassStrength = settings.bassBoostStrength
                normalizeVolume = settings.normalizeVolume
                dolbyAtmosEnabled = settings.dolbyAtmosEnabled
                spatialAudioEnabled = settings.spatialAudioEnabled
                savedProfilesJson = settings.deviceEqProfilesJson
                applyCurrentSettings(forceImmediate = !isPlaybackActive)
            }
        }
    }

    fun onAudioRouteChanged(newRoute: AudioOutputRoute) {
        if (newRoute == activeRoute) return
        val previousRoute = activeRoute
        activeRoute = newRoute
        SonoraPlaybackBridge.updateAudioRoute(newRoute)
        scope.launch {
            // Persist previous route's profile before switching
            preferences.saveDeviceEqProfile(
                previousRoute,
                DeviceEqProfile(
                    eqEnabled = eqEnabled,
                    presetName = eqPreset.name,
                    bassBoostStrength = bassStrength
                )
            )
            // Restore target route profile if saved previously
            val restored = SonoraPreferences.parseDeviceEqProfiles(savedProfilesJson)[newRoute.name]
            if (restored != null) {
                val restoredPreset = runCatching { EqPreset.valueOf(restored.presetName) }
                    .getOrDefault(EqPreset.FLAT)
                preferences.setEqEnabled(restored.eqEnabled)
                preferences.setEqPreset(restoredPreset)
                preferences.setBassBoostStrength(restored.bassBoostStrength)
            }
        }
    }

    /**
     * Attaches Android AudioFX instances once for [audioSessionId].
     * Strictly a no-op if [audioSessionId] is unchanged so effects are never recreated across tracks.
     * @return true if effects were attached/recreated, false if skipped because session did not change.
     */
    fun attachToSession(audioSessionId: Int): Boolean {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return false
        releaseEffects()
        currentSessionId = audioSessionId
        attachRecreationCount++

        runCatching { equalizer = Equalizer(0, audioSessionId) }
        runCatching { bassBoost = BassBoost(0, audioSessionId) }
        runCatching { loudnessEnhancer = LoudnessEnhancer(audioSessionId) }
        runCatching { virtualizer = Virtualizer(0, audioSessionId) }
        applyCurrentSettings(forceImmediate = true)
        return true
    }

    fun attachedSessionId(): Int = currentSessionId

    /**
     * Ensures normalization/effect parameters are already applied before playback starts.
     */
    fun ensurePreparedBeforePlayback() {
        if (!isPlaybackActive) {
            applyCurrentSettings(forceImmediate = true)
        }
    }

    /**
     * Prevents mutating AudioFX parameters during the initial seconds of a song transition.
     */
    fun notifyTrackTransitionStarted(lockWindowMs: Long = 4_000L) {
        val now = elapsedMsProvider()
        val targetUntil = now + lockWindowMs.coerceAtLeast(0L)
        if (targetUntil > transitionFreezeUntilMs) {
            transitionFreezeUntilMs = targetUntil
        }
    }

    private fun isWithinTransitionFreeze(): Boolean {
        return isPlaybackActive && elapsedMsProvider() < transitionFreezeUntilMs
    }

    private fun applyCurrentSettings(forceImmediate: Boolean = false) {
        if (!forceImmediate && isWithinTransitionFreeze()) {
            val delayMs = (transitionFreezeUntilMs - elapsedMsProvider()).coerceAtLeast(50L)
            deferredApplyJob?.cancel()
            deferredApplyJob = scope.launch {
                delay(delayMs)
                applyCurrentSettings(forceImmediate = false)
            }
            return
        }
        deferredApplyJob?.cancel()

        val atmosActive = dolbyAtmosEnabled
        val spatialActive = spatialAudioEnabled

        virtualizer?.let { virt ->
            runCatching {
                val active = atmosActive || spatialActive
                val targetStrength = when {
                    atmosActive && spatialActive -> 940
                    spatialActive -> 800
                    else -> 680
                }.toShort()
                if (lastAppliedVirtActive != active) {
                    virt.enabled = active
                    lastAppliedVirtActive = active
                }
                if (active && virt.strengthSupported && lastAppliedVirtStrength != targetStrength) {
                    virt.setStrength(targetStrength)
                    lastAppliedVirtStrength = targetStrength
                }
            }
        }

        equalizer?.let { eq ->
            runCatching {
                val shouldEnableEq = eqEnabled || atmosActive
                if (lastAppliedEqActive != shouldEnableEq) {
                    eq.enabled = shouldEnableEq
                    lastAppliedEqActive = shouldEnableEq
                }
                if (shouldEnableEq) {
                    val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
                    val range = eq.bandLevelRange
                    val minMb = range.getOrNull(0)?.toInt() ?: -1500
                    val maxMb = range.getOrNull(1)?.toInt() ?: 1500
                    val userOffsets = if (eqEnabled) eqPreset.bandOffsetsDb else listOf(0, 0, 0, 0, 0)
                    val atmosOffsets = if (atmosActive) listOf(2, 0, 1, 2, 3) else listOf(0, 0, 0, 0, 0)
                    val desiredLevels = List(bands) { band ->
                        val mappedIdx = ((band.toFloat() / bands.coerceAtLeast(1)) * userOffsets.size)
                            .toInt()
                            .coerceIn(0, userOffsets.lastIndex)
                        val dbStep = (userOffsets[mappedIdx] + atmosOffsets[mappedIdx]).coerceIn(-6, 7)
                        (dbStep * 175).coerceIn(minMb, maxMb).toShort()
                    }
                    if (lastAppliedEqBands != desiredLevels) {
                        desiredLevels.forEachIndexed { band, level ->
                            eq.setBandLevel(band.toShort(), level)
                        }
                        lastAppliedEqBands = desiredLevels
                    }
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                val effectiveBass = when {
                    eqEnabled && bassStrength > 0 -> bassStrength
                    atmosActive -> 260
                    else -> 0
                }
                val active = effectiveBass > 0
                val targetStrength = effectiveBass.coerceIn(0, 1000).toShort()
                if (lastAppliedBassActive != active) {
                    bb.enabled = active
                    lastAppliedBassActive = active
                }
                if (active && bb.strengthSupported && lastAppliedBassStrength != targetStrength) {
                    bb.setStrength(targetStrength)
                    lastAppliedBassStrength = targetStrength
                }
            }
        }

        loudnessEnhancer?.let { le ->
            val targetActive = normalizeVolume || atmosActive
            val targetGainMb = when {
                !targetActive -> 0
                normalizeVolume && atmosActive -> 480
                normalizeVolume -> 420
                else -> 220
            }
            applyLoudnessGain(
                le = le,
                targetActive = targetActive,
                targetGainMb = targetGainMb,
                immediate = forceImmediate || !isPlaybackActive
            )
        }
    }

    private fun applyLoudnessGain(
        le: LoudnessEnhancer,
        targetActive: Boolean,
        targetGainMb: Int,
        immediate: Boolean
    ) {
        if (lastAppliedLoudnessActive == targetActive &&
            (!targetActive || lastAppliedLoudnessGainMb == targetGainMb)
        ) {
            return
        }
        loudnessRampJob?.cancel()
        if (immediate) {
            runCatching {
                if (targetActive) {
                    le.setTargetGain(targetGainMb)
                    le.enabled = true
                } else {
                    le.setTargetGain(0)
                    le.enabled = false
                }
                lastAppliedLoudnessActive = targetActive
                lastAppliedLoudnessGainMb = if (targetActive) targetGainMb else 0
            }
            return
        }

        val startGain = if (lastAppliedLoudnessActive == true) lastAppliedLoudnessGainMb else 0
        val endGain = if (targetActive) targetGainMb else 0
        loudnessRampJob = scope.launch {
            runCatching {
                if (targetActive) {
                    le.enabled = true
                }
                val steps = 10
                val stepMs = 20L // 10 * 20ms = 200ms smooth gain ramp
                for (i in 1..steps) {
                    val fraction = i.toFloat() / steps.toFloat()
                    val stepGain = (startGain + (endGain - startGain) * fraction).toInt()
                    le.setTargetGain(stepGain)
                    lastAppliedLoudnessGainMb = stepGain
                    delay(stepMs)
                }
                le.setTargetGain(endGain)
                if (!targetActive) {
                    le.enabled = false
                }
                lastAppliedLoudnessActive = targetActive
                lastAppliedLoudnessGainMb = endGain
            }
        }
    }

    fun releaseEffects() {
        deferredApplyJob?.cancel()
        loudnessRampJob?.cancel()
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        virtualizer = null
        currentSessionId = 0
        lastAppliedVirtActive = null
        lastAppliedVirtStrength = null
        lastAppliedEqActive = null
        lastAppliedEqBands = null
        lastAppliedBassActive = null
        lastAppliedBassStrength = null
        lastAppliedLoudnessActive = null
        lastAppliedLoudnessGainMb = 0
    }
}

data class AutoMixTransitionRequest(
    val id: Long,
    val outgoingTrack: Track,
    val incomingTrack: Track,
    val nextQueueIndex: Int,
    val outgoingPositionMs: Long,
    val plan: AutoMixPlan,
    val incomingStartPositionMs: Long = plan.incomingStartPositionMs,
    val curveType: TransitionCurveType = plan.curveType
)

data class AutoMixPreCueRequest(
    val id: Long,
    val incomingTrack: Track,
    val startPositionMs: Long = 0L
)

data class LiveAudioTelemetry(
    val codec: String = "--",
    val sampleMimeType: String = "--",
    val bitrateBps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val pcmEncoding: Int = 0,
    val audioSessionId: Int = 0,
    val bufferedMs: Long = 0L,
    val bufferPercent: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f
)

object SonoraPlaybackBridge {
    private val _volumeMultiplier = MutableStateFlow(1.0f)
    val volumeMultiplier = _volumeMultiplier.asStateFlow()

    private val _autoMixActive = MutableStateFlow(false)
    val autoMixActive = _autoMixActive.asStateFlow()

    private val _autoMixStatus = MutableStateFlow<String?>(null)
    val autoMixStatus = _autoMixStatus.asStateFlow()

    private val _pendingPreCue = MutableStateFlow<AutoMixPreCueRequest?>(null)
    val pendingPreCue = _pendingPreCue.asStateFlow()

    private val _pendingTransition = MutableStateFlow<AutoMixTransitionRequest?>(null)
    val pendingTransition = _pendingTransition.asStateFlow()

    private val _liveTelemetry = MutableStateFlow(LiveAudioTelemetry())
    val liveTelemetry = _liveTelemetry.asStateFlow()

    private val _activeAudioRoute = MutableStateFlow(AudioOutputRoute.SPEAKER)
    val activeAudioRoute = _activeAudioRoute.asStateFlow()

    private val _visualizerBars = MutableStateFlow(List(24) { 0f })
    val visualizerBars = _visualizerBars.asStateFlow()

    private val _transitionDiagnostics = MutableStateFlow<List<TransitionDiagnosticEntry>>(emptyList())
    val transitionDiagnostics = _transitionDiagnostics.asStateFlow()

    private val _prePlaybackPrepareNonce = MutableStateFlow(0L)
    val prePlaybackPrepareNonce = _prePlaybackPrepareNonce.asStateFlow()

    private val duckScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var duckRampJob: Job? = null

    fun setDucking(ducked: Boolean) {
        val target = if (ducked) 0.27f else 1.0f
        val start = _volumeMultiplier.value
        if (kotlin.math.abs(start - target) < 0.01f) {
            duckRampJob?.cancel()
            _volumeMultiplier.value = target
            return
        }
        duckRampJob?.cancel()
        duckRampJob = duckScope.launch {
            val steps = 15
            val stepDelayMs = 20L // 15 * 20ms = 300ms smooth ramp
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                _volumeMultiplier.value = start + (target - start) * t
                delay(stepDelayMs)
            }
            _volumeMultiplier.value = target
        }
    }

    fun requestPreCueIncoming(track: Track, startPositionMs: Long = 0L) {
        _pendingPreCue.value = AutoMixPreCueRequest(
            id = System.nanoTime(),
            incomingTrack = track,
            startPositionMs = startPositionMs.coerceAtLeast(0L)
        )
    }

    fun consumePreCue(requestId: Long) {
        if (_pendingPreCue.value?.id == requestId) {
            _pendingPreCue.value = null
        }
    }

    fun requestAutoMixTransition(request: AutoMixTransitionRequest) {
        _pendingTransition.value = request
    }

    fun consumePendingTransition(requestId: Long) {
        if (_pendingTransition.value?.id == requestId) {
            _pendingTransition.value = null
        }
    }

    fun updateAutoMixState(active: Boolean, status: String?) {
        _autoMixActive.value = active
        _autoMixStatus.value = status
    }

    fun updateLiveTelemetry(telemetry: LiveAudioTelemetry) {
        _liveTelemetry.value = telemetry
    }

    fun updateAudioRoute(route: AudioOutputRoute) {
        _activeAudioRoute.value = route
    }

    fun updateVisualizerBars(bars: List<Float>) {
        _visualizerBars.value = bars
    }

    fun updateTransitionDiagnostics(entries: List<TransitionDiagnosticEntry>) {
        _transitionDiagnostics.value = entries
    }

    fun notifyPrepareEffectsBeforePlayback() {
        _prePlaybackPrepareNonce.value = System.nanoTime()
    }
}
