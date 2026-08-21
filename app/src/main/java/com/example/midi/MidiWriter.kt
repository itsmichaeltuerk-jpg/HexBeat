package com.example.midi

import java.io.ByteArrayOutputStream

object MidiWriter {
    fun generateMidiBytes(
        chords: List<MidiChordEvent>,
        tempoBpm: Int = 120
    ): ByteArray {
        val bos = ByteArrayOutputStream()
        
        // --- 1. MThd Header Chunk ---
        bos.write(byteArrayOf(0x4d, 0x54, 0x68, 0x64)) // "MThd"
        bos.write(writeInt32(6)) // Header length (always 6)
        bos.write(writeInt16(0)) // Format 0 (single track)
        bos.write(writeInt16(1)) // 1 track
        val ticksPerQuarter = 96
        bos.write(writeInt16(ticksPerQuarter)) // Ticks per quarter note

        // --- 2. MTrk Track Chunk ---
        val trackData = ByteArrayOutputStream()
        
        // Set Tempo Meta-Event (FF 51 03 tttttt)
        // tttttt = microseconds per quarter note = 60,000,000 / BPM
        val microsecPerQuarter = 60_000_000 / tempoBpm
        trackData.write(0x00) // Delta time 0
        trackData.write(0xFF) // Meta event
        trackData.write(0x51) // Tempo type
        trackData.write(0x03) // Length 3 bytes
        trackData.write((microsecPerQuarter shr 16) and 0xFF)
        trackData.write((microsecPerQuarter shr 8) and 0xFF)
        trackData.write(microsecPerQuarter and 0xFF)

        // Write chords
        for (event in chords) {
            val notes = event.notes
            if (notes.isEmpty()) continue
            val durationTicks = event.durationBeats * ticksPerQuarter
            
            // Note On events
            for (i in notes.indices) {
                trackData.write(0x00) // Delta-time 0 for simultaneous start
                trackData.write(0x90) // Note On (channel 0)
                trackData.write(notes[i]) // Pitch
                trackData.write(85)   // Velocity (standard dynamics)
            }
            
            // Note Off events
            for (i in notes.indices) {
                if (i == 0) {
                    writeVariableLength(trackData, durationTicks) // Delay for duration
                } else {
                    trackData.write(0x00) // Simultaneous note off
                }
                trackData.write(0x80) // Note Off (channel 0)
                trackData.write(notes[i]) // Pitch
                trackData.write(0)    // Velocity
            }
        }
        
        // End of Track Meta-Event
        trackData.write(0x00) // Delta-time 0
        trackData.write(0xFF.toInt())
        trackData.write(0x2F)
        trackData.write(0x00)

        val trackBytes = trackData.toByteArray()
        
        // Write MTrk header & length
        bos.write(byteArrayOf(0x4d, 0x54, 0x72, 0x6b)) // "MTrk"
        bos.write(writeInt32(trackBytes.size))
        bos.write(trackBytes)

        return bos.toByteArray()
    }

    fun generateMultiTrackMidi(
        tracks: List<MidiTrackData>,
        tempoBpm: Int = 120
    ): ByteArray {
        val bos = ByteArrayOutputStream()
        
        // --- 1. MThd Header Chunk ---
        bos.write(byteArrayOf(0x4d, 0x54, 0x68, 0x64)) // "MThd"
        bos.write(writeInt32(6)) // Header length
        bos.write(writeInt16(1)) // Format 1 (multi track)
        bos.write(writeInt16(tracks.size + 1)) // +1 for tempo map
        val ticksPerQuarter = 96
        bos.write(writeInt16(ticksPerQuarter)) 
        
        // --- 2. Tempo Map Track ---
        val tempoTrackData = ByteArrayOutputStream()
        val microsecPerQuarter = 60_000_000 / tempoBpm
        tempoTrackData.write(0x00) // Delta time 0
        tempoTrackData.write(0xFF) // Meta event
        tempoTrackData.write(0x51) // Tempo type
        tempoTrackData.write(0x03) // Length 3 bytes
        tempoTrackData.write((microsecPerQuarter shr 16) and 0xFF)
        tempoTrackData.write((microsecPerQuarter shr 8) and 0xFF)
        tempoTrackData.write(microsecPerQuarter and 0xFF)
        
        tempoTrackData.write(0x00)
        tempoTrackData.write(0xFF.toInt())
        tempoTrackData.write(0x2F)
        tempoTrackData.write(0x00)
        
        val tBytes = tempoTrackData.toByteArray()
        bos.write(byteArrayOf(0x4d, 0x54, 0x72, 0x6b))
        bos.write(writeInt32(tBytes.size))
        bos.write(tBytes)

        // --- 3. Instrument Tracks ---
        for (track in tracks) {
            val trackData = ByteArrayOutputStream()
            
            // Track name meta event
            trackData.write(0x00)
            trackData.write(0xFF)
            trackData.write(0x03)
            val nameBytes = track.name.toByteArray()
            writeVariableLength(trackData, nameBytes.size)
            trackData.write(nameBytes)

            val sortedEvents = track.events.sortedBy { it.absoluteTick }
            var lastTick = 0

            data class RawEvent(val tick: Int, val isNoteOn: Boolean, val note: Int, val velocity: Int)
            val rawEvents = mutableListOf<RawEvent>()
            
            for (ev in sortedEvents) {
                for (note in ev.notes) {
                    rawEvents.add(RawEvent(ev.absoluteTick, true, note, 100))
                    rawEvents.add(RawEvent(ev.absoluteTick + ev.durationTicks, false, note, 0))
                }
            }
            
            rawEvents.sortWith(compareBy({ it.tick }, { if (it.isNoteOn) 1 else 0 }))

            for (raw in rawEvents) {
                val delta = raw.tick - lastTick
                writeVariableLength(trackData, delta)
                val statusByte = if (raw.isNoteOn) (0x90 or track.channel) else (0x80 or track.channel)
                trackData.write(statusByte)
                trackData.write(raw.note)
                trackData.write(raw.velocity)
                lastTick = raw.tick
            }

            // End of Track Meta-Event
            trackData.write(0x00)
            trackData.write(0xFF.toInt())
            trackData.write(0x2F)
            trackData.write(0x00)

            val trackBytes = trackData.toByteArray()
            bos.write(byteArrayOf(0x4d, 0x54, 0x72, 0x6b))
            bos.write(writeInt32(trackBytes.size))
            bos.write(trackBytes)
        }

        return bos.toByteArray()
    }

    private fun writeInt32(value: Int): ByteArray {
        return byteArrayOf(
            ((value shr 24) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }

    private fun writeInt16(value: Int): ByteArray {
        return byteArrayOf(
            ((value shr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }

    private fun writeVariableLength(bos: ByteArrayOutputStream, value: Int) {
        var v = value
        val buffer = IntArray(4)
        var i = 0
        do {
            buffer[i] = v and 0x7f
            if (i > 0) {
                buffer[i] = buffer[i] or 0x80
            }
            v = v ushr 7
            i++
        } while (v > 0)
        
        for (j in i - 1 downTo 0) {
            bos.write(buffer[j])
        }
    }
}

data class MidiChordEvent(
    val notes: List<Int>,
    val durationBeats: Int
)

data class MidiTrackEvent(
    val absoluteTick: Int,
    val notes: List<Int>,
    val durationTicks: Int
)

data class MidiTrackData(
    val name: String,
    val channel: Int,
    val events: List<MidiTrackEvent>
)
