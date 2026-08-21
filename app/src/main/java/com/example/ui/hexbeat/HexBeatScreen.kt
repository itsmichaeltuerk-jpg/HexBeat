package com.example.ui.hexbeat

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.HexPattern

@Composable
fun HexBeatScreen(
    modifier: Modifier = Modifier,
    viewModel: HexBeatViewModel = viewModel()
) {
    val context = LocalContext.current
    var isBottomPanelOpen by remember { mutableStateOf(false) }

    val activeId by viewModel.activeId
    val songMode by viewModel.songMode
    val arrangement = viewModel.arrangement
    val arrangementIdx by viewModel.arrangementIdx
    val selectedKit by viewModel.selectedKit
    val tempoBpm by viewModel.tempoBpm
    val savedPatterns by viewModel.savedPatterns.collectAsState()

    var showSaveDialog by remember { mutableStateOf(false) }
    var savePatternName by remember { mutableStateOf("") }

    var showLibraryDialog by remember { mutableStateOf(false) }
    var isExportingWav by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF010103))
    ) {
        // Main Kinetic Canvas Grid
        HexBeatGrid(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize()
        )

        // HUD Overlay info top-right
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "HEXBEAT v10.5",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = Color.White.copy(alpha = 0.35f),
                letterSpacing = 2.sp
            )
            Text(
                text = "PATTERN [$activeId]",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00FF88).copy(alpha = 0.6f)
            )
        }

        // Top Overlay Menu (Kits, Presets, BPM, Save, Library, Export)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Kits Dropdown
            var kitDropdownExpanded by remember { mutableStateOf(false) }
            Box {
                Button(
                    onClick = { kitDropdownExpanded = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, Color(0xFF00FF88).copy(alpha = 0.3f)),
                    modifier = Modifier.testTag("button_kit_dropdown")
                ) {
                    Text("KIT: ${selectedKit.displayName}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00FF88))
                }
                DropdownMenu(
                    expanded = kitDropdownExpanded,
                    onDismissRequest = { kitDropdownExpanded = false },
                    modifier = Modifier.background(Color(0xFF141420))
                ) {
                    KitType.values().forEach { kit ->
                        DropdownMenuItem(
                            text = { Text(kit.displayName, color = if (kit == selectedKit) Color(0xFF00FF88) else Color.White, fontSize = 11.sp) },
                            onClick = {
                                viewModel.setKit(kit)
                                kitDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Presets Dropdown
            var presetDropdownExpanded by remember { mutableStateOf(false) }
            Box {
                Button(
                    onClick = { presetDropdownExpanded = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.3f)),
                    modifier = Modifier.testTag("button_preset_dropdown")
                ) {
                    Text("PRESETS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Cyan)
                }
                DropdownMenu(
                    expanded = presetDropdownExpanded,
                    onDismissRequest = { presetDropdownExpanded = false },
                    modifier = Modifier.background(Color(0xFF141420))
                ) {
                    HexBeatConstants.PRESETS.keys.forEach { presetName ->
                        DropdownMenuItem(
                            text = { Text(presetName, color = Color.White, fontSize = 11.sp) },
                            onClick = {
                                viewModel.loadPreset(presetName)
                                presetDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // BPM Input
            OutlinedTextField(
                value = tempoBpm.toString(),
                onValueChange = { str ->
                    val newBpm = str.toIntOrNull() ?: tempoBpm
                    viewModel.setBpm(newBpm)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.Yellow,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedContainerColor = Color.Black.copy(alpha = 0.5f),
                    unfocusedContainerColor = Color.Black.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .width(60.dp)
                    .height(40.dp)
                    .testTag("input_tempo_bpm")
            )

            // Save Pattern Button
            Button(
                onClick = {
                    savePatternName = "Pattern $activeId"
                    showSaveDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FF88).copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, Color(0xFF00FF88).copy(alpha = 0.4f)),
                modifier = Modifier.testTag("button_save_pattern")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = Color(0xFF00FF88), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("SAVE", color = Color(0xFF00FF88), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            // Saved Library Button
            Button(
                onClick = { showLibraryDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                modifier = Modifier.testTag("button_library")
            ) {
                Icon(Icons.Default.FolderSpecial, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("LIBRARY (${savedPatterns.size})", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            // Export WAV Audio Button
            Button(
                onClick = {
                    isExportingWav = true
                    viewModel.exportWavAudio(context, "HexBeat_Track") { file ->
                        isExportingWav = false
                        if (file != null) {
                            Toast.makeText(context, "WAV audio exported successfully!", Toast.LENGTH_SHORT).show()
                            WavExporter.shareWavFile(context, file)
                        } else {
                            Toast.makeText(context, "Failed to export audio", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !isExportingWav,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9900).copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, Color(0xFFFF9900).copy(alpha = 0.4f)),
                modifier = Modifier.testTag("button_export_wav")
            ) {
                if (isExportingWav) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color(0xFFFF9900), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFFFF9900), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("EXPORT WAV", color = Color(0xFFFF9900), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Clear Matrix Button
            Button(
                onClick = { viewModel.clearMatrix() },
                colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, Color.Red.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("button_clear_matrix")
            ) {
                Text("CLEAR", color = Color.Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            IconButton(
                onClick = { isBottomPanelOpen = !isBottomPanelOpen },
                modifier = Modifier
                    .size(44.dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .testTag("button_open_arranger")
            ) {
                Icon(
                    imageVector = if (isBottomPanelOpen) Icons.Default.KeyboardArrowDown else Icons.Default.GridView,
                    contentDescription = "Arranger",
                    tint = Color.White
                )
            }
        }

        // Bottom Arranger Drawer
        AnimatedVisibility(
            visible = isBottomPanelOpen,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                color = Color(0xF308080E),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { viewModel.toggleSongMode() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (songMode) Color.White else Color.Black,
                                    contentColor = if (songMode) Color.Black else Color.Gray
                                ),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = if (songMode) "PLAYING: TIMELINE" else "PLAYING: MANUAL",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        IconButton(onClick = { isBottomPanelOpen = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    // Arrangement Timeline Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        arrangement.forEachIndexed { i, pId ->
                            val isActiveTile = songMode && arrangementIdx % arrangement.size == i
                            val isSelectedPattern = !songMode && activeId == pId

                            Box(modifier = Modifier.size(48.dp)) {
                                Card(
                                    onClick = {
                                        viewModel.setActivePattern(pId)
                                    },
                                    colors = CardDefaults.cardColors(
                                        containerColor = when {
                                            isActiveTile -> Color.White
                                            isSelectedPattern -> Color(0xFF00FF88)
                                            else -> Color(0xFF141420)
                                        }
                                    ),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = pId,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.sp,
                                            color = if (isActiveTile || isSelectedPattern) Color.Black else Color.White
                                        )
                                    }
                                }

                                // Delete x tag
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .background(Color.Red, CircleShape)
                                        .clickable { viewModel.removeFromArrangement(i) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("×", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Add buttons for A, B, C, D
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            listOf("A", "B", "C", "D").forEach { p ->
                                IconButton(
                                    onClick = { viewModel.addToArrangement(p) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        Text(p, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SAVE PATTERN DIALOG
        if (showSaveDialog) {
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                title = { Text("Save Hex Rhythm Pattern", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Enter a name for your saved hex rhythm:", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                        OutlinedTextField(
                            value = savePatternName,
                            onValueChange = { savePatternName = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF00FF88),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                focusedContainerColor = Color(0xFF141420),
                                unfocusedContainerColor = Color(0xFF141420)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("input_save_pattern_name")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.savePatternToDatabase(savePatternName) {
                                Toast.makeText(context, "Saved to Pattern Library", Toast.LENGTH_SHORT).show()
                            }
                            showSaveDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FF88), contentColor = Color.Black)
                    ) {
                        Text("Save Pattern", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.6f))
                    }
                },
                containerColor = Color(0xFF0F0F18)
            )
        }

        // SAVED PATTERNS LIBRARY DIALOG
        if (showLibraryDialog) {
            AlertDialog(
                onDismissRequest = { showLibraryDialog = false },
                title = { Text("Saved Hex Patterns", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = {
                    if (savedPatterns.isEmpty()) {
                        Text("No saved patterns yet. Save your rhythm using the SAVE button!", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(savedPatterns) { item ->
                                SavedPatternCard(
                                    pattern = item,
                                    onLoad = {
                                        viewModel.loadSavedPattern(item)
                                        Toast.makeText(context, "Loaded '${item.name}'", Toast.LENGTH_SHORT).show()
                                        showLibraryDialog = false
                                    },
                                    onDelete = {
                                        viewModel.deleteSavedPattern(item.id)
                                    }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLibraryDialog = false }) {
                        Text("Close", color = Color(0xFF00FF88), fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = Color(0xFF0F0F18)
            )
        }
    }
}

@Composable
private fun SavedPatternCard(
    pattern: HexPattern,
    onLoad: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF181826)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pattern.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Kit: ${pattern.kitName} • ${pattern.bpm} BPM",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onLoad,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FF88).copy(alpha = 0.2f)),
                    border = BorderStroke(1.dp, Color(0xFF00FF88).copy(alpha = 0.5f))
                ) {
                    Text("LOAD", color = Color(0xFF00FF88), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
