package com.example.ui.songdice

import java.io.File

fun main() {
    val rootNote = 48
    val minorScale = listOf(0, 2, 3, 5, 7, 8, 10)
    for (chordDegree in 0..6) {
        val rootMidi = rootNote + minorScale[chordDegree]
        val thirdDegree = (chordDegree + 2) % 7
        val thirdMidi = rootNote + minorScale[thirdDegree] + if (thirdDegree < chordDegree) 12 else 0
        val fifthDegree = (chordDegree + 4) % 7
        val fifthMidi = rootNote + minorScale[fifthDegree] + if (fifthDegree < chordDegree) 12 else 0
        
        println("Degree $chordDegree: ${rootMidi - rootNote}, ${thirdMidi - rootNote}, ${fifthMidi - rootNote}")
    }
}
