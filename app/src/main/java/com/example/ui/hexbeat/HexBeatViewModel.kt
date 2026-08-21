package com.example.ui.hexbeat

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.HexPattern
import com.example.data.HexPatternRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HexBeatViewModel(application: Application) : AndroidViewModel(application) {
    val audioEngine = HexBeatAudioEngine()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val repository: HexPatternRepository

    val savedPatterns: StateFlow<List<HexPattern>>

    // Patterns Map
    var patterns = mutableStateOf<Map<String, PatternData>>(HexBeatConstants.defaultPatterns())
        private set

    var activeId = mutableStateOf("A")
        private set

    var tempoBpm = mutableStateOf(128)
        private set

    var isPlaying = mutableStateOf(false)
        private set

    var songMode = mutableStateOf(false)
        private set

    val arrangement = mutableStateListOf("A", "B", "A", "B")

    var arrangementIdx = mutableStateOf(0)
        private set

    var selectedKit = mutableStateOf(KitType.VINTAGE_808)
        private set

    var currentStep = mutableStateOf(0)
        private set

    // Visual queue for active hits (used by Canvas renderer)
    private val _visualQueue = MutableStateFlow<List<VisualHitEvent>>(emptyList())
    val visualQueue: StateFlow<List<VisualHitEvent>> = _visualQueue.asStateFlow()

    private var sequencerThread: Thread? = null

    init {
        val dao = AppDatabase.getDatabase(application).hexPatternDao()
        repository = HexPatternRepository(dao)

        savedPatterns = repository.allPatterns.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        audioEngine.start()
    }

    fun setBpm(bpm: Int) {
        tempoBpm.value = bpm.coerceIn(40, 240)
    }

    fun setKit(kit: KitType) {
        selectedKit.value = kit
        audioEngine.currentKit = kit
    }

    fun setActivePattern(id: String) {
        if (id in listOf("A", "B", "C", "D")) {
            activeId.value = id
        }
    }

    fun toggleSongMode() {
        songMode.value = !songMode.value
        if (songMode.value) {
            arrangementIdx.value = 0
        }
    }

    fun addToArrangement(patternId: String) {
        arrangement.add(patternId)
    }

    fun removeFromArrangement(index: Int) {
        if (index in arrangement.indices) {
            arrangement.removeAt(index)
            if (arrangementIdx.value >= arrangement.size) {
                arrangementIdx.value = maxOf(0, arrangement.size - 1)
            }
        }
    }

    fun loadPreset(presetName: String) {
        val presetHexes = HexBeatConstants.PRESETS[presetName] ?: return
        val currentPatId = activeId.value
        val updated = patterns.value.toMutableMap()
        updated[currentPatId] = HexBeatConstants.createPattern(currentPatId, presetHexes)
        patterns.value = updated
    }

    fun clearMatrix() {
        val currentPatId = activeId.value
        val updated = patterns.value.toMutableMap()
        updated[currentPatId] = HexBeatConstants.createPattern(currentPatId)
        patterns.value = updated
    }

    fun toggleStepBit(trackIdx: Int, stepIdx: Int) {
        val patId = activeId.value
        val currentPat = patterns.value[patId] ?: return
        if (trackIdx !in currentPat.tracks.indices) return

        val currentHex = currentPat.tracks[trackIdx]
        val updatedHex = HexBeatConstants.toggleBit(currentHex, stepIdx)

        val newTracks = currentPat.tracks.toMutableList()
        newTracks[trackIdx] = updatedHex

        val updatedPat = currentPat.copy(tracks = newTracks)
        val newMap = patterns.value.toMutableMap()
        newMap[patId] = updatedPat
        patterns.value = newMap
    }

    fun savePatternToDatabase(name: String, onSaved: () -> Unit = {}) {
        val currentPat = patterns.value[activeId.value] ?: return
        val hex0 = currentPat.tracks.getOrElse(0) { "0000" }
        val hex1 = currentPat.tracks.getOrElse(1) { "0000" }
        val hex2 = currentPat.tracks.getOrElse(2) { "0000" }
        val hex3 = currentPat.tracks.getOrElse(3) { "0000" }

        val entity = HexPattern(
            name = name.ifBlank { "Pattern ${activeId.value}" },
            kitName = selectedKit.value.name,
            bpm = tempoBpm.value,
            track0Hex = hex0,
            track1Hex = hex1,
            track2Hex = hex2,
            track3Hex = hex3,
            arrangement = arrangement.joinToString(",")
        )

        viewModelScope.launch(Dispatchers.IO) {
            repository.savePattern(entity)
            mainHandler.post { onSaved() }
        }
    }

    fun deleteSavedPattern(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePattern(id)
        }
    }

    fun loadSavedPattern(saved: HexPattern) {
        val kit = KitType.values().find { it.name == saved.kitName } ?: KitType.VINTAGE_808
        setKit(kit)
        setBpm(saved.bpm)

        val currentPatId = activeId.value
        val tracks = listOf(saved.track0Hex, saved.track1Hex, saved.track2Hex, saved.track3Hex)

        val updatedMap = patterns.value.toMutableMap()
        updatedMap[currentPatId] = HexBeatConstants.createPattern(currentPatId, tracks)
        patterns.value = updatedMap

        if (saved.arrangement.isNotBlank()) {
            arrangement.clear()
            saved.arrangement.split(",").filter { it.isNotBlank() }.forEach {
                arrangement.add(it)
            }
        }
    }

    fun exportWavAudio(context: Context, name: String, onComplete: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = WavExporter.exportToWav(
                context = context,
                patternName = name,
                kitType = selectedKit.value,
                bpm = tempoBpm.value,
                patterns = patterns.value,
                arrangement = arrangement
            )
            mainHandler.post { onComplete(file) }
        }
    }

    fun togglePlayback() {
        if (isPlaying.value) {
            stopSequencer()
        } else {
            startSequencer()
        }
    }

    private fun startSequencer() {
        if (isPlaying.value) return
        isPlaying.value = true
        audioEngine.currentKit = selectedKit.value

        sequencerThread = Thread {
            var step = 0
            var nextStepNanos = System.nanoTime()
            while (isPlaying.value) {
                val currentStepVal = step

                // Get current active pattern data
                val activePatternId = if (songMode.value && arrangement.isNotEmpty()) {
                    arrangement[arrangementIdx.value % arrangement.size]
                } else {
                    activeId.value
                }

                val pattern = patterns.value[activePatternId]
                if (pattern != null) {
                    val nowMs = System.currentTimeMillis()
                    val newHits = mutableListOf<VisualHitEvent>()

                    for (t in 0 until 4) {
                        if (t < pattern.tracks.size && HexBeatConstants.isBitActive(pattern.tracks[t], step)) {
                            val edit = pattern.edits.getOrNull(t)?.get(step) ?: MicroEditData()
                            // High priority immediate audio trigger
                            audioEngine.triggerTrack(t, edit)
                            newHits.add(
                                VisualHitEvent(
                                    trackIdx = t,
                                    stepIdx = step,
                                    scheduledTimeMs = nowMs,
                                    velocity = edit.vel
                                )
                            )
                        }
                    }

                    // Post UI state changes to Main Thread to avoid Compose Snapshot thrashing
                    mainHandler.post {
                        currentStep.value = currentStepVal
                        if (newHits.isNotEmpty()) {
                            val currentQueue = _visualQueue.value.filter { nowMs - it.scheduledTimeMs < 200 }
                            _visualQueue.value = (currentQueue + newHits).takeLast(6)
                        }
                    }
                } else {
                    mainHandler.post {
                        currentStep.value = currentStepVal
                    }
                }

                // Calculate next step timing in nanoseconds
                val stepDelayNs = (60_000_000_000L / tempoBpm.value.coerceIn(40, 300)) / 4
                nextStepNanos += stepDelayNs

                val nowNanos = System.nanoTime()
                if (nextStepNanos < nowNanos - stepDelayNs) {
                    nextStepNanos = nowNanos + stepDelayNs
                }

                val delayMs = (nextStepNanos - nowNanos) / 1_000_000L
                if (delayMs > 0) {
                    try {
                        Thread.sleep(delayMs)
                    } catch (e: InterruptedException) {
                        break
                    }
                }

                step = (step + 1) % 16

                // Advance song mode arrangement step wrapped
                if (step == 0 && songMode.value && arrangement.isNotEmpty()) {
                    mainHandler.post {
                        arrangementIdx.value = (arrangementIdx.value + 1) % arrangement.size
                    }
                }
            }
        }.apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stopSequencer() {
        isPlaying.value = false
        sequencerThread?.interrupt()
        sequencerThread = null
        mainHandler.post {
            currentStep.value = 0
            _visualQueue.value = emptyList()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSequencer()
        audioEngine.stop()
    }
}
