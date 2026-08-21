package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.HexChordViewModel
import com.example.ui.theme.HarmonicDominant
import com.example.ui.theme.HarmonicNeutral
import com.example.ui.theme.HarmonicSubdominant
import com.example.ui.theme.HarmonicTonic
import com.example.ui.theme.NeonCyan

// Custom flat-topped hexagon shape
class HexagonShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path().apply {
            moveTo(size.width * 0.25f, 0f)
            lineTo(size.width * 0.75f, 0f)
            lineTo(size.width, size.height * 0.5f)
            lineTo(size.width * 0.75f, size.height)
            lineTo(size.width * 0.25f, size.height)
            lineTo(0f, size.height * 0.5f)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun HexGrid(
    viewModel: HexChordViewModel,
    modifier: Modifier = Modifier
) {
    val cells = viewModel.getGridCells()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "CHORD TONNETZ PALETTE",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val gridWidth = maxWidth
            // Dynamic scale: fit 5 columns plus 0.5 offset of honeycomb
            val hexSize = (gridWidth / 5.5f).coerceIn(48.dp, 82.dp)
            val hexWidth = hexSize
            val hexHeight = hexSize * 0.95f
            
            // Step distances for interlocking geometry
            val xStep = hexWidth * 0.98f
            val yStep = hexHeight * 0.84f

            // Calculate overall grid size
            val gridHeight = (yStep * 3) + (hexHeight * 0.16f)

            val suggestions = viewModel.getSmartSuggestions()

            Box(
                modifier = Modifier
                    .size(width = gridWidth, height = gridHeight)
            ) {
                cells.forEach { cell ->
                    // Honeycomb row offset logic
                    // Interlocking offset for Row 1
                    val xOffset = if (cell.row == 1) {
                        (cell.col * xStep.value) + (xStep.value * 0.5f)
                    } else {
                        (cell.col * xStep.value) + (xStep.value * 0.25f)
                    }
                    val yOffset = cell.row * yStep.value

                    val isSuggested = suggestions.any { it.root == cell.root && it.type == cell.type }
                    val activeVoicingInfo = viewModel.getActiveChordVoicingInfo(cell.root, cell.type)

                    HexCell(
                        cell = cell,
                        widthDp = hexWidth.value,
                        heightDp = hexHeight.value,
                        isSuggested = isSuggested,
                        activeVoicingInfo = activeVoicingInfo,
                        modifier = Modifier
                            .offset(x = xOffset.dp, y = yOffset.dp)
                            .testTag("hex_cell_${cell.root}_${cell.type}"),
                        onClick = {
                            val activeIndex = viewModel.selectedChordEditIndex.value
                            val voicing = if (activeIndex in viewModel.progression.indices && 
                                              viewModel.progression[activeIndex].root == cell.root && 
                                              viewModel.progression[activeIndex].type == cell.type) {
                                viewModel.progression[activeIndex].voicing
                            } else {
                                "Root Position"
                            }
                            viewModel.playChord(cell.root, cell.type, voicing)
                        },
                        onAddToProgression = {
                            viewModel.addChordToProgression(cell.root, cell.type)
                        }
                    )
                }
            }
        }
        
        Text(
            text = "💡 Tap hex to hear chord • Double tap / Long press to add to timeline",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HexCell(
    cell: HexChordViewModel.GridCell,
    widthDp: Float,
    heightDp: Float,
    isSuggested: Boolean,
    activeVoicingInfo: Pair<String, List<String>>?,
    onClick: () -> Unit,
    onAddToProgression: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCellActive = activeVoicingInfo != null

    // Determine visual colors
    val borderStrokeColor = if (isCellActive) {
        MaterialTheme.colorScheme.primary
    } else {
        when (cell.functionType) {
            "Tonic" -> HarmonicTonic
            "Subdominant" -> HarmonicSubdominant
            "Dominant" -> HarmonicRoseHighlight()
            else -> HarmonicNeutral.copy(alpha = 0.5f)
        }
    }

    val backgroundColor = if (isCellActive) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    } else {
        when (cell.functionType) {
            "Tonic" -> HarmonicTonic.copy(alpha = 0.12f)
            "Subdominant" -> HarmonicSubdominant.copy(alpha = 0.12f)
            "Dominant" -> HarmonicRoseHighlight().copy(alpha = 0.12f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        }
    }

    val labelColor = when (cell.functionType) {
        "Tonic" -> HarmonicTonic
        "Subdominant" -> HarmonicSubdominant
        "Dominant" -> HarmonicRoseHighlight()
        else -> Color.White.copy(alpha = 0.7f)
    }

    val borderThickness = if (isCellActive) 3.dp else if (cell.isDiatonic) 2.dp else 1.dp
    val scale = if (isCellActive) 1.08f else if (isSuggested) 1.03f else 1.0f
    val cellAlpha = if (isCellActive) 1.0f else if (cell.isCompatible) 1.0f else 0.35f

    Surface(
        modifier = modifier
            .size(width = widthDp.dp, height = heightDp.dp)
            .scale(scale)
            .alpha(cellAlpha)
            .clip(HexagonShape())
            .combinedClickable(
                onClick = onClick,
                onLongClick = onAddToProgression,
                onDoubleClick = onAddToProgression
            ),
        color = backgroundColor,
        border = BorderStroke(borderThickness, borderStrokeColor),
        tonalElevation = if (cell.isDiatonic || isCellActive) 6.dp else 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // Suggestion Badge (Rose Highlight Star at top)
            if (isSuggested && !isCellActive) {
                Text(
                    text = "★",
                    fontSize = (widthDp * 0.16f).sp,
                    fontWeight = FontWeight.Bold,
                    color = HarmonicRoseHighlight(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                // Chord root symbol
                Text(
                    text = cell.root,
                    fontSize = (widthDp * 0.26f).sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                // Chord extension type (m, 7, dim)
                val typeLabel = when (cell.type) {
                    "Minor" -> "m"
                    "7" -> "7"
                    "dim" -> "dim"
                    else -> ""
                }
                
                Text(
                    text = typeLabel.ifEmpty { "M" },
                    fontSize = (widthDp * 0.14f).sp,
                    fontWeight = FontWeight.Medium,
                    color = if (typeLabel.isEmpty()) Color.White.copy(alpha = 0.25f) else labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 1.dp)
                )

                // Roman numeral degree analysis or active voicing notes
                if (isCellActive && activeVoicingInfo != null) {
                    Text(
                        text = activeVoicingInfo.second.joinToString(" • "),
                        fontSize = (widthDp * 0.10f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else if (cell.isDiatonic && cell.degreeLabel.isNotEmpty()) {
                    Text(
                        text = cell.degreeLabel,
                        fontSize = (widthDp * 0.15f).sp,
                        fontWeight = FontWeight.Bold,
                        color = labelColor,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
                    // Spacer to keep vertical balance
                    Text(
                        text = "•",
                        fontSize = (widthDp * 0.12f).sp,
                        color = Color.White.copy(alpha = 0.12f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HarmonicRoseHighlight(): Color {
    return HarmonicDominant
}

