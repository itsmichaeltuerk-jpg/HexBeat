package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import com.example.ui.hexbeat.HexBeatScreen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.HexChordViewModel
import com.example.ui.components.ControlPanel
import com.example.ui.components.HexGrid
import com.example.ui.components.LibraryList
import com.example.ui.components.Timeline
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NeonCyan

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                var selectedTab by remember { mutableIntStateOf(1) } // Default to HexBeat

                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("main_scaffold"),
                    topBar = {
                        AppHeader(
                            selectedTab = selectedTab,
                            onTabSelected = { selectedTab = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .safeDrawingPadding()
                    ) {
                        if (selectedTab == 0) {
                            MainScreenContent(modifier = Modifier.fillMaxSize())
                        } else if (selectedTab == 1) {
                            HexBeatScreen(modifier = Modifier.fillMaxSize())
                        } else {
                            com.example.ui.songdice.SongDiceScreen(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppHeader(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.testTag("app_logo_icon")
                    )
                    Text(
                        text = "HexStudio",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 1.sp,
                        color = Color.White
                    )
                    Text(
                        text = "PRO",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.extraSmall)
                            .padding(horizontal = 4.composePaddingDp, vertical = 2.composePaddingDp)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = Color.White
            ),
            actions = {
                Row(
                    modifier = Modifier.padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedTab == 0) "Tonnetz Chord Sandbox" else if (selectedTab == 1) "16-Step Hex Sequencer" else "AI Song & Workflow Generator",
                        fontSize = 11.sp,
                        color = NeonCyan.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            modifier = Modifier.testTag("top_app_bar")
        )

        // Module Tabs (HexChord vs HexBeat vs SongDice)
        androidx.compose.material3.ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF0C0C14),
            contentColor = Color.White,
            edgePadding = 0.dp,
            modifier = Modifier.fillMaxWidth().testTag("app_module_tabs")
        ) {
            androidx.compose.material3.Tab(
                selected = selectedTab == 0,
                onClick = { onTabSelected(0) },
                text = {
                    Text(
                        text = "🎹 HEXCHORD",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selectedTab == 0) NeonCyan else Color.White.copy(alpha = 0.5f)
                    )
                }
            )
            androidx.compose.material3.Tab(
                selected = selectedTab == 1,
                onClick = { onTabSelected(1) },
                text = {
                    Text(
                        text = "🥁 HEXBEAT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selectedTab == 1) Color(0xFF00FF88) else Color.White.copy(alpha = 0.5f)
                    )
                }
            )
            androidx.compose.material3.Tab(
                selected = selectedTab == 2,
                onClick = { onTabSelected(2) },
                text = {
                    Text(
                        text = "🎲 SONG DICE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selectedTab == 2) Color(0xFFFF00FF) else Color.White.copy(alpha = 0.5f)
                    )
                }
            )
        }
    }
}

@Composable
fun MainScreenContent(
    modifier: Modifier = Modifier,
    viewModel: HexChordViewModel = viewModel()
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        val isWideScreen = maxWidth > 720.dp

        if (isWideScreen) {
            // Tablet / Desktop Canonical Dual-Pane Layout
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left Column: Interactive Hexagonal Grid Palette
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.015f))
                    ) {
                        HexGrid(viewModel = viewModel)
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    HelpBanner(modifier = Modifier.padding(horizontal = 4.dp))
                }

                // Right Column: Progression timeline, control panel, database list
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartSuggestionSection(viewModel = viewModel)
                    Timeline(viewModel = viewModel)
                    ControlPanel(viewModel = viewModel)
                    LibraryList(viewModel = viewModel)
                }
            }
        } else {
            // Phone / Compact Vertical Scrolling Layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HexGrid(viewModel = viewModel)
                SmartSuggestionSection(viewModel = viewModel)
                Timeline(viewModel = viewModel)
                ControlPanel(viewModel = viewModel)
                LibraryList(viewModel = viewModel)
                HelpBanner(modifier = Modifier.padding(bottom = 16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartSuggestionSection(viewModel: HexChordViewModel) {
    val suggestions = viewModel.getSmartSuggestions()
    if (suggestions.isNotEmpty()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✨ SMART NEXT CHORD SUGGESTIONS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Click to append",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        Button(
                            onClick = {
                                viewModel.addChordToProgression(suggestion.root, suggestion.type)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("suggested_chord_${suggestion.root}_${suggestion.type}")
                        ) {
                            Text(
                                text = "+ ${suggestion.getDisplayName()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelpBanner(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.testTag("help_icon")
            )
            Text(
                text = "Chord progression helper uses the Circle of Fifths horizontally. Hover or trace neighboring hexagons to compose harmonically compatible songs.",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.6f),
                lineHeight = 16.sp
            )
        }
    }
}

// Simple integer extension to solve padding in Compose
private val Int.composePaddingDp: androidx.compose.ui.unit.Dp
    get() = this.dp
