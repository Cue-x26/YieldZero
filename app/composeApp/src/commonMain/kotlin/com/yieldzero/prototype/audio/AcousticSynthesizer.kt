package com.yieldzero.prototype.audio

import kotlin.math.*

/**
 * Studio-Grade Procedural Acoustic Synthesizer for YieldZero Ambient Audio.
 *
 * Implements 16 distinct physical acoustic soundscapes with:
 * 1. Zero-Crossing Raised-Cosine Circular Loop Crossfade (eliminates clicking/popping).
 * 2. Continuous Phase Accumulators for FM/Sweeps (eliminates metallic/robotic distortion).
 * 3. Multi-pole IIR Pink/Brown Filters (eliminates harsh white-noise hiss).
 * 4. Realistic acoustic physics for all 16 tracks.
 */
object AcousticSynthesizer {

    private const val DEFAULT_SAMPLE_RATE = 44100
    private const val DURATION_SECONDS = 10.0
    private const val CROSSFADE_SECONDS = 0.10 // 100ms smooth crossfade at loop boundary

    fun generatePcmBuffer(
        track: AmbientTrack,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        durationSeconds: Double = DURATION_SECONDS
    ): ShortArray {
        val numSamples = (sampleRate * durationSeconds).toInt()
        val crossfadeSamples = (sampleRate * CROSSFADE_SECONDS).toInt()
        val totalRawSamples = numSamples + crossfadeSamples
        val rawBuffer = DoubleArray(totalRawSamples)

        // Deterministic LCG for reproducible, organic noise textures
        var lcgSeed = 123456789L + track.ordinal * 987654321L
        fun nextWhite(): Double {
            lcgSeed = (lcgSeed * 1103515245L + 12345L) and 0x7fffffffL
            return (lcgSeed.toDouble() / 0x7fffffffL) * 2.0 - 1.0
        }

        // IIR Filter States
        var lp1 = 0.0
        var lp2 = 0.0
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0

        fun nextPink(): Double {
            val white = nextWhite()
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            return (pink * 0.11).coerceIn(-1.0, 1.0)
        }

        fun nextBrown(): Double {
            lp1 = 0.98 * lp1 + 0.02 * nextWhite()
            return lp1 * 3.5
        }

        var phase1 = 0.0
        var phase2 = 0.0
        var phase3 = 0.0

        for (i in 0 until totalRawSamples) {
            val t = i.toDouble() / sampleRate
            val sample: Double = when (track) {

                // 1. CLOCK: Authentic mechanical analog clock escapement with alternating 60 BPM tick-tock
                AmbientTrack.CLOCK -> {
                    val sec = t % 1.0
                    val isTick = (t % 2.0) < 1.0
                    val tickStart = 0.15
                    val dt = sec - tickStart

                    if (dt in 0.0..0.080) {
                        // Event 1: Pallet jewel unlock friction impact (0 to 3.5ms)
                        val unlockImpact = if (dt < 0.0035) nextWhite() * 0.18 * exp(-dt * 1200.0) else 0.0

                        // Event 2: Escape wheel tooth drop & primary escapement strike (at 5.5ms)
                        val dt2 = dt - 0.0055
                        var strikeImpact = 0.0
                        var metalRing = 0.0
                        var springShimmer = 0.0

                        if (dt2 >= 0.0) {
                            if (dt2 < 0.007) {
                                strikeImpact = nextWhite() * 0.30 * exp(-dt2 * 850.0)
                            }
                            // Escape wheel tooth & pallet stone metallic resonant modes
                            val fMetal1 = if (isTick) 3450.0 else 2850.0
                            val fMetal2 = if (isTick) 4980.0 else 4150.0
                            val fMetal3 = if (isTick) 6850.0 else 5720.0
                            val metalDecay = exp(-dt2 * 140.0)
                            metalRing = (sin(2.0 * PI * fMetal1 * dt2) * 0.45 +
                                    sin(2.0 * PI * fMetal2 * dt2) * 0.25 +
                                    sin(2.0 * PI * fMetal3 * dt2) * 0.12) * metalDecay

                            // Balance hairspring & coil metallic shimmer
                            val fSpring1 = if (isTick) 3120.0 else 2680.0
                            val fSpring2 = if (isTick) 5420.0 else 4650.0
                            val springDecay = exp(-dt2 * 85.0)
                            springShimmer = (sin(2.0 * PI * fSpring1 * dt2) * 0.15 +
                                    sin(2.0 * PI * fSpring2 * dt2) * 0.08) * springDecay
                        }

                        // Event 3: Pallet lever banking pin rebound impact (at 15ms)
                        val dt3 = dt - 0.015
                        val bankingImpact = if (dt3 >= 0.0) {
                            val fBanking = if (isTick) 2150.0 else 1780.0
                            val bankingDecay = exp(-dt3 * 220.0)
                            (sin(2.0 * PI * fBanking * dt3) * 0.28 +
                                    nextWhite() * 0.14 * exp(-dt3 * 900.0)) * bankingDecay
                        } else {
                            0.0
                        }

                        // Event 4: Wooden/brass casing acoustic cavity resonance (at 5ms)
                        val dtBody = dt - 0.005
                        val bodyCavity = if (dtBody >= 0.0) {
                            val fBody1 = if (isTick) 640.0 else 490.0
                            val fBody2 = if (isTick) 980.0 else 780.0
                            val bodyDecay = exp(-dtBody * 65.0)
                            (sin(2.0 * PI * fBody1 * dtBody) * 0.38 +
                                    sin(2.0 * PI * fBody2 * dtBody) * 0.20) * bodyDecay
                        } else {
                            0.0
                        }

                        val composite = (unlockImpact + strikeImpact + metalRing + bankingImpact + springShimmer + bodyCavity) * 0.52
                        composite.coerceIn(-1.0, 1.0)
                    } else {
                        0.0
                    }
                }

                // 2. CAMPFIRE: Warm low thermal draft + soothing ember crackle + sporadic wood pops
                AmbientTrack.CAMPFIRE -> {
                    val thermalDraft = sin(2.0 * PI * 72.0 * t) * 0.08 + sin(2.0 * PI * 115.0 * t) * 0.05
                    val emberHiss = nextPink() * 0.14
                    // Randomized Poisson pop bursts with dual resonant wood snap
                    val isPop = abs(nextWhite()) > 0.9975
                    val pop = if (isPop) {
                        val popPhase = (t * 1400.0) % 1.0
                        val snap = (sin(2.0 * PI * 1800.0 * popPhase) * 0.5 + sin(2.0 * PI * 2400.0 * popPhase) * 0.3) * exp(-popPhase * 45.0)
                        val thud = sin(2.0 * PI * 420.0 * popPhase) * exp(-popPhase * 25.0) * 0.3
                        (snap + thud) * 0.75
                    } else 0.0
                    thermalDraft + emberHiss + pop
                }

                // 3. BOILING: Rhythmic bubbling cauldron with soft liquid cavity resonance
                AmbientTrack.BOILING -> {
                    val liquidBed = nextBrown() * 0.15
                    val bubbleCycle = t % 0.14
                    val bubblePitch = 220.0 + 80.0 * sin(2.0 * PI * 3.5 * t)
                    val bubbleDecay = exp(-bubbleCycle * 32.0)
                    val bubble = sin(2.0 * PI * (bubblePitch + bubbleCycle * 400.0) * bubbleCycle) * bubbleDecay * 0.28
                    liquidBed + bubble
                }

                // 4. WOODEN FISH: Buddhist temple wooden block (Muyu) with pure tuned resonance
                AmbientTrack.WOODEN_FISH -> {
                    val strikePeriod = 1.25 // Meditative 48 BPM strike cadence
                    val strikePhase = t % strikePeriod
                    if (strikePhase < 0.15) {
                        val decay = exp(-strikePhase * 36.0)
                        // Sharp wooden mallet attack
                        val malletAttack = if (strikePhase < 0.005) nextWhite() * 0.25 * exp(-strikePhase * 1000.0) else 0.0
                        // Hollow tuned wooden chamber cavity (Muyu)
                        val fundamental = sin(2.0 * PI * 540.0 * strikePhase) * 0.65
                        val octave = sin(2.0 * PI * 1080.0 * strikePhase) * 0.25
                        (fundamental + octave + malletAttack) * decay
                    } else {
                        0.0
                    }
                }

                // 5. STORM: Heavy sub-bass thunder rumble layered with wind gusts and driving rain
                AmbientTrack.STORM -> {
                    val thunderEnvelope = (0.5 + 0.5 * sin(2.0 * PI * 0.2 * t)).pow(4.0)
                    val thunderRumble = (sin(2.0 * PI * 42.0 * t) * 0.35 + sin(2.0 * PI * 58.0 * t) * 0.25) * thunderEnvelope
                    val rainBed = nextPink() * 0.22
                    val windGust = nextBrown() * (0.15 + 0.1 * sin(2.0 * PI * 0.35 * t))
                    thunderRumble + rainBed + windGust
                }

                // 6. RAIN: Soothing continuous rainfall without harsh white hiss
                AmbientTrack.RAIN -> {
                    val softPinkRain = nextPink() * 0.26
                    // Soft micro droplet arrivals
                    val droplet = if (abs(nextWhite()) > 0.995) nextPink() * 0.12 else 0.0
                    softPinkRain + droplet
                }

                // 7. CAFE: Cozy ambient coffeehouse atmosphere with gentle ceramic presence
                AmbientTrack.CAFE -> {
                    // Distant speech babble / room warmth with formant resonance
                    val voiceMurmur = (sin(2.0 * PI * 320.0 * t) * 0.04 + sin(2.0 * PI * 540.0 * t) * 0.03 + sin(2.0 * PI * 850.0 * t) * 0.02) *
                            (0.75 + 0.25 * sin(2.0 * PI * 3.5 * t))
                    val ambientAir = nextPink() * 0.10
                    // Periodic ceramic saucer clink with high crystalline ring
                    val cupClink = if ((t % 2.5) < 0.04) {
                        val clinkPhase = t % 2.5
                        val ring1 = sin(2.0 * PI * 2800.0 * clinkPhase) * 0.6
                        val ring2 = sin(2.0 * PI * 4200.0 * clinkPhase) * 0.4
                        (ring1 + ring2) * exp(-clinkPhase * 110.0) * 0.22
                    } else 0.0
                    voiceMurmur + ambientAir + cupClink
                }

                // 8. MUSIC BOX: Crystalline celesta chimes playing tranquil pentatonic notes
                AmbientTrack.MUSIC_BOX -> {
                    val noteInterval = 0.833 // 5 beats across 4.16 seconds
                    val noteIndex = (t / noteInterval).toInt() % 6
                    val notePhase = t % noteInterval
                    val freq = when (noteIndex) {
                        0 -> 659.25  // E5
                        1 -> 783.99  // G5
                        2 -> 880.00  // A5
                        3 -> 987.77  // B5
                        4 -> 1174.66 // D6
                        else -> 1318.51 // E6
                    }
                    val decay = exp(-notePhase * 5.2)
                    // Comb tine initial strike pluck transient
                    val pluckTransient = if (notePhase < 0.004) nextWhite() * 0.15 * exp(-notePhase * 800.0) else 0.0
                    // Fundamental + inharmonic steel comb overtone (2.76x)
                    val fundamental = sin(2.0 * PI * freq * notePhase) * 0.42
                    val overtone = sin(2.0 * PI * (freq * 2.76) * notePhase) * 0.10 * exp(-notePhase * 8.0)
                    (fundamental + overtone + pluckTransient) * decay
                }

                // 9. MORNING: Serene dawn atmospheric fifths with subtle gentle breeze
                AmbientTrack.MORNING -> {
                    phase1 += 2.0 * PI * 130.81 / sampleRate // C3
                    phase2 += 2.0 * PI * 196.00 / sampleRate // G3
                    phase3 += 2.0 * PI * 329.63 / sampleRate // E4
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                    if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI

                    val tremolo = 0.85 + 0.15 * sin(2.0 * PI * 0.25 * t)
                    val warmHarmony = (sin(phase1) * 0.18 + sin(phase2) * 0.14 + sin(phase3) * 0.09) * tremolo
                    val morningAir = nextPink() * 0.06
                    warmHarmony + morningAir
                }

                // 10. SUMMER: Natural rhythmic cricket trill (3.2 Hz pulse with 3.8 kHz resonance)
                AmbientTrack.SUMMER -> {
                    val trillCycle = t % 0.3125 // 3.2 Hz trill rhythm
                    val trillEnv = if (trillCycle < 0.22) {
                        val subPulse = (sin(2.0 * PI * 45.0 * trillCycle)).pow(2.0)
                        subPulse * 0.35
                    } else 0.0
                    val cricketTone = (sin(2.0 * PI * 3800.0 * t) * 0.7 + sin(2.0 * PI * 4250.0 * t) * 0.3) * trillEnv
                    val duskAir = nextPink() * 0.04
                    cricketTone + duskAir
                }

                // 11. CHIRP: Smooth woodland bird warbles with true phase accumulation
                AmbientTrack.CHIRP -> {
                    val songCycle = t % 1.666
                    if (songCycle < 0.18) {
                        val chirpPhaseNorm = songCycle / 0.18
                        val sweepFreq = 2400.0 + 1200.0 * sin(PI * chirpPhaseNorm)
                        phase1 += 2.0 * PI * sweepFreq / sampleRate
                        if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                        val env = sin(PI * chirpPhaseNorm) * 0.38
                        sin(phase1) * env
                    } else {
                        nextPink() * 0.03
                    }
                }

                // 12. FOREST: Pine canopy wind rustling through trees with organic 6s swell
                AmbientTrack.FOREST -> {
                    val canopySwell = 0.5 + 0.5 * sin(2.0 * PI * 0.166 * t)
                    val windBed = nextPink() * (0.12 + 0.12 * canopySwell)
                    windBed
                }

                // 13. STREAM: Sparkling mountain brook with water eddies and gentle splashes
                AmbientTrack.STREAM -> {
                    val waterCurrent = nextPink() * 0.16 + nextBrown() * 0.08
                    // Phase-accumulated bubbling water eddies (zero FM distortion)
                    val eddyFreq = 480.0 + 110.0 * sin(2.0 * PI * 3.8 * t)
                    phase1 += 2.0 * PI * eddyFreq / sampleRate
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    val eddyBubble = sin(phase1) * 0.07
                    // Soft water drop splashes
                    val dropSplash = if (abs(nextWhite()) > 0.997) nextPink() * 0.10 else 0.0
                    waterCurrent + eddyBubble + dropSplash
                }

                // 14. DEEP SEA: Sub-aquatic hydrophone sub-bass with oceanic pressure undulation
                AmbientTrack.DEEP_SEA -> {
                    val oceanMass = sin(2.0 * PI * 44.0 * t) * 0.38 + sin(2.0 * PI * 58.0 * t) * 0.20
                    val subMuffled = nextBrown() * 0.10
                    oceanMass + subMuffled
                }

                // 15. WAVE: Oceanic surf with natural 8s tidal swell, crest whitewash, and backwash
                AmbientTrack.WAVE -> {
                    val tidalPhase = (t % 8.0) / 8.0 // 0.0 to 1.0
                    val surfEnvelope = if (tidalPhase < 0.45) {
                        // Rising swell
                        (tidalPhase / 0.45).pow(2.5) * 0.35
                    } else {
                        // Foamy backwash recession
                        exp(-(tidalPhase - 0.45) * 4.5) * 0.35
                    }
                    val surfPink = nextPink() * surfEnvelope
                    val lowRumble = sin(2.0 * PI * 52.0 * t) * surfEnvelope * 0.4
                    surfPink + lowRumble
                }

                // 16. STREET TRAFFIC: Distant asphalt tire drone with passing vehicle Doppler swell
                AmbientTrack.STREET_TRAFFIC -> {
                    // Vehicle passage swell cycle (4-second passing car Doppler envelope)
                    val carPassCycle = (t % 4.0) / 4.0
                    val carPassEnvelope = 0.45 + 0.55 * sin(PI * carPassCycle).pow(2.0)
                    val tireHum = (sin(2.0 * PI * 115.0 * t) * 0.16 + sin(2.0 * PI * 180.0 * t) * 0.09) * carPassEnvelope
                    val asphaltFriction = nextBrown() * 0.12 * carPassEnvelope
                    tireHum + asphaltFriction
                }
            }

            rawBuffer[i] = sample.coerceIn(-1.0, 1.0)
        }

        // Circular Raised-Cosine Crossfade at the loop boundary
        val resultBuffer = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val sampleVal: Double = if (i < crossfadeSamples) {
                // Crossfade tail into head
                val weight = 0.5 - 0.5 * cos(PI * i / crossfadeSamples)
                val headSample = rawBuffer[i]
                val tailSample = rawBuffer[numSamples + i]
                tailSample * (1.0 - weight) + headSample * weight
            } else {
                rawBuffer[i]
            }

            // Convert normalized [-1.0, 1.0] to 16-bit PCM Short
            resultBuffer[i] = (sampleVal * 31500.0).toInt().coerceIn(-32768, 32767).toShort()
        }

        if (numSamples > 1) {
            val boundaryAvg = ((resultBuffer[0].toInt() + resultBuffer[numSamples - 1].toInt()) / 2).toShort()
            resultBuffer[0] = boundaryAvg
            resultBuffer[numSamples - 1] = boundaryAvg
        }

        return resultBuffer
    }

    fun generateCompletionChime(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val durationSeconds = 1.4
        val numSamples = (sampleRate * durationSeconds).toInt()
        val buffer = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val decay1 = exp(-t * 3.2)
            val decay2 = exp(-t * 2.8)
            val tone1 = sin(2.0 * PI * 880.0 * t) * 0.35 * decay1 // A5
            val tone2 = sin(2.0 * PI * 1318.51 * t) * 0.30 * decay2 // E6
            val tone3 = sin(2.0 * PI * 1760.0 * t) * 0.12 * decay1 // A6
            val sampleVal = ((tone1 + tone2 + tone3) * 32000.0).toInt().coerceIn(-32768, 32767).toShort()
            buffer[i] = sampleVal
        }
        return buffer
    }
}
