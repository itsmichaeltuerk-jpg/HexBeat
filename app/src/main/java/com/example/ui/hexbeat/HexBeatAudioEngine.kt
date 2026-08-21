package com.example.ui.hexbeat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class HexBeatAudioEngine {
    private val TAG = "HexBeatAudioEngine"
    private val SAMPLE_RATE = 44100
    private val BUFFER_SIZE = 512

    private var audioTrack: AudioTrack? = null
    @Volatile
    private var isRunning = false
    private var audioThread: Thread? = null

    // Pre-rendered drum sound buffers for 4 tracks [0: Kick, 1: Snare, 2: HiHat, 3: Perc]
    @Volatile
    private var activeKitBuffers = Array(4) { FloatArray(0) }

    @Volatile
    var currentKit: KitType = KitType.VINTAGE_808
        set(value) {
            field = value
            renderKitBuffers(value)
        }

    private class Voice {
        @Volatile
        var active: Boolean = false
        var trackIdx: Int = 0
        var samplePos: Float = 0f
        var speed: Float = 1f
        var vel: Float = 1f
    }

    private val voicePool = Array(16) { Voice() }

    init {
        renderKitBuffers(currentKit)
    }

    @Synchronized
    fun start() {
        if (isRunning) return
        isRunning = true

        val minBufferSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val actualBufferSize = maxOf(BUFFER_SIZE * 4, minBufferSize)

        audioTrack = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(actualBufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                actualBufferSize,
                AudioTrack.MODE_STREAM
            )
        }

        try {
            audioTrack?.play()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start AudioTrack", e)
        }

        audioThread = Thread {
            val buffer = ShortArray(BUFFER_SIZE)
            while (isRunning) {
                generateSamples(buffer)
                audioTrack?.write(buffer, 0, BUFFER_SIZE)
            }
        }.apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    @Synchronized
    fun stop() {
        isRunning = false
        audioThread?.interrupt()
        try {
            audioThread?.join(300)
        } catch (_: Exception) {}
        audioThread = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop AudioTrack", e)
        }
        audioTrack = null
        for (v in voicePool) v.active = false
    }

    fun triggerTrack(trackIdx: Int, edit: MicroEditData) {
        if (trackIdx !in 0..3) return
        val pitch = 2.0f.pow(edit.pitch / 12.0f)
        val vel = edit.vel.coerceIn(0.1f, 1.0f)

        // Find inactive voice or voice with highest samplePos
        var voice: Voice? = null
        for (v in voicePool) {
            if (!v.active) {
                voice = v
                break
            }
        }
        if (voice == null) {
            voice = voicePool.maxByOrNull { it.samplePos }
        }
        if (voice == null) return

        voice.trackIdx = trackIdx
        voice.samplePos = 0f
        voice.speed = pitch
        voice.vel = vel
        voice.active = true
    }

    private fun generateSamples(buffer: ShortArray) {
        val currentBuffers = activeKitBuffers
        for (i in 0 until BUFFER_SIZE) {
            var sum = 0.0f
            var hasActive = false

            for (vIdx in 0 until 16) {
                val voice = voicePool[vIdx]
                if (!voice.active) continue

                val pcm = currentBuffers.getOrNull(voice.trackIdx) ?: continue
                val pSize = pcm.size
                val pos = voice.samplePos
                val idx = pos.toInt()

                if (idx < pSize - 1) {
                    hasActive = true
                    val frac = pos - idx
                    val sample = pcm[idx] * (1.0f - frac) + pcm[idx + 1] * frac
                    sum += sample * voice.vel
                    voice.samplePos = pos + voice.speed
                } else {
                    voice.active = false
                }
            }

            if (hasActive) {
                // Smooth soft knee saturation / limiter
                val output = if (sum > 0.75f) 0.75f + (sum - 0.75f) * 0.15f
                else if (sum < -0.75f) -0.75f + (sum + 0.75f) * 0.15f
                else sum

                val pcmOutput = (output * 32000.0f).coerceIn(-32768.0f, 32767.0f)
                buffer[i] = pcmOutput.toInt().toShort()
            } else {
                buffer[i] = 0
            }
        }
    }

    /**
     * Synthesize studio-grade PCM buffers for the 4 tracks of the selected KitType.
     * Replaces activeKitBuffers atomically for zero-glitch kit changing during live playback.
     */
    private fun renderKitBuffers(kit: KitType) {
        val rand = Random(42)
        val newBuffers = arrayOf(
            renderKick(kit),
            renderSnare(kit, rand),
            renderHiHat(kit, rand),
            renderPerc(kit, rand)
        )
        activeKitBuffers = newBuffers
    }

    companion object {
        fun renderKitBuffersStatic(kit: KitType): Array<FloatArray> {
            val rand = Random(42)
            return arrayOf(
                renderKick(kit),
                renderSnare(kit, rand),
                renderHiHat(kit, rand),
                renderPerc(kit, rand)
            )
        }

        private fun renderKick(kit: KitType): FloatArray {
            val sampleRate = 44100
            val (startFreq, endFreq, decaySec) = when (kit) {
                KitType.VINTAGE_808 -> Triple(150f, 38f, 0.45f)
                KitType.VINTAGE_909 -> Triple(320f, 50f, 0.28f)
                KitType.ACOUSTIC_ROCK -> Triple(120f, 48f, 0.18f)
                KitType.SYNTHWAVE -> Triple(200f, 42f, 0.32f)
                KitType.INDUSTRIAL -> Triple(260f, 55f, 0.25f)
            }

            val numSamples = (sampleRate * decaySec).toInt()
            val buffer = FloatArray(numSamples)
            var phase = 0.0

            val pitchTau = when (kit) {
                KitType.VINTAGE_909 -> 0.008
                KitType.INDUSTRIAL -> 0.012
                else -> 0.025
            }
            val ampTau = decaySec / 3.0

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate
                val curFreq = endFreq + (startFreq - endFreq) * exp(-t / pitchTau)

                phase += 2.0 * PI * curFreq / sampleRate

                val raw = when (kit) {
                    KitType.SYNTHWAVE -> {
                        // Sine + 25% sub-harmonic square wave
                        val sine = sin(phase)
                        val subSquare = if (sin(phase / 2.0) > 0) 0.25 else -0.25
                        sine * 0.8 + subSquare
                    }
                    KitType.INDUSTRIAL -> {
                        // Heavy wave-folded overdrive
                        val folded = sin(phase * 1.5) * 1.4
                        folded.coerceIn(-1.0, 1.0)
                    }
                    else -> sin(phase)
                }

                val attack = if (t < 0.004) {
                    when (kit) {
                        KitType.ACOUSTIC_ROCK -> (1.0 - t / 0.004) * 0.5 // Wooden click
                        KitType.VINTAGE_909 -> (1.0 - t / 0.004) * 0.4 // Punchy strike
                        else -> (1.0 - t / 0.004) * 0.2
                    }
                } else 0.0

                val env = exp(-t / ampTau) * (1.0 - exp(-t / 0.001))
                val signal = (raw + attack) * env

                val saturated = when (kit) {
                    KitType.VINTAGE_909 -> signal / (1.0 + 0.5 * abs(signal))
                    KitType.INDUSTRIAL -> signal / (1.0 + 0.8 * abs(signal))
                    else -> signal / (1.0 + 0.2 * abs(signal))
                }

                buffer[i] = (saturated * 0.9).toFloat()
            }
            return buffer
        }

        private fun renderSnare(kit: KitType, rand: Random): FloatArray {
            val sampleRate = 44100
            val decaySec = when (kit) {
                KitType.VINTAGE_808 -> 0.22f
                KitType.VINTAGE_909 -> 0.18f
                KitType.ACOUSTIC_ROCK -> 0.26f
                KitType.SYNTHWAVE -> 0.22f // Gated cutoff at 0.19s
                KitType.INDUSTRIAL -> 0.20f
            }

            val numSamples = (sampleRate * decaySec).toInt()
            val buffer = FloatArray(numSamples)

            var phase1 = 0.0
            var phase2 = 0.0
            var hpPrevIn = 0.0
            var hpPrevOut = 0.0

            val hpAlpha = when (kit) {
                KitType.VINTAGE_909 -> 0.82
                KitType.INDUSTRIAL -> 0.88
                else -> 0.68
            }

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate

                val (bodyFreq1, bodyFreq2) = when (kit) {
                    KitType.VINTAGE_808 -> Pair(180.0, 330.0)
                    KitType.VINTAGE_909 -> Pair(220.0, 350.0)
                    KitType.ACOUSTIC_ROCK -> Pair(200.0, 380.0)
                    KitType.SYNTHWAVE -> Pair(190.0, 100.0) // Pitch sweep
                    KitType.INDUSTRIAL -> Pair(240.0, 818.0) // FM metallic
                }

                phase1 += 2.0 * PI * bodyFreq1 / sampleRate
                phase2 += 2.0 * PI * bodyFreq2 / sampleRate

                val body = when (kit) {
                    KitType.INDUSTRIAL -> {
                        // FM Metallic Snare
                        val fmMod = sin(phase2) * 2.5
                        sin(phase1 + fmMod)
                    }
                    KitType.SYNTHWAVE -> {
                        val curFreq = 100.0 + (190.0 - 100.0) * exp(-t / 0.03)
                        sin(2.0 * PI * curFreq * t)
                    }
                    else -> sin(phase1) * 0.6 + sin(phase2) * 0.3
                }

                val bodyEnv = exp(-t / (if (kit == KitType.VINTAGE_909) 0.04 else 0.07))

                val rawNoise = rand.nextDouble() * 2.0 - 1.0
                val filteredNoise = hpAlpha * (hpPrevOut + rawNoise - hpPrevIn)
                hpPrevIn = rawNoise
                hpPrevOut = filteredNoise

                val noiseEnv = if (kit == KitType.SYNTHWAVE) {
                    // 80s Gated Reverb Cutoff!
                    if (t > 0.19) 0.0 else exp(-t / 0.5) // Constant thick reverb block until hard gate at 0.19s
                } else {
                    exp(-t / (decaySec / 2.0))
                }

                val envSmooth = (1.0 - exp(-t / 0.0008))
                val mix = when (kit) {
                    KitType.SYNTHWAVE -> (body * bodyEnv * 0.3 + filteredNoise * noiseEnv * 0.8) * envSmooth
                    KitType.INDUSTRIAL -> {
                        // Quantized / bit-crushed noise
                        val crushedNoise = (filteredNoise * 6.0).toInt() / 6.0
                        (body * bodyEnv * 0.4 + crushedNoise * noiseEnv * 0.6) * envSmooth
                    }
                    KitType.ACOUSTIC_ROCK -> (body * bodyEnv * 0.5 + filteredNoise * noiseEnv * 0.5) * envSmooth
                    else -> (body * bodyEnv * 0.4 + filteredNoise * noiseEnv * 0.6) * envSmooth
                }

                buffer[i] = (mix * 0.85).coerceIn(-1.0, 1.0).toFloat()
            }
            return buffer
        }

        private fun renderHiHat(kit: KitType, rand: Random): FloatArray {
            val sampleRate = 44100
            val decaySec = when (kit) {
                KitType.VINTAGE_808 -> 0.07f
                KitType.VINTAGE_909 -> 0.10f
                KitType.ACOUSTIC_ROCK -> 0.12f
                KitType.SYNTHWAVE -> 0.09f
                KitType.INDUSTRIAL -> 0.08f
            }

            val numSamples = (sampleRate * decaySec).toInt()
            val buffer = FloatArray(numSamples)

            val freqs = doubleArrayOf(263.0, 400.0, 421.0, 474.0, 587.0, 845.0)
            val phases = DoubleArray(6)

            var hpPrevIn = 0.0
            var hpPrevOut = 0.0
            val hpAlpha = when (kit) {
                KitType.VINTAGE_909 -> 0.92
                KitType.ACOUSTIC_ROCK -> 0.85
                KitType.INDUSTRIAL -> 0.90
                else -> 0.88
            }

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate

                val rawSignal = when (kit) {
                    KitType.VINTAGE_808 -> {
                        var metallic = 0.0
                        for (fIdx in freqs.indices) {
                            phases[fIdx] += 2.0 * PI * freqs[fIdx] / sampleRate
                            metallic += if (sin(phases[fIdx]) > 0) 0.16 else -0.16
                        }
                        metallic * 0.7 + (rand.nextDouble() * 2.0 - 1.0) * 0.3
                    }
                    KitType.SYNTHWAVE -> {
                        // Pulse wave + noise modulation
                        val pulse = if (sin(2.0 * PI * 6200.0 * t) > 0) 0.3 else -0.3
                        pulse * 0.5 + (rand.nextDouble() * 2.0 - 1.0) * 0.5
                    }
                    KitType.INDUSTRIAL -> {
                        // Ring modulated noise
                        val ring = sin(2.0 * PI * 1200.0 * t)
                        val noise = rand.nextDouble() * 2.0 - 1.0
                        ring * noise
                    }
                    else -> rand.nextDouble() * 2.0 - 1.0
                }

                // High pass filter
                val filtered = hpAlpha * (hpPrevOut + rawSignal - hpPrevIn)
                hpPrevIn = rawSignal
                hpPrevOut = filtered

                val env = exp(-t / (decaySec / 3.0)) * (1.0 - exp(-t / 0.0005))
                buffer[i] = (filtered * env * 0.7).coerceIn(-1.0, 1.0).toFloat()
            }
            return buffer
        }

        private fun renderPerc(kit: KitType, rand: Random): FloatArray {
            val sampleRate = 44100
            val decaySec = when (kit) {
                KitType.VINTAGE_808 -> 0.15f // TR-808 Cowbell
                KitType.VINTAGE_909 -> 0.22f // Low Tom
                KitType.ACOUSTIC_ROCK -> 0.20f // Rack Tom
                KitType.SYNTHWAVE -> 0.25f // 80s Laser Tom Sweep
                KitType.INDUSTRIAL -> 0.30f // Metallic Anvil / Pipe
            }

            val numSamples = (sampleRate * decaySec).toInt()
            val buffer = FloatArray(numSamples)

            var phase1 = 0.0
            var phase2 = 0.0

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate

                val signal = when (kit) {
                    KitType.VINTAGE_808 -> {
                        // TR-808 Dual Square Wave Cowbell (540Hz + 800Hz)
                        phase1 += 2.0 * PI * 540.0 / sampleRate
                        phase2 += 2.0 * PI * 800.0 / sampleRate
                        val sq1 = if (sin(phase1) > 0) 0.4 else -0.4
                        val sq2 = if (sin(phase2) > 0) 0.4 else -0.4
                        val env = exp(-t / 0.05) * (1.0 - exp(-t / 0.0005))
                        (sq1 + sq2) * env
                    }
                    KitType.SYNTHWAVE -> {
                        // 80s Electro Laser Tom Sweep (1400Hz -> 180Hz)
                        val curFreq = 180.0 + (1400.0 - 180.0) * exp(-t / 0.03)
                        phase1 += 2.0 * PI * curFreq / sampleRate
                        val env = exp(-t / 0.08) * (1.0 - exp(-t / 0.0008))
                        sin(phase1) * env
                    }
                    KitType.INDUSTRIAL -> {
                        // Industrial Pipe / Anvil FM Ring (880Hz + 1240Hz FM)
                        phase1 += 2.0 * PI * 880.0 / sampleRate
                        phase2 += 2.0 * PI * 1240.0 / sampleRate
                        val fm = sin(phase1 + sin(phase2) * 2.0)
                        val env = exp(-t / 0.10) * (1.0 - exp(-t / 0.0005))
                        fm * env
                    }
                    KitType.VINTAGE_909 -> {
                        // Low Floor Tom (240Hz -> 85Hz)
                        val curFreq = 85.0 + (240.0 - 85.0) * exp(-t / 0.025)
                        phase1 += 2.0 * PI * curFreq / sampleRate
                        val env = exp(-t / 0.07) * (1.0 - exp(-t / 0.0008))
                        val click = if (t < 0.003) (1.0 - t / 0.003) * 0.3 else 0.0
                        (sin(phase1) + click) * env
                    }
                    else -> {
                        // Acoustic Rack Tom (360Hz -> 180Hz)
                        val curFreq = 180.0 + (360.0 - 180.0) * exp(-t / 0.02)
                        phase1 += 2.0 * PI * curFreq / sampleRate
                        val env = exp(-t / 0.06) * (1.0 - exp(-t / 0.0008))
                        val click = if (t < 0.004) (1.0 - t / 0.004) * 0.4 else 0.0
                        (sin(phase1) + click) * env
                    }
                }

                buffer[i] = (signal * 0.8).coerceIn(-1.0, 1.0).toFloat()
            }
            return buffer
        }
    }
}
