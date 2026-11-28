package com.yieldzero.prototype.audio

import kotlin.math.*
import kotlin.test.*

class AcousticSynthesizerTest {

    @Test
    fun testAllSixteenTracksGenerateDistinctNonZeroBuffers() {
        val tracks = AmbientTrack.values()
        assertEquals(16, tracks.size, "Must have exactly 16 ambient tracks")

        val rmsValues = mutableMapOf<AmbientTrack, Double>()

        for (track in tracks) {
            val buffer = AcousticSynthesizer.generatePcmBuffer(track, sampleRate = 44100, durationSeconds = 3.0)
            assertEquals(44100 * 3, buffer.size, "Track ${track.name} buffer size mismatch")

            // Check amplitude bounds
            var maxVal = Short.MIN_VALUE
            var minVal = Short.MAX_VALUE
            var sumSquares = 0.0

            for (sample in buffer) {
                if (sample > maxVal) maxVal = sample
                if (sample < minVal) minVal = sample
                sumSquares += (sample.toDouble() * sample.toDouble())
            }

            val rms = sqrt(sumSquares / buffer.size)
            rmsValues[track] = rms

            // Must have audible signal (not complete silence)
            assertTrue(rms > 200.0, "Track ${track.name} RMS is too low ($rms), effectively silent")
            // Must not exceed clipping threshold
            assertTrue(maxVal <= 32767, "Track ${track.name} exceeds max PCM amplitude")
            assertTrue(minVal >= -32768, "Track ${track.name} exceeds min PCM amplitude")

            // Verify loop continuity: difference between first sample and last sample
            val loopDelta = abs(buffer.first().toInt() - buffer.last().toInt())
            assertTrue(
                loopDelta < 1800,
                "Track ${track.name} has loop discontinuity pop (delta = $loopDelta)"
            )
        }

        // Verify distinctness between sounds (no two tracks should have identical RMS)
        val distinctRmsCount = rmsValues.values.map { (it / 50.0).roundToInt() }.distinct().size
        assertTrue(distinctRmsCount >= 10, "Tracks must have distinct acoustic dynamics and energy")
    }

    @Test
    fun testCompletionChimeDecayAndAmplitude() {
        val chime = AcousticSynthesizer.generateCompletionChime(sampleRate = 44100)
        assertTrue(chime.isNotEmpty())

        // Check that chime decays over time
        val headRms = calculateRms(chime.sliceArray(0 until 4410)) // First 100ms
        val tailRms = calculateRms(chime.sliceArray(chime.size - 4410 until chime.size)) // Last 100ms

        assertTrue(headRms > tailRms * 3.0, "Chime must decay naturally over its duration")
        assertTrue(tailRms < 4000.0, "Chime tail must be softly decayed")
    }

