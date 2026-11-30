package com.example.player

import android.util.Log

data class TransitionDiagnosticEntry(
    val id: Long,
    val timestampMs: Long,
    val videoId: String,
    val trackTitle: String,
    val reason: String,
    val outputCodec: String = "--",
    val outputSampleRateHz: Int = 0,
    val incomingCodec: String = "--",
    val incomingSampleRateHz: Int = 0,
    val audioSessionId: Int = 0,
    val audioSessionChanged: Boolean = false,
    val effectsRecreated: Boolean = false,
    val skipSilenceConfigured: Boolean = false,
    val skipSilenceActiveAtStart: Boolean = false,
    val skipSilenceReenabledAfter4s: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val offloadDisabled: Boolean = true,
    val floatOutputDisabled: Boolean = true,
    val underrunCount: Int = 0,
    val lastUnderrunDetail: String? = null,
    val sinkErrorDetail: String? = null
)

class TransitionDiagnosticTracker(
    private val maxEntries: Int = MAX_ENTRIES,
    private val logger: (priority: Int, tag: String, message: String) -> Unit = { priority, tag, message ->
        runCatching {
            when (priority) {
                Log.WARN -> Log.w(tag, message)
                Log.ERROR -> Log.e(tag, message)
                else -> Log.i(tag, message)
            }
        }
    },
    private val onUpdated: (List<TransitionDiagnosticEntry>) -> Unit = {}
) {
    private val lock = Any()
    private val entries = ArrayDeque<TransitionDiagnosticEntry>(maxEntries)
    private var nextId: Long = 1L

    fun snapshot(): List<TransitionDiagnosticEntry> = synchronized(lock) { entries.toList() }

    fun recordTransition(
        videoId: String,
        trackTitle: String,
        reason: String,
        outputCodec: String,
        outputSampleRateHz: Int,
        incomingCodec: String,
        incomingSampleRateHz: Int,
        audioSessionId: Int,
        audioSessionChanged: Boolean,
        effectsRecreated: Boolean,
        skipSilenceConfigured: Boolean,
        skipSilenceActiveAtStart: Boolean,
        playbackSpeed: Float,
        playbackPitch: Float,
        offloadDisabled: Boolean,
        floatOutputDisabled: Boolean,
        timestampMs: Long = System.currentTimeMillis()
    ): TransitionDiagnosticEntry {
        val entry = TransitionDiagnosticEntry(
            id = synchronized(lock) { nextId++ },
            timestampMs = timestampMs,
            videoId = videoId,
            trackTitle = trackTitle.ifBlank { videoId },
            reason = reason,
            outputCodec = outputCodec.ifBlank { "--" },
            outputSampleRateHz = outputSampleRateHz,
            incomingCodec = incomingCodec.ifBlank { "--" },
            incomingSampleRateHz = incomingSampleRateHz,
            audioSessionId = audioSessionId,
            audioSessionChanged = audioSessionChanged,
            effectsRecreated = effectsRecreated,
            skipSilenceConfigured = skipSilenceConfigured,
            skipSilenceActiveAtStart = skipSilenceActiveAtStart,
            skipSilenceReenabledAfter4s = false,
            playbackSpeed = playbackSpeed,
            playbackPitch = playbackPitch,
            offloadDisabled = offloadDisabled,
            floatOutputDisabled = floatOutputDisabled
        )
        val snapshotList = synchronized(lock) {
            entries.addFirst(entry)
            while (entries.size > maxEntries) {
                entries.removeLast()
            }
            entries.toList()
        }
        onUpdated(snapshotList)
        logger(
            Log.INFO,
            TAG,
            "change track=\"${entry.trackTitle}\" id=${entry.videoId} reason=${entry.reason} " +
                "out=${entry.outputCodec}@${entry.outputSampleRateHz}Hz " +
                "in=${entry.incomingCodec}@${entry.incomingSampleRateHz}Hz " +
                "sessionId=${entry.audioSessionId} sessionChanged=${entry.audioSessionChanged} " +
                "effectsRecreated=${entry.effectsRecreated} skipSilenceCfg=${entry.skipSilenceConfigured} " +
                "skipSilenceAtStart=${entry.skipSilenceActiveAtStart} speed=${entry.playbackSpeed} " +
                "pitch=${entry.playbackPitch} offloadDisabled=${entry.offloadDisabled} " +
                "floatDisabled=${entry.floatOutputDisabled}"
        )
        return entry
    }

    fun updateCurrentInputFormat(codec: String, sampleRateHz: Int) {
        val updated = updateLatest { current ->
            current.copy(
                incomingCodec = codec.ifBlank { current.incomingCodec },
                incomingSampleRateHz = sampleRateHz.takeIf { it > 0 } ?: current.incomingSampleRateHz
            )
        } ?: return
        logger(
            Log.INFO,
            TAG,
            "input_format track=\"${updated.trackTitle}\" in=${updated.incomingCodec}@${updated.incomingSampleRateHz}Hz"
        )
    }

    fun updateCurrentOutputFormat(codec: String, sampleRateHz: Int) {
        val updated = updateLatest { current ->
            current.copy(
                outputCodec = codec.ifBlank { current.outputCodec },
                outputSampleRateHz = sampleRateHz.takeIf { it > 0 } ?: current.outputSampleRateHz
            )
        } ?: return
        logger(
            Log.INFO,
            TAG,
            "output_format track=\"${updated.trackTitle}\" out=${updated.outputCodec}@${updated.outputSampleRateHz}Hz"
        )
    }

    fun recordSessionIdChange(newSessionId: Int, changedFromExpected: Boolean, effectsRecreated: Boolean) {
        val updated = updateLatest { current ->
            current.copy(
                audioSessionId = newSessionId.takeIf { it > 0 } ?: current.audioSessionId,
                audioSessionChanged = current.audioSessionChanged || changedFromExpected,
                effectsRecreated = current.effectsRecreated || effectsRecreated
            )
        }
        logger(
            if (changedFromExpected || effectsRecreated) Log.WARN else Log.INFO,
            TAG,
            "onAudioSessionIdChanged sessionId=$newSessionId changed=$changedFromExpected " +
                "effectsRecreated=$effectsRecreated track=\"${updated?.trackTitle ?: "--"}\""
        )
    }

    fun markSkipSilenceReenabled() {
        val updated = updateLatest { current ->
            current.copy(skipSilenceReenabledAfter4s = true)
        }
        logger(
            Log.INFO,
            TAG,
            "skipSilence re-enabled after 4s guard for track=\"${updated?.trackTitle ?: "--"}\""
        )
    }

    fun recordAudioUnderrun(bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        val detail = "buf=${bufferSize}B/${bufferSizeMs}ms gap=${elapsedSinceLastFeedMs}ms"
        val updated = updateLatest { current ->
            current.copy(
                underrunCount = current.underrunCount + 1,
                lastUnderrunDetail = detail
            )
        }
        logger(
            Log.WARN,
            TAG,
            "onAudioUnderrun track=\"${updated?.trackTitle ?: "--"}\" count=${updated?.underrunCount ?: 1} $detail"
        )
    }

    fun recordAudioSinkError(detail: String) {
        val clean = detail.ifBlank { "Error de AudioSink" }
        val updated = updateLatest { current ->
            current.copy(sinkErrorDetail = clean)
        }
        logger(
            Log.ERROR,
            TAG,
            "onAudioSinkError track=\"${updated?.trackTitle ?: "--"}\" error=\"$clean\""
        )
    }

    private inline fun updateLatest(
        transform: (TransitionDiagnosticEntry) -> TransitionDiagnosticEntry
    ): TransitionDiagnosticEntry? {
        var updatedEntry: TransitionDiagnosticEntry? = null
        val snapshotList = synchronized(lock) {
            val head = entries.firstOrNull() ?: return null
            val transformed = transform(head)
            entries.removeFirst()
            entries.addFirst(transformed)
            updatedEntry = transformed
            entries.toList()
        }
        onUpdated(snapshotList)
        return updatedEntry
    }

    companion object {
        const val TAG = "Transition"
        const val MAX_ENTRIES = 20
    }
}
