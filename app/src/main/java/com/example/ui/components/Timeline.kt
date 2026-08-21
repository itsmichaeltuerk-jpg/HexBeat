package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ChordItem
import com.example.ui.HexChordViewModel
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonRose

@Composable
fun Timeline(
    viewModel: HexChordViewModel,
    modifier: Modifier = Modifier
) {
    val chords = viewModel.progression
    val isPlaying by viewModel.isPlaying
    val currentIdx by viewModel.currentPlayingIndex
    val isLooping by viewModel.isLooping
    val selectedEditIdx by viewModel.selectedChordEditIndex

    val listState = rememberLazyListState()

    // Auto-scroll list to follow the active playhead chord card
    LaunchedEffect(currentIdx) {
        if (currentIdx in chords.indices) {
            listState.animateScrollToItem(currentIdx)
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Title & Clear Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "COMPOSITION TIMELINE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${chords.size} ${if (chords.size == 1) "chord" else "chords"})",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }

                if (chords.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.clearProgression() },
                        modifier = Modifier.size(24.dp).testTag("clear_progression_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear progression",
                            tint = NeonRose,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Scrollable Timeline Cards Row
            if (chords.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Timeline is empty.\nTap chords on the grid above to add them!",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.4f),
                        lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyRow(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(115.dp)
                        .testTag("timeline_list"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    itemsIndexed(chords) { index, chord ->
                        TimelineChordCard(
                            chord = chord,
                            isActive = index == currentIdx,
                            isSelected = index == selectedEditIdx,
                            onClick = {
                                viewModel.selectedChordEditIndex.value = index
                                viewModel.playChord(chord.root, chord.type, chord.voicing)
                            },
                            onDelete = {
                                viewModel.removeChordFromProgression(index)
                            },
                            onBeatsChanged = { beats ->
                                viewModel.updateChordDuration(index, beats)
                            },
                            modifier = Modifier.testTag("timeline_card_$index")
                        )
                    }
                }
            }

            // --- Chord Voicing Editor Panel ---
            if (selectedEditIdx in chords.indices) {
                val selectedChord = chords[selectedEditIdx]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CHORD VOICING EDITOR: ${selectedChord.getDisplayName()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            IconButton(
                                onClick = { viewModel.selectedChordEditIndex.value = -1 },
                                modifier = Modifier.size(18.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Close editor",
                                    tint = Color.White.copy(alpha = 0.4f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        // Voicings Options Row
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            val voicingOptions = listOf(
                                "Root Position",
                                "First Inversion",
                                "Second Inversion",
                                "Close Voicing",
                                "Open Voicing"
                            )
                            itemsIndexed(voicingOptions) { _, voicing ->
                                val isSelected = selectedChord.voicing == voicing
                                Button(
                                    onClick = {
                                        viewModel.updateChordVoicing(selectedEditIdx, voicing)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.8f)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text(
                                        text = voicing,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Transport Control Bar (Play, Stop, Loop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Play and Stop Button Dock
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { viewModel.togglePlayback() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isPlaying) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .width(110.dp)
                            .testTag("play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPlaying) "Pause" else "Play",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isPlaying || currentIdx != -1) {
                        IconButton(
                            onClick = { viewModel.stopPlayback() },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Loop Switch Toggle
                OutlinedIconToggleButton(
                    checked = isLooping,
                    onCheckedChange = { viewModel.isLooping.value = it },
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isLooping) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("loop_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Loop,
                            contentDescription = "Looping",
                            tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Loop",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineChordCard(
    chord: ChordItem,
    isActive: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onBeatsChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else if (isSelected) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        },
        animationSpec = tween(durationMillis = 200)
    )

    val borderThickness by animateDpAsState(
        targetValue = if (isActive || isSelected) 2.5.dp else 1.dp
    )

    Surface(
        modifier = modifier
            .width(86.dp)
            .height(105.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else if (isSelected) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(borderThickness, borderColor),
        tonalElevation = if (isActive || isSelected) 6.dp else 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Delete small button at top right
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(22.dp)
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .testTag("delete_chord")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete chord",
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(12.dp)
                )
            }

            // Clickable content Area
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onClick)
                    .padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(2.dp))
                
                // Chord Label
                Text(
                    text = chord.getDisplayName(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )

                // Voicing subtitle label
                Text(
                    text = when (chord.voicing) {
                        "Root Position" -> "Root"
                        "First Inversion" -> "1st Inv"
                        "Second Inversion" -> "2nd Inv"
                        "Close Voicing" -> "Close"
                        "Open Voicing" -> "Open"
                        else -> "Root"
                    },
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive || isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(bottom = 2.dp)
                )

                // Beats Selector Custom Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val beatsOptions = listOf(1, 2, 4)
                    beatsOptions.forEach { b ->
                        val isSelectedBeat = chord.durationBeats == b
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(20.dp)
                                .clickable { onBeatsChanged(b) },
                            shape = RoundedCornerShape(4.dp),
                            color = if (isSelectedBeat) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                            } else {
                                Color.White.copy(alpha = 0.05f)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                  Text(
                                      text = "${b}x",
                                      fontSize = 9.sp,
                                      fontWeight = FontWeight.Bold,
                                      color = if (isSelectedBeat) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.5f)
                                  )
                            }
                        }
                        if (b != 4) Spacer(modifier = Modifier.width(2.dp))
                    }
                }
            }
        }
    }
}
