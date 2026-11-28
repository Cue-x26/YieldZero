package com.yieldzero.prototype.audio

/**
 * Ambient Audio Track Enum.
 *
 * The procedural synthesizer engine supports 16 physics-based models.
 * The production UI is reduced to exactly 3 options per Section 9:
 * 1. CLOCK ("Clock" - realistic mechanical escapement ticking)
 * 2. STORM ("Storm" - heavy sub-bass thunder rumble & driving rain)
 * 3. SOUND OFF (null - stops audio, clears selection, silence)
 */
enum class AmbientTrack(val id: String, val title: String, val fileName: String) {
    CLOCK("clock", "Clock", "ambient_clock.wav"),
    CAMPFIRE("campfire", "Campfire", "ambient_campfire.wav"),
    BOILING("boiling", "Boiling", "ambient_boiling.wav"),
    WOODEN_FISH("wooden_fish", "Wooden Fish", "ambient_wooden_fish.wav"),
    STORM("storm", "Storm", "ambient_storm.wav"),
    RAIN("rain", "Rain", "ambient_rain.wav"),
    CAFE("cafe", "Cafe", "ambient_cafe.wav"),
    MUSIC_BOX("music_box", "Music Box", "ambient_music_box.wav"),
    MORNING("morning", "Morning", "ambient_morning.wav"),
    SUMMER("summer", "Summer", "ambient_summer.wav"),
    CHIRP("chirp", "Chirp", "ambient_chirp.wav"),
    FOREST("forest", "Forest", "ambient_forest.wav"),
    STREAM("stream", "Stream", "ambient_stream.wav"),
    DEEP_SEA("deep_sea", "Deep Sea", "ambient_deep_sea.wav"),
    WAVE("wave", "Wave", "ambient_wave.wav"),
    STREET_TRAFFIC("street_traffic", "Street Traffic", "ambient_street_traffic.wav")
}