    @Test
    fun testMechanicalAnalogClockAcousticCharacteristics() {
        val sampleRate = 44100
        val duration = 10.0 // 10 seconds at 60 BPM = 10 alternating ticks/tocks
        val buffer = AcousticSynthesizer.generatePcmBuffer(AmbientTrack.CLOCK, sampleRate, duration)
        assertEquals((sampleRate * duration).toInt(), buffer.size)

        // 1. Pop-Free Circular Boundary: loop delta must be 0 or imperceptible (< 50)
        val loopDelta = abs(buffer.first().toInt() - buffer.last().toInt())
        assertEquals(0, loopDelta, "Mechanical clock loop boundary must be pop-free (delta = 0)")
        assertEquals(0, buffer.first().toInt(), "Loop boundary head must be 0")
        assertEquals(0, buffer.last().toInt(), "Loop boundary tail must be 0")

        // 2. 60 BPM Cadence: verify exactly 10 pulses, alternating tick vs tock
        var tickCount = 0
        val zeroCrossingCounts = mutableListOf<Int>()
        val peakAmplitudes = mutableListOf<Int>()

        for (sec in 0 until 10) {
            val secStart = sec * sampleRate
            val strikeWindow = buffer.sliceArray((secStart + 0.15 * sampleRate).toInt() until (secStart + 0.22 * sampleRate).toInt())
            val quietWindow = buffer.sliceArray((secStart + 0.30 * sampleRate).toInt() until (secStart + 0.90 * sampleRate).toInt())

            // Quiet window between ticks must be completely silent (no hiss, no static, no robotic buzz)
            val quietMax = quietWindow.maxOfOrNull { abs(it.toInt()) } ?: 0
            assertEquals(0, quietMax, "Inter-tick interval at second $sec must be dead quiet")

            // Strike window must contain mechanical impact energy
            val strikeRms = calculateRms(strikeWindow)
            assertTrue(strikeRms > 1500.0, "Strike window at second $sec must have clear mechanical presence")

            val strikeMax = strikeWindow.maxOfOrNull { abs(it.toInt()) } ?: 0
            peakAmplitudes.add(strikeMax)
            assertTrue(strikeMax in 12000..32767, "Peak amplitude at second $sec must have healthy headroom")

            // Count zero crossings in strike window to measure spectral timbre
            var zc = 0
            for (i in 1 until strikeWindow.size) {
                if ((strikeWindow[i - 1] >= 0 && strikeWindow[i] < 0) || (strikeWindow[i - 1] < 0 && strikeWindow[i] >= 0)) {
                    zc++
                }
            }
            zeroCrossingCounts.add(zc)
            tickCount++
        }

        assertEquals(10, tickCount, "Must have exactly 10 ticks across 10 seconds (60 BPM)")

        // 3. Alternating Rhythm & Timbre: Tick (even seconds) vs Tock (odd seconds)
        // Even seconds (Tick) have higher resonant frequencies (3450/4980 Hz) -> higher zero crossing count
        // Odd seconds (Tock) have lower resonant frequencies (2850/4150 Hz) -> lower zero crossing count
        for (sec in 0 until 9) {
            val currentZc = zeroCrossingCounts[sec]
            val nextZc = zeroCrossingCounts[sec + 1]
            if (sec % 2 == 0) {
                // Current is Tick, next is Tock
                assertTrue(
                    currentZc > nextZc,
                    "Tick at sec $sec (zc=$currentZc) must have higher frequency content than Tock at sec ${sec + 1} (zc=$nextZc)"
                )
            } else {
                // Current is Tock, next is Tick
                assertTrue(
                    nextZc > currentZc,
                    "Tick at sec ${sec + 1} (zc=$nextZc) must have higher frequency content than Tock at sec $sec (zc=$currentZc)"
                )
            }
        }
    }

    private fun calculateRms(samples: ShortArray): Double {
        var sum = 0.0
        for (s in samples) {
            sum += (s.toDouble() * s.toDouble())
        }
        return sqrt(sum / samples.size)
    }

    @Test
    fun testDesktopBundledClasspathAudioResourcesAndFallbacks() {
        val player = PlatformAudioPlayer()
        try {
            val chimeStream = player.openBundledAudioStream("completion_chime.wav")
            assertNotNull(chimeStream, "completion_chime.wav must load from classpath assets/")
            chimeStream.use { stream ->
                assertTrue(stream.frameLength > 0L, "completion_chime.wav must have positive frame length")
                assertTrue(stream.format.sampleRate > 0f)
            }

            val rainStream = player.openBundledAudioStream("ambient_rain.wav")
            assertNotNull(rainStream, "ambient_rain.wav must resolve via bundled classpath assets/ambient_rain_loop.wav")
            rainStream.use { stream ->
                assertTrue(stream.frameLength > 0L, "ambient_rain_loop.wav must have positive frame length")
            }

            assertNull(player.openBundledAudioStream("ambient_clock.wav"), "Clock uses procedural PCM synthesis")

            // Exercise live playback and synthetic fallbacks cleanly without crashing
            player.playAmbient(AmbientTrack.CLOCK)
            player.playAmbient(AmbientTrack.STORM)
            player.playAmbient(AmbientTrack.RAIN)
            player.playCompletionChime()
            player.stopAmbient()
        } finally {
            player.release()
        }
    }
}
