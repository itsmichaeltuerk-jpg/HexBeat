package com.example.synth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

object SynthEngine {
    private const val TAG = "SynthEngine"
    private const val SAMPLE_RATE = 44100
    private const val BUFFER_SIZE = 1024

    private var audioTrack: AudioTrack? = null
    private var isRunning = false
    private var synthThread: Thread? = null

    // Thread-safe list of active notes
    private val activeNotes = CopyOnWriteArrayList<ActiveNote>()

    enum class Voice {
        WARM_SINE,
        RHODES,
        AMBIENT_PAD,
        RETRO_8BIT
    }

    class ActiveNote(
        val frequency: Double,
        val durationSamples: Long,
        val voice: Voice,
        var sampleIndex: Long = 0,
        var isReleased: Boolean = false,
        var releaseStartIndex: Long = 0
    ) {
        // Envelope settings (expressed in samples)
        val attackSamples = (SAMPLE_RATE * 0.04).toLong()  // 40ms attack
        val decaySamples = (SAMPLE_RATE * 0.08).toLong()   // 80ms decay
        val sustainLevel = 0.65f
        val releaseSamples = (SAMPLE_RATE * 0.15).toLong()  // 150ms release

        fun getEnvelopeVolume(): Float {
            if (isReleased) {
                // We are in release phase
                val samplesInRelease = sampleIndex - releaseStartIndex
                if (samplesInRelease >= releaseSamples) return 0f
                val fraction = 1f - (samplesInRelease.toFloat() / releaseSamples)
                return sustainLevel * fraction
            }

            // Normal ADSR phase
            if (sampleIndex < attackSamples) {
                // Attack phase
                return (sampleIndex.toFloat() / attackSamples)
            } else if (sampleIndex < attackSamples + decaySamples) {
                // Decay phase
                val decayProgress = (sampleIndex - attackSamples).toFloat() / decaySamples
                return 1f - (1f - sustainLevel) * decayProgress
            } else if (sampleIndex < durationSamples) {
                // Sustain phase
                return sustainLevel
            } else {
                // Gate finished, auto trigger release
                isReleased = true
                releaseStartIndex = sampleIndex
                return sustainLevel
            }
        }
    }

    init {
        start()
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

        val actualBufferSize = maxOf(BUFFER_SIZE * 2, minBufferSize)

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

        synthThread = Thread {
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
        synthThread?.join(500)
        synthThread = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop/release AudioTrack", e)
        }
        audioTrack = null
        activeNotes.clear()
    }

    fun playNote(frequency: Double, durationMs: Int, voice: Voice) {
        val durationSamples = (SAMPLE_RATE * (durationMs / 1000.0)).toLong()
        val note = ActiveNote(frequency, durationSamples, voice)
        activeNotes.add(note)
    }

    fun playChord(frequencies: List<Double>, durationMs: Int, voice: Voice) {
        // Release any currently active notes to prevent overlaps during progressive play
        releaseAllCurrentNotes()
        
        val durationSamples = (SAMPLE_RATE * (durationMs / 1000.0)).toLong()
        for (freq in frequencies) {
            val note = ActiveNote(freq, durationSamples, voice)
            activeNotes.add(note)
        }
    }

    fun releaseAllCurrentNotes() {
        for (note in activeNotes) {
            if (!note.isReleased) {
                note.isReleased = true
                note.releaseStartIndex = note.sampleIndex
            }
        }
    }

    fun stopAll() {
        activeNotes.clear()
    }

    private fun generateSamples(buffer: ShortArray) {
        for (i in 0 until BUFFER_SIZE) {
            var sum = 0.0
            var activeCount = 0

            for (note in activeNotes) {
                val t = note.sampleIndex.toDouble() / SAMPLE_RATE
                val wave = getWaveformValue(note.frequency, t, note.voice)
                val envelope = note.getEnvelopeVolume()
                
                sum += wave * envelope
                activeCount++

                note.sampleIndex++
                
                // If release phase has finished, remove the note
                if (note.isReleased && (note.sampleIndex - note.releaseStartIndex >= note.releaseSamples)) {
                    activeNotes.remove(note)
                }
            }

            if (activeCount > 0) {
                // Scale to prevent clipping depending on polyphony
                val scaleFactor = when {
                    activeCount <= 1 -> 0.8
                    activeCount <= 3 -> 0.55
                    else -> 0.35
                }
                val sampleValue = (sum * scaleFactor * 32767.0)
                buffer[i] = sampleValue.coerceIn(-32768.0, 32767.0).toInt().toShort()
            } else {
                buffer[i] = 0
            }
        }
    }

    private fun getWaveformValue(freq: Double, t: Double, voice: Voice): Double {
        val phase = freq * t
        return when (voice) {
            Voice.WARM_SINE -> {
                sin(2.0 * PI * phase)
            }
            Voice.RHODES -> {
                // Add fundamental and mild odd harmonics for warm rhodes bell sound
                val fundamental = sin(2.0 * PI * phase)
                val secondHarm = sin(2.0 * PI * 2.0 * phase) * 0.18
                val thirdHarm = sin(2.0 * PI * 3.0 * phase) * 0.08
                (fundamental + secondHarm + thirdHarm)
            }
            Voice.AMBIENT_PAD -> {
                // Warm sawtooth filtered wave approximation
                var saw = 2.0 * (phase % 1.0) - 1.0
                // Low-pass warm sound blend
                val sineBlend = sin(2.0 * PI * phase) * 0.4
                (saw * 0.6 + sineBlend)
            }
            Voice.RETRO_8BIT -> {
                // Triangle wave
                2.0 * abs(2.0 * (phase % 1.0) - 1.0) - 1.0
            }
        }
    }
}
