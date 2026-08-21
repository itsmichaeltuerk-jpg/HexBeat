package com.example.ui.songdice

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.midi.MidiTrackData
import com.example.midi.MidiTrackEvent
import com.example.midi.MidiWriter
import com.example.synth.SynthEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

object SongDiceGenerator {

    suspend fun generateSongAndExport(context: Context): Uri? = withContext(Dispatchers.IO) {
        val rootDir = File(context.cacheDir, "SongDiceLibrary")
        rootDir.mkdirs()
        
        val songName = "SongDice_${System.currentTimeMillis()}"
        val songDir = File(rootDir, songName)
        songDir.mkdirs()

        val tempo = Random.nextInt(90, 140)
        
        // Minor scale degrees (C minor as base: 0, 2, 3, 5, 7, 8, 10)
        val minorScale = listOf(0, 2, 3, 5, 7, 8, 10)
        // Let's pick a random root note between C3(48) and B3(59)
        val rootNote = 48 + Random.nextInt(12)
        val rootName = getNoteName(rootNote)
        
        // Generate a 4 chord progression
        val progressionDegrees = List(4) { Random.nextInt(0, 7) }
        
        val ticksPerQuarter = 96
        val ticksPerBar = ticksPerQuarter * 4
        
        val chordsTrack = mutableListOf<MidiTrackEvent>()
        val bassTrack = mutableListOf<MidiTrackEvent>()
        val melodyTrack = mutableListOf<MidiTrackEvent>()
        val drumTrack = mutableListOf<MidiTrackEvent>()
        
        val totalBars = 8 // Generate 8 bars of music
        
        for (bar in 0 until totalBars) {
            val chordDegree = progressionDegrees[bar % 4]
            
            val rootMidi = rootNote + minorScale[chordDegree]
            val thirdDegree = (chordDegree + 2) % 7
            val thirdMidi = rootNote + minorScale[thirdDegree] + if (thirdDegree < chordDegree) 12 else 0
            val fifthDegree = (chordDegree + 4) % 7
            val fifthMidi = rootNote + minorScale[fifthDegree] + if (fifthDegree < chordDegree) 12 else 0
            
            val chordNotes = listOf(rootMidi, thirdMidi, fifthMidi)
            
            // 1 bar chord
            chordsTrack.add(MidiTrackEvent(bar * ticksPerBar, chordNotes, ticksPerBar))
            
            // Bassline (root note 2 octaves down) playing 8th notes
            for (i in 0 until 8) {
                bassTrack.add(MidiTrackEvent(bar * ticksPerBar + (i * ticksPerQuarter / 2), listOf(rootMidi - 24), ticksPerQuarter / 2))
            }
            
            // Drums (4-on-the-floor kick + snare on 2/4 + 8th note hats)
            // Kick = 36, Snare = 38, Hat = 42
            for (i in 0 until 4) {
                val beatTick = bar * ticksPerBar + (i * ticksPerQuarter)
                drumTrack.add(MidiTrackEvent(beatTick, listOf(36), 10)) // Kick
                if (i == 1 || i == 3) {
                    drumTrack.add(MidiTrackEvent(beatTick, listOf(38), 10)) // Snare
                }
                drumTrack.add(MidiTrackEvent(beatTick, listOf(42), 10)) // Hat
                drumTrack.add(MidiTrackEvent(beatTick + (ticksPerQuarter / 2), listOf(42), 10)) // Hat off-beat
            }
            
            // Melody (Random notes from the scale)
            for (i in 0 until 4) {
                if (Random.nextBoolean()) {
                    val melNote = rootNote + 12 + minorScale.random()
                    melodyTrack.add(MidiTrackEvent(bar * ticksPerBar + (i * ticksPerQuarter), listOf(melNote), ticksPerQuarter))
                }
            }
        }
        
        val tracks = listOf(
            MidiTrackData("Piano/Chords", 0, chordsTrack),
            MidiTrackData("Bassline", 1, bassTrack),
            MidiTrackData("Lead Melody", 2, melodyTrack),
            MidiTrackData("Drums", 9, drumTrack)
        )

        // 1. Generate MIDI
        val midiFile = File(songDir, "$songName.mid")
        val midiBytes = MidiWriter.generateMultiTrackMidi(tracks, tempo)
        FileOutputStream(midiFile).use { it.write(midiBytes) }

        // 2. Generate Audio (WAV) - a short 4-second preview using SynthEngine for chords
        val wavFile = File(songDir, "${songName}_backing.wav")
        generatePreviewWav(wavFile, tracks, tempo)

        // 3. Generate Lead Sheet
        val leadSheetFile = File(songDir, "${songName}_LeadSheet.txt")
        val leadSheetText = StringBuilder().apply {
            appendLine("=== SONG DICE LEAD SHEET ===")
            appendLine("Key: $rootName Minor")
            appendLine("Tempo: $tempo BPM")
            appendLine("Time Signature: 4/4")
            appendLine("Structure: [Intro] -> [Verse 1] -> [Chorus]")
            appendLine()
            appendLine("--- PIANO VOICINGS ---")
            val chordNames = progressionDegrees.map { degree -> 
                val r = minorScale[degree]
                val t = minorScale[(degree + 2) % 7] + if ((degree + 2) % 7 < degree) 12 else 0
                val f = minorScale[(degree + 4) % 7] + if ((degree + 4) % 7 < degree) 12 else 0
                val thirdInt = t - r
                val fifthInt = f - r
                val name = getNoteName(rootNote + r)
                when {
                    thirdInt == 4 && fifthInt == 7 -> name
                    thirdInt == 3 && fifthInt == 7 -> name + "m"
                    thirdInt == 3 && fifthInt == 6 -> name + "dim"
                    thirdInt == 4 && fifthInt == 8 -> name + "aug"
                    else -> name + "?"
                }
            }
            for (i in progressionDegrees.indices) {
                val degree = progressionDegrees[i]
                val rootMidi = minorScale[degree]
                val thirdMidi = minorScale[(degree + 2) % 7] + if ((degree + 2) % 7 < degree) 12 else 0
                val fifthMidi = minorScale[(degree + 4) % 7] + if ((degree + 4) % 7 < degree) 12 else 0
                
                val n1 = getNoteName(rootNote + rootMidi)
                val n2 = getNoteName(rootNote + thirdMidi)
                val n3 = getNoteName(rootNote + fifthMidi)
                appendLine("${chordNames[i]} = LH: ${n1}2 | RH: ${n1}3-${n2}3-${n3}4")
            }
            appendLine()
            appendLine("--- KEYBOARD ASCII GRIDS ---")
            appendLine(" [ || | || || | || | || ] ")
            appendLine("  C  D  E  F  G  A  B  C  ")
            appendLine(" (Asterisks denote active keys for chords)")
            appendLine()
            appendLine("--- FULL LEAD SHEET ---")
            appendLine("[Intro]")
            appendLine("${chordNames[0]}    ${chordNames[1]}")
            appendLine("(Instrumental build)")
            appendLine()
            appendLine("[Verse 1]")
            appendLine("${chordNames[2]}                  ${chordNames[3]}")
            appendLine("Neon lights in the city of glass...")
            appendLine("${chordNames[0]}                  ${chordNames[1]}")
            appendLine("Shadows dancing as the moment passes.")
            appendLine()
            appendLine("--- CLEAN LYRIC BLOCK ---")
            appendLine("[Intro]")
            appendLine()
            appendLine("[Verse 1]")
            appendLine("Neon lights in the city of glass...")
            appendLine("Shadows dancing as the moment passes.")
        }.toString()
        leadSheetFile.writeText(leadSheetText)

        // 4. Generate AI Prompt
        val promptFile = File(songDir, "${songName}_FlowMusicPrompt.txt")
        val promptText = StringBuilder().apply {
            appendLine("=== STYLE & TIMING PROMPT ===")
            appendLine("Genre: Electronic Synthwave / Ambient")
            appendLine("BPM: $tempo")
            appendLine("Key: $rootName Minor")
            appendLine("Vocalist Character: Dreamy, ethereal female vocals, close mic.")
            appendLine()
            appendLine("Reference Audio Alignment:")
            appendLine("[0:00 - 0:15] [Intro] (Instrumental fade in)")
            appendLine("[0:15 - 0:30] [Verse 1]")
            appendLine("[0:30 - 0:45] [Chorus]")
            appendLine()
            appendLine("=== CLEAN LYRICS SHEET ===")
            appendLine("[Intro]")
            appendLine()
            appendLine("[Verse 1]")
            appendLine("Neon lights in the city of glass")
            appendLine("Shadows dancing as the moment passes")
            appendLine()
            appendLine("[Chorus]")
            appendLine("Song Dice rolling changing the game")
            appendLine("Every single rhythm never the same")
        }.toString()
        promptFile.writeText(promptText)

        // 5. Zip it up
        val zipFile = File(rootDir, "$songName.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            songDir.listFiles()?.forEach { file ->
                zos.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }

        // Return URI using FileProvider
        try {
            FileProvider.getUriForFile(context, "${context.packageName}.provider", zipFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    private fun getNoteName(midiNote: Int): String {
        val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        return names[midiNote % 12]
    }
    
    private fun generatePreviewWav(file: File, tracks: List<MidiTrackData>, tempo: Int) {
        // Generate a 4-second WAV for a quick preview
        val sampleRate = 44100
        val durationSec = 4.0
        val totalSamples = (sampleRate * durationSec).toInt()
        val pcmData = ShortArray(totalSamples)
        
        val chords = tracks.find { it.channel == 0 }?.events ?: emptyList()
        val melody = tracks.find { it.channel == 2 }?.events ?: emptyList()
        val bass = tracks.find { it.channel == 1 }?.events ?: emptyList()
        val drums = tracks.find { it.channel == 9 }?.events ?: emptyList()
        
        val secondsPerTick = 60.0 / (tempo * 96.0)
        
        // internal synth state
        data class ActiveVoice(val freq: Double, var phase: Double, val startSec: Double, val endSec: Double, val type: Int)
        val activeVoices = mutableListOf<ActiveVoice>()
        
        // Pre-process all events into active voices
        fun processTrack(trackEvents: List<MidiTrackEvent>, type: Int) {
            for (ev in trackEvents) {
                val startSec = ev.absoluteTick * secondsPerTick
                val endSec = (ev.absoluteTick + ev.durationTicks) * secondsPerTick
                for (note in ev.notes) {
                    val freq = 440.0 * Math.pow(2.0, (note - 69) / 12.0)
                    activeVoices.add(ActiveVoice(freq, 0.0, startSec, endSec, type))
                }
            }
        }
        
        processTrack(chords, 0)
        processTrack(bass, 1)
        processTrack(melody, 2)
        processTrack(drums, 3) // drums
        
        val phaseIncMult = 2.0 * Math.PI / sampleRate
        
        for (sampleIndex in 0 until totalSamples) {
            val currentTimeSec = sampleIndex.toDouble() / sampleRate
            var sample = 0.0
            
            for (voice in activeVoices) {
                if (currentTimeSec >= voice.startSec && currentTimeSec < voice.endSec + 0.5) { // 0.5s release tail
                    val timeSinceStart = currentTimeSec - voice.startSec
                    val timeSinceEnd = currentTimeSec - voice.endSec
                    
                    // Envelope
                    var env = 1.0
                    if (timeSinceEnd > 0) {
                        // Release
                        env = Math.exp(-timeSinceEnd * 10.0) // Quick release
                    } else {
                        // Attack
                        if (timeSinceStart < 0.01) {
                            env = timeSinceStart / 0.01
                        }
                    }
                    if (env < 0.001) continue
                    
                    when (voice.type) {
                        0, 2 -> { // Chords / Melody (Sine + harmonics)
                            val sig = Math.sin(voice.phase) + 0.3 * Math.sin(2.0 * voice.phase)
                            sample += sig * 0.1 * env
                            voice.phase += voice.freq * phaseIncMult
                        }
                        1 -> { // Bass (Square-ish)
                            val sig = if (Math.sin(voice.phase) > 0) 1.0 else -1.0
                            // Lowpass approx
                            sample += sig * 0.15 * env * Math.exp(-timeSinceStart * 2.0)
                            voice.phase += voice.freq * phaseIncMult
                        }
                        3 -> { // Drums
                            if (voice.freq < 100) { // Kick (note 36 freq is low)
                                val sweep = voice.freq * (1.0 + 5.0 * Math.exp(-timeSinceStart * 20.0))
                                voice.phase += sweep * phaseIncMult
                                sample += Math.sin(voice.phase) * 0.4 * env * Math.exp(-timeSinceStart * 10.0)
                            } else { // Hat/Snare
                                sample += (Math.random() * 2.0 - 1.0) * 0.1 * env * Math.exp(-timeSinceStart * 30.0)
                            }
                        }
                    }
                }
            }
            
            // Soft clip
            sample = Math.tanh(sample * 1.5)
            
            pcmData[sampleIndex] = (sample * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
        
        writeWavFile(file, pcmData, sampleRate)
    }
    
    private fun writeWavFile(file: File, pcmData: ShortArray, sampleRate: Int) {
        val byteData = ByteArray(pcmData.size * 2)
        for (i in pcmData.indices) {
            byteData[i * 2] = (pcmData[i].toInt() and 0xff).toByte()
            byteData[i * 2 + 1] = ((pcmData[i].toInt() shr 8) and 0xff).toByte()
        }
        
        val totalDataLen = byteData.size + 36
        val totalAudioLen = byteData.size
        
        FileOutputStream(file).use { out ->
            val header = ByteArray(44)
            header[0] = 'R'.code.toByte()
            header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte()
            header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = ((totalDataLen shr 8) and 0xff).toByte()
            header[6] = ((totalDataLen shr 16) and 0xff).toByte()
            header[7] = ((totalDataLen shr 24) and 0xff).toByte()
            header[8] = 'W'.code.toByte()
            header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte()
            header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte()
            header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte()
            header[15] = ' '.code.toByte()
            header[16] = 16 // 4 bytes: size of 'fmt ' chunk
            header[17] = 0
            header[18] = 0
            header[19] = 0
            header[20] = 1 // format = 1
            header[21] = 0
            header[22] = 1 // channels = 1
            header[23] = 0
            header[24] = (sampleRate and 0xff).toByte()
            header[25] = ((sampleRate shr 8) and 0xff).toByte()
            header[26] = ((sampleRate shr 16) and 0xff).toByte()
            header[27] = ((sampleRate shr 24) and 0xff).toByte()
            val byteRate = sampleRate * 2
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = 2 // block align
            header[33] = 0
            header[34] = 16 // bits per sample
            header[35] = 0
            header[36] = 'd'.code.toByte()
            header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte()
            header[39] = 'a'.code.toByte()
            header[40] = (totalAudioLen and 0xff).toByte()
            header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
            header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
            header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
            
            out.write(header)
            out.write(byteData)
        }
    }
}
