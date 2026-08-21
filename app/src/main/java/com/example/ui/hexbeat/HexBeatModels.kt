package com.example.ui.hexbeat

typealias HexString = String

enum class KitType(val displayName: String) {
    VINTAGE_808("TR-808 Classic"),
    VINTAGE_909("TR-909 House"),
    ACOUSTIC_ROCK("Acoustic Studio"),
    SYNTHWAVE("Retro Synthwave"),
    INDUSTRIAL("Industrial Glitch")
}

data class MicroEditData(
    val vel: Float = 0.8f,
    val pitch: Float = 0f,
    val pan: Float = 0f,
    val offset: Float = 0f
)

typealias TrackEdits = Map<Int, MicroEditData>

data class PatternData(
    val id: String,
    val tracks: List<HexString>, // 4 hex strings for Kick, Snare, Hi-Hat, Perc
    val edits: List<TrackEdits> = listOf(emptyMap(), emptyMap(), emptyMap(), emptyMap())
)

object HexBeatConstants {
    val DRUM_NAMES = listOf("KICK", "SNARE", "HI-HAT", "PERC")
    
    // Vibrant Cyberpunk Track Colors
    val TRACK_COLORS = listOf(
        0xFF00FF88, // Kick - Emerald Green
        0xFFFF00FF, // Snare - Neon Magenta
        0xFF00FFFF, // Hi-Hat - Cyan
        0xFFFFCC00  // Perc - Golden Yellow
    )

    val PRESETS: Map<String, List<HexString>> = mapOf(
        "Empty Grid"       to listOf("0000", "0000", "0000", "0000"),
        "4 on the Floor"   to listOf("8888", "0808", "2222", "0000"), // House beat: Kick on beats, offbeat hats
        "Standard Rock"    to listOf("8080", "0808", "AAAA", "0000"), // Kick on 1 & 3, snare on 2 & 4, 8th note hats
        "Boom Bap"         to listOf("9020", "0808", "AAAA", "0008"), // Hip hop kick pattern
        "Trap Beat"        to listOf("8208", "0080", "FFFF", "0000"), // Sparse kick/snare, 16th hats
        "Reggae One Drop"  to listOf("0080", "0080", "AAAA", "0000"), // Kick and Snare on 3
        "Funk Syncopation" to listOf("9040", "0908", "FFFF", "0020"), // Syncopated kick and snare
        "Disco"            to listOf("8888", "0808", "AAAA", "2222"), // 4-on-floor with 8th hats and offbeat perc
        "Drum & Bass"      to listOf("8294", "0809", "F0F0", "0100"), // Fast broken breakbeat
        "Stickmen Tech"    to listOf("8A8A", "0000", "EEEE", "1010"),
        "Bunker Bass"      to listOf("8888", "0808", "AAAA", "0000")
    )

    fun createPattern(id: String, hexes: List<HexString>? = null): PatternData {
        val tracksList = hexes?.let { ArrayList(it) } ?: listOf("0000", "0000", "0000", "0000")
        return PatternData(
            id = id,
            tracks = tracksList,
            edits = listOf(emptyMap(), emptyMap(), emptyMap(), emptyMap())
        )
    }

    fun defaultPatterns(): Map<String, PatternData> = mapOf(
        "A" to createPattern("A", PRESETS["4 on the Floor"]),
        "B" to createPattern("B", PRESETS["Standard Rock"]),
        "C" to createPattern("C", PRESETS["Boom Bap"]),
        "D" to createPattern("D", PRESETS["Empty Grid"])
    )

    fun isBitActive(hexStr: String?, idx: Int): Boolean {
        if (hexStr.isNullOrEmpty()) return false
        val bits = hexStr.toIntOrNull(16) ?: 0
        return (bits and (1 shl (15 - idx))) != 0
    }

    fun toggleBit(hexStr: String?, idx: Int): String {
        var bits = hexStr?.toIntOrNull(16) ?: 0
        bits = bits xor (1 shl (15 - idx))
        return String.format("%04X", bits)
    }
}

data class HexCellPos(
    val x: Float,
    val y: Float,
    val absX: Float,
    val absY: Float,
    val pushX: Float,
    val pushY: Float,
    val trackIdx: Int,
    val stepIdx: Int
)

data class VisualHitEvent(
    val trackIdx: Int,
    val stepIdx: Int,
    val scheduledTimeMs: Long,
    val velocity: Float
)
