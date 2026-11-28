package com.yieldzero.prototype.audio

expect class PlatformAudioPlayer() {
    fun playAmbient(track: AmbientTrack)
    fun stopAmbient()
    fun isAmbientPlaying(): Boolean
    fun currentTrack(): AmbientTrack?
    fun playCompletionChime()
    fun release()
}

