package com.yieldzero.prototype.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread

actual class PlatformAudioPlayer actual constructor() {
    private var activeTrack: AmbientTrack? = null
    private var isPlayingAmbient: Boolean = false
    private var currentAudioTrack: AudioTrack? = null

    actual fun playAmbient(track: AmbientTrack) {
        if (activeTrack == track && isPlayingAmbient) {
            return
        }
        stopAmbient()
        activeTrack = track
        isPlayingAmbient = true

        thread(isDaemon = true, name = "AndroidAmbientAudioThread") {
            try {
                val sampleRate = 44100
                val buffer = AcousticSynthesizer.generatePcmBuffer(track, sampleRate)

                val minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferSize = maxOf(minBufferSize, buffer.size * 2)

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                currentAudioTrack = audioTrack
                audioTrack.play()

                // Continuous pop-free looping
                while (isPlayingAmbient && activeTrack == track) {
                    var written = 0
                    while (written < buffer.size && isPlayingAmbient && activeTrack == track) {
                        val res = audioTrack.write(buffer, written, buffer.size - written)
                        if (res > 0) {
                            written += res
                        } else {
                            break
                        }
                    }
                }

                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
            } catch (e: Exception) {
                println("[PlatformAudioPlayer.android] Audio error: ${e.message}")
            }
        }
    }

    actual fun stopAmbient() {
        isPlayingAmbient = false
        activeTrack = null
        currentAudioTrack?.let {
            try {
                it.stop()
                it.release()
            } catch (_: Exception) {}
        }
        currentAudioTrack = null
    }

    actual fun isAmbientPlaying(): Boolean {
        return isPlayingAmbient && activeTrack != null
    }

    actual fun currentTrack(): AmbientTrack? {
        return if (isAmbientPlaying()) activeTrack else null
    }

    actual fun playCompletionChime() {
        thread(isDaemon = true, name = "AndroidChimeThread") {
            try {
                val sampleRate = 44100
                val buffer = AcousticSynthesizer.generateCompletionChime(sampleRate)
                val minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBufferSize, buffer.size * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack.play()
                audioTrack.write(buffer, 0, buffer.size)
                Thread.sleep(1500)
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
            } catch (e: Exception) {
                println("[PlatformAudioPlayer.android] Chime error: ${e.message}")
            }
        }
    }

    actual fun release() {
        stopAmbient()
    }
}
