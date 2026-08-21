package com.example.ui.hexbeat

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.HexPattern
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

object WavExporter {
    private const val SAMPLE_RATE = 44100

    fun exportToWav(
        context: Context,
        patternName: String,
        kitType: KitType,
        bpm: Int,
        patterns: Map<String, PatternData>,
        arrangement: List<String>
    ): File? {
        try {
            val stepDurationSec = (60.0 / bpm.coerceIn(40, 300)) / 4.0
            val samplesPerStep = (SAMPLE_RATE * stepDurationSec).toInt()

            val sequenceToRender = if (arrangement.isNotEmpty()) arrangement else listOf("A")
            val totalSteps = sequenceToRender.size * 16
            val totalAudioSamples = totalSteps * samplesPerStep

            val audioBuffer = FloatArray(totalAudioSamples)

            // Render kit buffers
            val kitBuffers = HexBeatAudioEngine.renderKitBuffersStatic(kitType)

            // Synthesize offline PCM audio
            var globalSampleOffset = 0
            for (patternId in sequenceToRender) {
                val pattern = patterns[patternId] ?: HexBeatConstants.createPattern(patternId)

                for (stepIdx in 0 until 16) {
                    val stepStartSample = globalSampleOffset + stepIdx * samplesPerStep

                    for (trackIdx in 0 until 4) {
                        if (HexBeatConstants.isBitActive(pattern.tracks.getOrNull(trackIdx), stepIdx)) {
                            val edit = pattern.edits.getOrNull(trackIdx)?.get(stepIdx) ?: MicroEditData()
                            val speed = 2.0f.pow(edit.pitch / 12.0f)
                            val vel = edit.vel.coerceIn(0.1f, 1.0f)
                            val pcm = kitBuffers[trackIdx]

                            var pos = 0f
                            while (pos < pcm.size - 1) {
                                val idx = pos.toInt()
                                val targetSampleIdx = stepStartSample + (pos / speed).toInt()

                                if (targetSampleIdx >= totalAudioSamples) break

                                val frac = pos - idx
                                val sampleVal = (pcm[idx] * (1.0f - frac) + pcm[idx + 1] * frac) * vel
                                audioBuffer[targetSampleIdx] += sampleVal

                                pos += speed
                            }
                        }
                    }
                }
                globalSampleOffset += 16 * samplesPerStep
            }

            // Create file in cache directory
            val sanitizedName = patternName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val fileName = "HexBeat_${sanitizedName}_${System.currentTimeMillis()}.wav"
            val file = File(context.cacheDir, fileName)

            val outStream = FileOutputStream(file)

            // Soft-knee master saturation & PCM conversion
            val pcmBytes = ByteArray(totalAudioSamples * 2)
            val byteBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

            for (i in 0 until totalAudioSamples) {
                val raw = audioBuffer[i]
                val output = if (raw > 0.75f) 0.75f + (raw - 0.75f) * 0.15f
                else if (raw < -0.75f) -0.75f + (raw + 0.75f) * 0.15f
                else raw

                val pcmShort = (output * 32000.0f).coerceIn(-32768.0f, 32767.0f).toInt().toShort()
                byteBuf.putShort(pcmShort)
            }

            // Write 44-byte WAV Header
            val header = createWavHeader(pcmBytes.size, SAMPLE_RATE, 1, 16)
            outStream.write(header)
            outStream.write(pcmBytes)
            outStream.flush()
            outStream.close()

            return file
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    fun shareWavFile(context: Context, file: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "HexBeat Audio Export: ${file.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(intent, "Share HexBeat WAV Audio")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun createWavHeader(pcmDataLen: Int, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val totalDataLen = pcmDataLen + 36
        val byteRate = sampleRate * channels * (bitsPerSample / 8)

        val header = ByteArray(44)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)

        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        buf.putInt(4, totalDataLen)

        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        buf.putInt(16, 16) // Subchunk1Size
        buf.putShort(20, 1.toShort()) // AudioFormat (1 = PCM)
        buf.putShort(22, channels.toShort())
        buf.putInt(24, sampleRate)
        buf.putInt(28, byteRate)
        buf.putShort(32, (channels * bitsPerSample / 8).toShort()) // BlockAlign
        buf.putShort(34, bitsPerSample.toShort())

        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        buf.putInt(40, pcmDataLen)

        return header
    }
}
