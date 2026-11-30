package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SonoraPreferences
import com.example.player.AudioEffectsController
import com.example.player.TransitionDiagnosticTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioTransitionStabilityTest {

    @Test
    fun `AudioEffectsController keeps effects attached across track changes when session id is unchanged`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val controller = AudioEffectsController(SonoraPreferences(context))
        try {
            assertTrue(controller.attachToSession(4201))
            assertEquals(1, controller.attachRecreationCount)
            assertEquals(4201, controller.attachedSessionId())

            // Re-attaching with the exact same session ID must be a strict no-op.
            assertFalse(controller.attachToSession(4201))
            assertEquals(1, controller.attachRecreationCount)
            assertEquals(4201, controller.attachedSessionId())

            // Invalid session ID (0) must also be ignored.
            assertFalse(controller.attachToSession(0))
            assertEquals(1, controller.attachRecreationCount)
        } finally {
            controller.releaseEffects()
        }
    }

    @Test
    fun `TransitionDiagnosticTracker bounds history to 20 entries and records sink telemetry`() {
        val loggedMessages = mutableListOf<String>()
        val tracker = TransitionDiagnosticTracker(
            maxEntries = 20,
            logger = { _, tag, message -> loggedMessages += "$tag:$message" }
        )

        repeat(25) { index ->
            tracker.recordTransition(
                videoId = "vid_$index",
                trackTitle = "Track $index",
                reason = "AUTO",
                outputCodec = "PCM_16BIT",
                outputSampleRateHz = 48_000,
                incomingCodec = "audio/opus",
                incomingSampleRateHz = 48_000,
                audioSessionId = 4201,
                audioSessionChanged = false,
                effectsRecreated = false,
                skipSilenceConfigured = true,
                skipSilenceActiveAtStart = false,
                playbackSpeed = 1.0f,
                playbackPitch = 1.0f,
                offloadDisabled = true,
                floatOutputDisabled = true,
                timestampMs = 1_000L + index
            )
        }

        val snapshot = tracker.snapshot()
        assertEquals(20, snapshot.size)
        assertEquals("vid_24", snapshot.first().videoId)
        assertEquals("vid_5", snapshot.last().videoId)
        assertFalse(snapshot.first().skipSilenceActiveAtStart)
        assertTrue(snapshot.first().offloadDisabled)
        assertTrue(snapshot.first().floatOutputDisabled)

        tracker.updateCurrentInputFormat("audio/mp4a-latm", 44_100)
        tracker.updateCurrentOutputFormat("PCM_16BIT", 44_100)
        tracker.recordAudioUnderrun(bufferSize = 8192, bufferSizeMs = 42L, elapsedSinceLastFeedMs = 95L)
        tracker.recordAudioSinkError("AudioTrack write failed")
        tracker.markSkipSilenceReenabled()

        val updated = tracker.snapshot().first()
        assertEquals("audio/mp4a-latm", updated.incomingCodec)
        assertEquals(44_100, updated.incomingSampleRateHz)
        assertEquals(44_100, updated.outputSampleRateHz)
        assertEquals(1, updated.underrunCount)
        assertEquals("buf=8192B/42ms gap=95ms", updated.lastUnderrunDetail)
        assertEquals("AudioTrack write failed", updated.sinkErrorDetail)
        assertTrue(updated.skipSilenceReenabledAfter4s)
        assertTrue(loggedMessages.all { it.startsWith("${TransitionDiagnosticTracker.TAG}:") })
    }
}
