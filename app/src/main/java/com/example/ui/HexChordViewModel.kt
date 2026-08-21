package com.example.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ChordProgression
import com.example.data.ProgressionRepository
import com.example.midi.MidiChordEvent
import com.example.midi.MidiWriter
import com.example.synth.SynthEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HexChordViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "HexChordViewModel"

    // 1. Database & Repository Setup
    private val repository: ProgressionRepository
    val savedProgressions: StateFlow<List<ChordProgression>>

    init {
        val database = AppDatabase.getDatabase(application)
        repository = ProgressionRepository(database.progressionDao())
        savedProgressions = repository.allProgressions
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    // 2. Playback State
    var isPlaying = mutableStateOf(false)
        private set
    var currentPlayingIndex = mutableStateOf(-1)
        private set
    var tempoBpm = mutableStateOf(120)
        private set
    var activeVoice = mutableStateOf(SynthEngine.Voice.RHODES)
        private set
    var isLooping = mutableStateOf(true)
        private set

    // 3. Current Progression State
    val progression = mutableStateListOf<ChordItem>()
    var selectedRootKey = mutableStateOf("C")
    var selectedMode = mutableStateOf("Major") // "Major", "Minor", "Dorian", "Mixolydian"
    var selectedExtension = mutableStateOf("Major") // Default note-tap extension
    var selectedChordEditIndex = mutableStateOf(-1)
    var currentPlayingScaleNoteIndex = mutableStateOf(-1)

    // Playback Coroutine Job
    private var playbackJob: Job? = null
    private var scalePlaybackJob: Job? = null

    // Scale structure and chord lists
    val allRoots = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val allModes = listOf("Major", "Minor", "Dorian", "Phrygian", "Lydian", "Mixolydian", "Locrian", "Pentatonic Major", "Pentatonic Minor")
    
    // Semitone offsets from C
    private val rootOffsets = mapOf(
        "C" to 0, "C#" to 1, "Db" to 1, "D" to 2, "D#" to 3, "Eb" to 3,
        "E" to 4, "F" to 5, "F#" to 6, "Gb" to 6, "G" to 7, "G#" to 8,
        "Ab" to 8, "A" to 9, "A#" to 10, "Bb" to 10, "B" to 11
    )

    // Data structure for the hexagonal grid cells
    data class GridCell(
        val row: Int,
        val col: Int,
        val root: String,
        val type: String,
        val isDiatonic: Boolean,
        val isCompatible: Boolean,
        val degreeLabel: String,
        val functionType: String // "Tonic", "Subdominant", "Dominant", "None"
    )

    init {
        // Populate a default cool chord progression to start (C - Am - F - G)
        loadDefaultProgression()
    }

    fun loadDefaultProgression() {
        progression.clear()
        progression.addAll(
            listOf(
                ChordItem("C", "Major", 4),
                ChordItem("A", "Minor", 4),
                ChordItem("F", "Major", 4),
                ChordItem("G", "Major", 4)
            )
        )
    }

    // --- MUSIC THEORY ENGINE ---

    fun getChordIntervals(type: String): List<Int> {
        return when (type) {
            "Major" -> listOf(0, 4, 7)
            "Minor" -> listOf(0, 3, 7)
            "7" -> listOf(0, 4, 7, 10)
            "maj7" -> listOf(0, 4, 7, 11)
            "min7" -> listOf(0, 3, 7, 10)
            "dim" -> listOf(0, 3, 6)
            "aug" -> listOf(0, 4, 8)
            "sus4" -> listOf(0, 5, 7)
            else -> listOf(0, 4, 7)
        }
    }

    fun getScaleIntervals(mode: String): List<Int> {
        return when (mode) {
            "Major" -> listOf(0, 2, 4, 5, 7, 9, 11)
            "Minor" -> listOf(0, 2, 3, 5, 7, 8, 10)
            "Dorian" -> listOf(0, 2, 3, 5, 7, 9, 10)
            "Phrygian" -> listOf(0, 1, 3, 5, 7, 8, 10)
            "Lydian" -> listOf(0, 2, 4, 6, 7, 9, 11)
            "Mixolydian" -> listOf(0, 2, 4, 5, 7, 9, 10)
            "Locrian" -> listOf(0, 1, 3, 5, 6, 8, 10)
            "Pentatonic Major" -> listOf(0, 2, 4, 7, 9)
            "Pentatonic Minor" -> listOf(0, 3, 5, 7, 10)
            else -> listOf(0, 2, 4, 5, 7, 9, 11)
        }
    }

    // Check if a chord (root, type) has all its notes within the currently selected scale
    fun isChordCompatibleWithScale(chordRoot: String, chordType: String): Boolean {
        val scaleRoot = selectedRootKey.value
        val scaleMode = selectedMode.value
        
        val scaleRootIndex = allRoots.indexOf(scaleRoot).takeIf { it != -1 } ?: 0
        val scaleIntervals = getScaleIntervals(scaleMode)
        val scalePitchClasses = scaleIntervals.map { (scaleRootIndex + it) % 12 }.toSet()
        
        val chordRootIndex = allRoots.indexOf(chordRoot).takeIf { it != -1 } ?: 0
        val chordIntervals = getChordIntervals(chordType)
        val chordPitchClasses = chordIntervals.map { (chordRootIndex + it) % 12 }.toSet()
        
        return scalePitchClasses.containsAll(chordPitchClasses)
    }

    // Get the MIDI notes for a given chord under a specific voicing
    fun getChordNotes(root: String, type: String, voicing: String = "Root Position"): List<Int> {
        val rootOffset = rootOffsets[root] ?: 0
        // We voice notes around Octave 4 (MIDI note 60 is C4)
        var baseMidi = 60 + rootOffset
        if (baseMidi > 71) {
            baseMidi -= 12 // Keep it in comfortable keyboard range
        }

        val intervals = getChordIntervals(type)
        val midiNotes = mutableListOf<Int>()
        
        when (voicing) {
            "First Inversion" -> {
                if (intervals.size >= 3) {
                    val third = intervals[1]
                    val fifth = intervals[2]
                    // Bass: 3rd, dropped one octave
                    midiNotes.add(baseMidi + third - 12)
                    // Upper voices
                    midiNotes.add(baseMidi + third)
                    midiNotes.add(baseMidi + fifth)
                    midiNotes.add(baseMidi + 12) // Root up an octave
                    
                    if (intervals.size >= 4) {
                        midiNotes.add(baseMidi + intervals[3])
                    }
                } else {
                    midiNotes.add(baseMidi - 24)
                    intervals.forEach { midiNotes.add(baseMidi + it) }
                }
            }
            "Second Inversion" -> {
                if (intervals.size >= 3) {
                    val third = intervals[1]
                    val fifth = intervals[2]
                    // Bass: 5th, dropped one octave
                    midiNotes.add(baseMidi + fifth - 12)
                    // Upper voices
                    midiNotes.add(baseMidi + fifth)
                    midiNotes.add(baseMidi + 12) // Root up
                    midiNotes.add(baseMidi + 12 + third) // Third up
                    
                    if (intervals.size >= 4) {
                        midiNotes.add(baseMidi + 12 + intervals[3])
                    }
                } else {
                    midiNotes.add(baseMidi - 24)
                    intervals.forEach { midiNotes.add(baseMidi + it) }
                }
            }
            "Close Voicing" -> {
                // Tight keyboard-style spacing, no sub-bass
                midiNotes.add(baseMidi - 12) // Light bass 1 octave down
                intervals.forEach { midiNotes.add(baseMidi + it) }
            }
            "Open Voicing" -> {
                // Drop-2 lush spacious spread
                midiNotes.add(baseMidi - 24) // Deep sub-bass
                if (intervals.size >= 3) {
                    val third = intervals[1]
                    val fifth = intervals[2]
                    // Spread intervals: Bass (Root), Fifth lower, Third, Root high
                    midiNotes.add(baseMidi - 12 + fifth)
                    midiNotes.add(baseMidi + third)
                    midiNotes.add(baseMidi + 12)
                    
                    if (intervals.size >= 4) {
                        midiNotes.add(baseMidi + 12 + intervals[3])
                    }
                } else {
                    midiNotes.add(baseMidi - 12)
                    intervals.forEach { midiNotes.add(baseMidi + it + 12) }
                }
            }
            else -> { // "Root Position"
                // Voice leading: add a deep bass note 2 octaves below
                midiNotes.add(baseMidi - 24) // Deep bass note
                for (interval in intervals) {
                    midiNotes.add(baseMidi + interval)
                }
            }
        }
        return midiNotes
    }

    // Returns the diatonic chords of the active scale
    fun getDiatonicChords(): List<Triple<String, String, Int>> {
        val root = selectedRootKey.value
        val mode = selectedMode.value
        val rootIndex = allRoots.indexOf(root).takeIf { it != -1 } ?: 0

        val intervals = when (mode) {
            "Major" -> listOf(0, 2, 4, 5, 7, 9, 11)
            "Minor" -> listOf(0, 2, 3, 5, 7, 8, 10)
            "Dorian" -> listOf(0, 2, 3, 5, 7, 9, 10)
            "Phrygian" -> listOf(0, 1, 3, 5, 7, 8, 10)
            "Lydian" -> listOf(0, 2, 4, 6, 7, 9, 11)
            "Mixolydian" -> listOf(0, 2, 4, 5, 7, 9, 10)
            "Locrian" -> listOf(0, 1, 3, 5, 6, 8, 10)
            "Pentatonic Major" -> listOf(0, 2, 4, 7, 9)
            "Pentatonic Minor" -> listOf(0, 3, 5, 7, 10)
            else -> listOf(0, 2, 4, 5, 7, 9, 11)
        }

        val types = when (mode) {
            "Major" -> listOf("Major", "Minor", "Minor", "Major", "Major", "Minor", "dim")
            "Minor" -> listOf("Minor", "dim", "Major", "Minor", "Minor", "Major", "Major")
            "Dorian" -> listOf("Minor", "Minor", "Major", "Major", "Minor", "dim", "Major")
            "Phrygian" -> listOf("Minor", "Major", "Major", "Minor", "dim", "Major", "Minor")
            "Lydian" -> listOf("Major", "Major", "Minor", "dim", "Major", "Minor", "Minor")
            "Mixolydian" -> listOf("Major", "Minor", "dim", "Major", "Minor", "Major", "Major")
            "Locrian" -> listOf("dim", "Major", "Minor", "Minor", "Major", "Major", "Minor")
            "Pentatonic Major" -> listOf("Major", "Minor", "Minor", "Major", "Minor")
            "Pentatonic Minor" -> listOf("Minor", "Major", "Minor", "Minor", "Major")
            else -> listOf("Major", "Minor", "Minor", "Major", "Major", "Minor", "dim")
        }

        return List(intervals.size) { i ->
            val noteIndex = (rootIndex + intervals[i]) % 12
            val chordRoot = allRoots[noteIndex]
            Triple(chordRoot, types[i], i)
        }
    }

    // Get the Roman Numeral label for a diatonic scale index
    fun getDegreeLabel(index: Int): String {
        val mode = selectedMode.value
        val degreeLabels = when (mode) {
            "Major" -> listOf("I", "ii", "iii", "IV", "V", "vi", "vii°")
            "Minor" -> listOf("i", "ii°", "III", "iv", "v", "VI", "VII")
            "Dorian" -> listOf("i", "ii", "III", "IV", "v", "vi°", "VII")
            "Phrygian" -> listOf("i", "II", "III", "iv", "v°", "VI", "vii")
            "Lydian" -> listOf("I", "II", "iii", "iv°", "V", "vi", "vii")
            "Mixolydian" -> listOf("I", "ii", "iii°", "IV", "v", "VI", "VII")
            "Locrian" -> listOf("i°", "II", "iii", "iv", "V", "VI", "vii")
            "Pentatonic Major" -> listOf("I", "ii", "iii", "V", "vi")
            "Pentatonic Minor" -> listOf("i", "III", "iv", "v", "VII")
            else -> listOf("I", "ii", "iii", "IV", "V", "vi", "vii°")
        }
        return if (index in degreeLabels.indices) degreeLabels[index] else ""
    }

    // Dynamic generation of the 3x5 hexagonal grid
    fun getGridCells(): List<GridCell> {
        val root = selectedRootKey.value
        val rootIndex = allRoots.indexOf(root).takeIf { it != -1 } ?: 0

        // Transpose list of columns based on circle of fifths relative to the selected root key
        // Circle of fifths steps from selected root: -2, -1, 0, +1, +2
        val columnSteps = listOf(-2, -1, 0, 1, 2)
        val diatonicList = getDiatonicChords()

        val cells = mutableListOf<GridCell>()

        for (row in 0..2) {
            for (col in 0..4) {
                val step = columnSteps[col]
                // 1 step in circle of fifths is +7 semitones
                val transposedIndex = (rootIndex + (step * 7) + 24) % 12
                val cellRoot = allRoots[transposedIndex]

                // Determine chord type for this row
                val cellType = when (row) {
                    0 -> {
                        // Row 0 has dominant 7th chords or diminished chords
                        if (col == 3) "dim" else "7"
                    }
                    1 -> "Major" // Row 1: Major
                    2 -> "Minor" // Row 2: Minor
                    else -> "Major"
                }

                // Check if this chord matches one of our diatonic chords
                val diatonicMatch = diatonicList.find { it.first == cellRoot && it.second == cellType }
                val isDiatonic = diatonicMatch != null
                val degreeLabel = if (diatonicMatch != null) getDegreeLabel(diatonicMatch.third) else ""
                val isCompatible = isChordCompatibleWithScale(cellRoot, cellType)

                // Determine the harmonic function color code
                val functionType = if (diatonicMatch != null) {
                    when (selectedMode.value) {
                        "Major" -> {
                            when (diatonicMatch.third) {
                                0, 5, 2 -> "Tonic"      // I, vi, iii
                                3, 1 -> "Subdominant"  // IV, ii
                                4, 6 -> "Dominant"     // V, vii°
                                else -> "None"
                            }
                        }
                        "Minor" -> {
                            when (diatonicMatch.third) {
                                0, 2, 5 -> "Tonic"      // i, III, VI
                                3, 1 -> "Subdominant"  // iv, ii°
                                4, 6 -> "Dominant"     // v, VII
                                else -> "None"
                            }
                        }
                        else -> {
                            // General fallback
                            when (diatonicMatch.third) {
                                0, 5 -> "Tonic"
                                3, 1 -> "Subdominant"
                                4, 6 -> "Dominant"
                                else -> "None"
                            }
                        }
                    }
                } else {
                    "None"
                }

                cells.add(
                    GridCell(
                        row = row,
                        col = col,
                        root = cellRoot,
                        type = cellType,
                        isDiatonic = isDiatonic,
                        isCompatible = isCompatible,
                        degreeLabel = degreeLabel,
                        functionType = functionType
                    )
                )
            }
        }
        return cells
    }

    // --- SOUND PLAYBACK ACTIONS ---

    // Play a single chord in real-time
    fun playChord(root: String, type: String, voicing: String = "Root Position") {
        val notes = getChordNotes(root, type, voicing)
        val frequencies = notes.map { midiToFreq(it) }
        SynthEngine.playChord(frequencies, 800, activeVoice.value)
    }

    // Play single note in real-time
    fun playNoteRealtime(midiNote: Int) {
        val freq = midiToFreq(midiNote)
        SynthEngine.playNote(freq, 400, activeVoice.value)
    }

    private fun midiToFreq(midiNote: Int): Double {
        return 440.0 * Math.pow(2.0, (midiNote - 69) / 12.0)
    }

    // --- HELPER MUSIC THEORY ACTIONS ---

    fun getNoteNameFromMidi(midi: Int): String {
        val noteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val octave = (midi / 12) - 1
        val name = noteNames[midi % 12]
        return "$name$octave"
    }

    fun getScaleMidiNotes(): List<Pair<String, Int>> {
        val root = selectedRootKey.value
        val mode = selectedMode.value
        val rootOffset = rootOffsets[root] ?: 0
        val baseMidi = 60 + rootOffset // Base note of scale
        val intervals = getScaleIntervals(mode)
        return intervals.map { interval ->
            val midi = baseMidi + interval
            val noteIndex = (allRoots.indexOf(root) + interval) % 12
            val noteName = allRoots[noteIndex]
            noteName to midi
        }
    }

    fun playScaleSequence() {
        scalePlaybackJob?.cancel()
        scalePlaybackJob = viewModelScope.launch {
            val notes = getScaleMidiNotes()
            try {
                for (i in notes.indices) {
                    currentPlayingScaleNoteIndex.value = i
                    playNoteRealtime(notes[i].second)
                    delay(350) // 350ms per note
                }
            } finally {
                currentPlayingScaleNoteIndex.value = -1
            }
        }
    }

    // Get active/playing chord voicing information for grid visualization
    fun getActiveChordVoicingInfo(cellRoot: String, cellType: String): Pair<String, List<String>>? {
        val isCellPlaying = isPlaying.value && 
            currentPlayingIndex.value in progression.indices &&
            progression[currentPlayingIndex.value].root == cellRoot &&
            progression[currentPlayingIndex.value].type == cellType
            
        val isCellSelected = selectedChordEditIndex.value in progression.indices &&
            progression[selectedChordEditIndex.value].root == cellRoot &&
            progression[selectedChordEditIndex.value].type == cellType
            
        if (isCellPlaying || isCellSelected) {
            val activeChord = if (isCellPlaying) {
                progression[currentPlayingIndex.value]
            } else {
                progression[selectedChordEditIndex.value]
            }
            val midiNotes = getChordNotes(activeChord.root, activeChord.type, activeChord.voicing)
            val noteNames = midiNotes.map { getNoteNameFromMidi(it) }
            return activeChord.voicing to noteNames
        }
        return null
    }

    // Musically intelligent next chords suggestion engine
    fun getSmartSuggestions(): List<ChordItem> {
        val scaleRoot = selectedRootKey.value
        val mode = selectedMode.value
        val diatonicChords = getDiatonicChords()
        
        if (progression.isEmpty()) {
            val tonic = diatonicChords.find { it.third == 0 }
            val subdominant = diatonicChords.find { it.third == 3 }
            val dominant = diatonicChords.find { it.third == 4 }
            
            return listOfNotNull(
                tonic?.let { ChordItem(it.first, it.second) },
                subdominant?.let { ChordItem(it.first, it.second) },
                dominant?.let { ChordItem(it.first, it.second) }
            ).distinctBy { "${it.root}_${it.type}" }
        }
        
        val lastChord = progression.last()
        val lastRoot = lastChord.root
        val lastType = lastChord.type
        
        val lastDiatonicMatch = diatonicChords.find { it.first == lastRoot && it.second == lastType }
        val suggestions = mutableListOf<ChordItem>()
        
        if (lastDiatonicMatch != null) {
            val degree = lastDiatonicMatch.third
            when (degree) {
                0 -> { // I / i -> IV, V, vi
                    val iv = diatonicChords.find { it.third == 3 }
                    val v = diatonicChords.find { it.third == 4 }
                    val vi = diatonicChords.find { it.third == 5 }
                    iv?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    v?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    vi?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                1 -> { // ii / ii° -> V, I
                    val v = diatonicChords.find { it.third == 4 }
                    val i = diatonicChords.find { it.third == 0 }
                    v?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    i?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                2 -> { // iii / III -> vi, IV
                    val vi = diatonicChords.find { it.third == 5 }
                    val iv = diatonicChords.find { it.third == 3 }
                    vi?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    iv?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                3 -> { // IV / iv -> V, I, ii
                    val v = diatonicChords.find { it.third == 4 }
                    val i = diatonicChords.find { it.third == 0 }
                    val ii = diatonicChords.find { it.third == 1 }
                    v?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    i?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    ii?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                4 -> { // V / v -> I, vi
                    val i = diatonicChords.find { it.third == 0 }
                    val vi = diatonicChords.find { it.third == 5 }
                    i?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    vi?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                5 -> { // vi / VI -> ii, IV, I
                    val ii = diatonicChords.find { it.third == 1 }
                    val iv = diatonicChords.find { it.third == 3 }
                    val i = diatonicChords.find { it.third == 0 }
                    ii?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    iv?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    i?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
                6 -> { // vii° / VII -> I, iii
                    val i = diatonicChords.find { it.third == 0 }
                    val iii = diatonicChords.find { it.third == 2 }
                    i?.let { suggestions.add(ChordItem(it.first, it.second)) }
                    iii?.let { suggestions.add(ChordItem(it.first, it.second)) }
                }
            }
        } else {
            val rootIndex = allRoots.indexOf(lastRoot).takeIf { it != -1 } ?: 0
            val fourthUp = allRoots[(rootIndex + 5) % 12]
            val fifthUp = allRoots[(rootIndex + 7) % 12]
            
            val tonic = diatonicChords.find { it.third == 0 }
            suggestions.add(ChordItem(fourthUp, "Major"))
            suggestions.add(ChordItem(fifthUp, "Major"))
            tonic?.let { suggestions.add(ChordItem(it.first, it.second)) }
        }
        
        return suggestions.distinctBy { "${it.root}_${it.type}" }.take(4)
    }

    // --- TIMELINE EDITS ---

    fun addChordToProgression(root: String, type: String) {
        val newChord = ChordItem(root, type, 4)
        progression.add(newChord)
        selectedChordEditIndex.value = progression.lastIndex
        playChord(root, type)
    }

    fun removeChordFromProgression(index: Int) {
        if (index in progression.indices) {
            progression.removeAt(index)
            if (currentPlayingIndex.value == index) {
                currentPlayingIndex.value = -1
            }
            if (selectedChordEditIndex.value == index) {
                selectedChordEditIndex.value = -1
            } else if (selectedChordEditIndex.value > index) {
                selectedChordEditIndex.value--
            }
        }
    }

    fun updateChordDuration(index: Int, beats: Int) {
        if (index in progression.indices) {
            val old = progression[index]
            progression[index] = old.copy(durationBeats = beats)
        }
    }

    fun updateChordVoicing(index: Int, voicing: String) {
        if (index in progression.indices) {
            val old = progression[index]
            progression[index] = old.copy(voicing = voicing)
            playChord(old.root, old.type, voicing)
        }
    }

    fun clearProgression() {
        progression.clear()
        currentPlayingIndex.value = -1
        selectedChordEditIndex.value = -1
        stopPlayback()
    }

    // --- PLAYBACK CONTROL ENGINE ---

    fun togglePlayback() {
        if (isPlaying.value) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        if (progression.isEmpty()) return
        isPlaying.value = true
        playbackJob = viewModelScope.launch {
            try {
                var index = 0
                while (isPlaying.value) {
                    if (progression.isEmpty()) {
                        stopPlayback()
                        break
                    }
                    
                    // Loop around indices
                    if (index >= progression.size) {
                        if (isLooping.value) {
                            index = 0
                        } else {
                            stopPlayback()
                            break
                        }
                    }

                    currentPlayingIndex.value = index
                    val chord = progression[index]
                    
                    // Play synthesized chord in background
                    val durationMs = (chord.durationBeats * (60000.0 / tempoBpm.value)).toInt()
                    val notes = getChordNotes(chord.root, chord.type, chord.voicing)
                    val frequencies = notes.map { midiToFreq(it) }
                    
                    SynthEngine.playChord(frequencies, durationMs, activeVoice.value)
                    
                    // Delay for chord duration before playing the next chord
                    delay(durationMs.toLong())
                    
                    index++
                }
            } catch (e: Exception) {
                Log.e(TAG, "Playback error", e)
            } finally {
                currentPlayingIndex.value = -1
                isPlaying.value = false
            }
        }
    }

    fun stopPlayback() {
        isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        currentPlayingIndex.value = -1
        SynthEngine.stopAll()
    }

    fun setTempo(bpm: Int) {
        tempoBpm.value = bpm.coerceIn(40, 240)
    }

    fun setVoice(voice: SynthEngine.Voice) {
        activeVoice.value = voice
    }

    // --- DATABASE OPERATIONS ---

    fun saveProgression(title: String) {
        if (progression.isEmpty()) return
        val chordStr = progression.joinToString(",") { "${it.root}_${it.type}_${it.durationBeats}_${it.voicing}" }
        val titleClean = title.ifBlank { "Progression ${System.currentTimeMillis() % 1000}" }

        viewModelScope.launch {
            val dbItem = ChordProgression(
                title = titleClean,
                rootKey = selectedRootKey.value,
                mode = selectedMode.value,
                tempoBpm = tempoBpm.value,
                voice = activeVoice.value.name,
                chordsData = chordStr
            )
            repository.insert(dbItem)
        }
    }

    fun loadProgression(item: ChordProgression) {
        stopPlayback()
        selectedRootKey.value = item.rootKey
        selectedMode.value = item.mode
        tempoBpm.value = item.tempoBpm
        
        try {
            activeVoice.value = SynthEngine.Voice.valueOf(item.voice)
        } catch (e: Exception) {
            activeVoice.value = SynthEngine.Voice.RHODES
        }

        progression.clear()
        if (item.chordsData.isNotBlank()) {
            val chordTokens = item.chordsData.split(",")
            for (token in chordTokens) {
                val parts = token.split("_")
                if (parts.size >= 3) {
                    val root = parts[0]
                    val type = parts[1]
                    val beats = parts[2].toIntOrNull() ?: 4
                    val voicing = if (parts.size >= 4) parts[3] else "Root Position"
                    progression.add(ChordItem(root, type, beats, voicing))
                }
            }
        }
    }

    fun deleteProgression(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    // --- MIDI COMPILATION & EXPORT ---

    fun exportMidi(context: Context, filename: String): String? {
        if (progression.isEmpty()) return null
        
        // Compile progression into MidiChordEvents
        val midiEvents = progression.map { item ->
            val notes = getChordNotes(item.root, item.type, item.voicing)
            MidiChordEvent(notes, item.durationBeats)
        }

        val midiBytes = MidiWriter.generateMidiBytes(midiEvents, tempoBpm.value)
        val fileLabel = if (filename.endsWith(".mid")) filename else "$filename.mid"

        return try {
            val resolver = context.contentResolver
            val contentValues = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileLabel)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "audio/midi")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                }
            }
            
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(midiBytes)
                }
                "Saved to Downloads/$fileLabel"
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export MIDI to Downloads folder", e)
            null
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
    }
}
