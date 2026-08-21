package com.example.ui.songdice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SongDiceViewModel : ViewModel() {
    private val _isGenerating = MutableStateFlow(false)
    val isGenerating = _isGenerating.asStateFlow()

    private val _generationStatus = MutableStateFlow("Ready to Roll!")
    val generationStatus = _generationStatus.asStateFlow()

    fun rollSong(context: android.content.Context, onResult: (android.net.Uri?) -> Unit) {
        if (_isGenerating.value) return
        _isGenerating.value = true
        _generationStatus.value = "Rolling the Dice..."
        
        viewModelScope.launch {
            _generationStatus.value = "Generating MIDI & Audio..."
            val zipUri = SongDiceGenerator.generateSongAndExport(context)
            _isGenerating.value = false
            _generationStatus.value = if (zipUri != null) "Generation Complete!" else "Failed to Generate."
            onResult(zipUri)
        }
    }
}
