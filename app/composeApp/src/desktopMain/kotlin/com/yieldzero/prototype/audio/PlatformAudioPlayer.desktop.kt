package com.yieldzero.prototype.audio

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import javax.sound.sampled.*

actual class PlatformAudioPlayer actual constructor() {
    private var ambientClip: Clip? = null
    private var chimeClip: Clip? = null
    private var activeTrack: AmbientTrack? = null

    actual fun playAmbient(track: AmbientTrack) {
        if (activeTrack == track && ambientClip?.isRunning == true) {
            return
        }
        stopAmbient()
        activeTrack = track

        try {
            val clip = loadClip(track.fileName) ?: createSyntheticAmbientClip(track)
            ambientClip = clip
            clip.loop(Clip.LOOP_CONTINUOUSLY)
            clip.start()
        } catch (e: Exception) {
            println("[PlatformAudioPlayer.desktop] Error playing ambient track: ${e.message}")
        }
    }

    actual fun stopAmbient() {
        ambientClip?.let {
            if (it.isRunning) it.stop()
            it.close()
        }
        ambientClip = null
        activeTrack = null
    }

    actual fun isAmbientPlaying(): Boolean {
        return ambientClip?.isRunning == true
    }

    actual fun currentTrack(): AmbientTrack? {
        return if (isAmbientPlaying()) activeTrack else null
    }

    actual fun playCompletionChime() {
        try {
            val clip = loadClip("completion_chime.wav") ?: createSyntheticChimeClip()
            chimeClip?.close()
            chimeClip = clip
            clip.start()
        } catch (e: Exception) {
            println("[PlatformAudioPlayer.desktop] Error playing chime: ${e.message}")
        }
    }

    actual fun release() {
        stopAmbient()
        chimeClip?.close()
        chimeClip = null
    }

    internal fun openBundledAudioStream(fileName: String): AudioInputStream? {
        val candidates = when (fileName) {
            "ambient_rain.wav" -> listOf("assets/ambient_rain.wav", "assets/ambient_rain_loop.wav")
            else -> listOf("assets/$fileName")
        }
        val classLoader = PlatformAudioPlayer::class.java.classLoader ?: return null

        for (resourcePath in candidates) {
            val rawStream = classLoader.getResourceAsStream(resourcePath) ?: continue
            try {
                return AudioSystem.getAudioInputStream(BufferedInputStream(rawStream))
            } catch (_: Exception) {
                try {
                    rawStream.close()
                } catch (_: Exception) {}
            }
        }
        return null
    }

    private fun loadClip(fileName: String): Clip? {
        val audioStream = openBundledAudioStream(fileName) ?: return null
        return try {
            audioStream.use { stream ->
                val clip = AudioSystem.getClip()
                clip.open(stream)
                clip
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun createSyntheticAmbientClip(track: AmbientTrack): Clip {
        val sampleRate = 44100f
        val shortBuffer = AcousticSynthesizer.generatePcmBuffer(track, sampleRate.toInt())
        val byteBuffer = ByteArray(shortBuffer.size * 2)

        for (i in shortBuffer.indices) {
            val sample = shortBuffer[i].toInt()
            byteBuffer[i * 2] = (sample and 0xFF).toByte()
            byteBuffer[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }

        val format = AudioFormat(sampleRate, 16, 1, true, false)
        val stream = AudioInputStream(ByteArrayInputStream(byteBuffer), format, shortBuffer.size.toLong())
        val clip = AudioSystem.getClip()
        clip.open(stream)
        return clip
    }

    private fun createSyntheticChimeClip(): Clip {
        val sampleRate = 44100f
        val shortBuffer = AcousticSynthesizer.generateCompletionChime(sampleRate.toInt())
        val byteBuffer = ByteArray(shortBuffer.size * 2)

        for (i in shortBuffer.indices) {
            val sample = shortBuffer[i].toInt()
            byteBuffer[i * 2] = (sample and 0xFF).toByte()
            byteBuffer[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }

        val format = AudioFormat(sampleRate, 16, 1, true, false)
        val stream = AudioInputStream(ByteArrayInputStream(byteBuffer), format, shortBuffer.size.toLong())
        val clip = AudioSystem.getClip()
        clip.open(stream)
        return clip
    }
}
