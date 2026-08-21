package com.example.ui.songdice

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SongDiceScreen(
    modifier: Modifier = Modifier,
    viewModel: SongDiceViewModel = viewModel()
) {
    val context = LocalContext.current
    val isGenerating by viewModel.isGenerating.collectAsState()
    val status by viewModel.generationStatus.collectAsState()
    var generatedUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { destUri ->
        if (destUri != null && generatedUri != null) {
            coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(generatedUri!!)?.use { input ->
                            context.contentResolver.openOutputStream(destUri)?.use { output ->
                                input.copyTo(output)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .background(Color(0xFF08080C))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "🎲 SONG DICE",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFFFF00FF),
            letterSpacing = 2.sp
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Automated workflow that generates multi-track MIDI arrangements, synthesized audio, piano chord lead sheets, and optimized prompts for AI music engines.",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        
        Spacer(modifier = Modifier.height(48.dp))
        
        Box(
            modifier = Modifier
                .size(240.dp)
                .clip(RoundedCornerShape(60.dp))
                .background(if (isGenerating) Color(0xFFFF00FF).copy(alpha = 0.3f) else Color(0xFF1A1A24))
                .clickable(enabled = !isGenerating) {
                    generatedUri = null
                    viewModel.rollSong(context) { uri ->
                        generatedUri = uri
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val infiniteTransition = rememberInfiniteTransition()
            val rotation by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = if (isGenerating) 360f else 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
            
            Text(
                text = "🎲",
                fontSize = 100.sp,
                modifier = Modifier.graphicsLayer {
                    rotationZ = rotation
                }
            )
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = status,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (isGenerating) Color(0xFFFF00FF) else Color.White
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        if (generatedUri != null && !isGenerating) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = {
                        createDocumentLauncher.launch("SongDice_Output_${System.currentTimeMillis()}.zip")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FF88))
                ) {
                    Text("Save to Device", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                
                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, generatedUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Song Dice Output"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF00FF))
                ) {
                    Text("Share / Drive", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Text(
            text = "Outputs a ZIP containing: .mid, .wav, LeadSheet.txt, AIPrompt.txt",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.4f)
        )
    }
}
