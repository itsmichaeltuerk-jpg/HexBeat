package com.example.ui

data class ChordItem(
    val root: String,
    val type: String, // "Major", "Minor", "7", "maj7", "min7", "dim", "aug", "sus4"
    val durationBeats: Int = 4,
    val voicing: String = "Root Position" // "Root Position", "First Inversion", "Second Inversion", "Close Voicing", "Open Voicing"
) {
    fun getDisplayName(): String {
        val suffix = when (type) {
            "Major" -> ""
            "Minor" -> "m"
            "7" -> "7"
            "maj7" -> "maj7"
            "min7" -> "m7"
            "dim" -> "dim"
            "aug" -> "aug"
            "sus4" -> "sus4"
            else -> ""
        }
        return "$root$suffix"
    }
}
