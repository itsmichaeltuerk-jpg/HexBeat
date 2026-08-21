package com.example.ui.hexbeat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

@Composable
fun HexBeatGrid(
    viewModel: HexBeatViewModel,
    modifier: Modifier = Modifier
) {
    val currentStep by viewModel.currentStep
    val isPlaying by viewModel.isPlaying
    val activeId by viewModel.activeId
    val songMode by viewModel.songMode
    val arrangementIdx by viewModel.arrangementIdx
    val patterns by viewModel.patterns
    val visualHits by viewModel.visualQueue.collectAsState()

    val textMeasurer = rememberTextMeasurer()

    // Reusable single Path instance to eliminate 200+ allocations per frame
    val tempPath = remember { Path() }

    // Pre-measured static text layouts
    val prevTextLayout = remember(textMeasurer) {
        textMeasurer.measure("<", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.4f)))
    }
    val nextTextLayout = remember(textMeasurer) {
        textMeasurer.measure(">", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.4f)))
    }
    val trackLabelLayouts = remember(textMeasurer) {
        HexBeatConstants.DRUM_NAMES.map { name ->
            textMeasurer.measure(
                text = name,
                style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White)
            )
        }
    }

    // Generate grand hex layout (coordinates in 600x600 reference system)
    val grandHexLayout = remember {
        val hexes = mutableListOf<Triple<Float, Float, Double>>() // x, y, angle
        val hexSize = 22f

        for (q in -5..5) {
            for (r in -5..5) {
                val s = -q - r
                if (abs(s) <= 5) {
                    val radius = max(abs(q), max(abs(r), abs(s)))
                    if (radius in 3..5) {
                        val x = hexSize * 1.6f * q
                        val y = hexSize * 1.6f * Math.sqrt(3.0).toFloat() * (r + q / 2f)
                        val angle = atan2(y.toDouble(), x.toDouble()) * (180.0 / PI) + 90.0
                        hexes.add(Triple(x, y, angle))
                    }
                }
            }
        }
        hexes.sortBy { it.third }

        val tracks = mutableListOf<List<HexCellPos>>()
        for (i in 0 until 4) {
            val trackHexes = hexes.subList(i * 18 + 1, i * 18 + 17)
            val avgX = trackHexes.map { it.first }.average().toFloat()
            val avgY = trackHexes.map { it.second }.average().toFloat()
            val mag = hypot(avgX, avgY).coerceAtLeast(1f)
            val pushX = (avgX / mag) * 45f
            val pushY = (avgY / mag) * 45f

            val posList = trackHexes.mapIndexed { stepIdx, h ->
                HexCellPos(
                    x = h.first,
                    y = h.second,
                    absX = 300f + h.first + pushX,
                    absY = 300f + h.second + pushY,
                    pushX = pushX,
                    pushY = pushY,
                    trackIdx = i,
                    stepIdx = stepIdx
                )
            }
            tracks.add(posList)
        }
        tracks
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("hex_beat_canvas")
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val canvasWidth = size.width.toFloat()
                        val canvasHeight = size.height.toFloat()

                        val scaleFactor = minOf(canvasWidth / 600f, canvasHeight / 600f)
                        val ox = (canvasWidth - 600f * scaleFactor) / 2f
                        val oy = (canvasHeight - 600f * scaleFactor) / 2f

                        val refX = (tapOffset.x - ox) / scaleFactor
                        val refY = (tapOffset.y - oy) / scaleFactor

                        val dx = refX - 300f
                        val dy = refY - 300f

                        // Check center hub tap
                        if (hypot(dx, dy) < 60f) {
                            if (dx < -18f) {
                                val ids = listOf("A", "B", "C", "D")
                                val currIdx = ids.indexOf(viewModel.activeId.value)
                                val nextIdx = (currIdx - 1 + 4) % 4
                                viewModel.setActivePattern(ids[nextIdx])
                            } else if (dx > 18f) {
                                val ids = listOf("A", "B", "C", "D")
                                val currIdx = ids.indexOf(viewModel.activeId.value)
                                val nextIdx = (currIdx + 1) % 4
                                viewModel.setActivePattern(ids[nextIdx])
                            } else {
                                viewModel.togglePlayback()
                            }
                            return@detectTapGestures
                        }

                        // Check step hex taps
                        for (t in 0 until 4) {
                            for (s in 0 until 16) {
                                val cell = grandHexLayout[t][s]
                                if (hypot(refX - cell.absX, refY - cell.absY) < 24f) {
                                    viewModel.toggleStepBit(t, s)
                                    return@detectTapGestures
                                }
                            }
                        }
                    }
                }
        ) {
            val canvasW = size.width
            val canvasH = size.height

            val scaleFactor = minOf(canvasW / 600f, canvasH / 600f)
            val ox = (canvasW - 600f * scaleFactor) / 2f
            val oy = (canvasH - 600f * scaleFactor) / 2f

            val nowMs = System.currentTimeMillis()

            // Kick Jitter FX
            val recentKick = visualHits.find { it.trackIdx == 0 && nowMs - it.scheduledTimeMs < 100 }
            val jitterX = if (recentKick != null) ((nowMs % 7) - 3.5f) * scaleFactor else 0f
            val jitterY = if (recentKick != null) (((nowMs / 3) % 7) - 3.5f) * scaleFactor else 0f

            val activePatternId = if (songMode && viewModel.arrangement.isNotEmpty()) {
                viewModel.arrangement.getOrNull(arrangementIdx % viewModel.arrangement.size) ?: activeId
            } else {
                activeId
            }

            val currentPattern = patterns[activePatternId]

            fun updateHexPath(center: Offset, radius: Float) {
                tempPath.reset()
                for (i in 0 until 6) {
                    val angleRad = (PI / 180.0) * (60.0 * i + 30.0)
                    val x = center.x + radius * cos(angleRad).toFloat()
                    val y = center.y + radius * sin(angleRad).toFloat()
                    if (i == 0) tempPath.moveTo(x, y) else tempPath.lineTo(x, y)
                }
                tempPath.close()
            }

            // Draw grand hex tracks
            grandHexLayout.forEachIndexed { tIdx, track ->
                val trackColorHex = HexBeatConstants.TRACK_COLORS[tIdx]
                val trackColor = Color(trackColorHex)
                var trackPulse = false

                track.forEachIndexed { sIdx, cell ->
                    val isActive = currentPattern != null && HexBeatConstants.isBitActive(currentPattern.tracks.getOrNull(tIdx), sIdx)
                    val isAnchor = sIdx % 4 == 0 // Beats 1, 2, 3, 4
                    val isPlayhead = isPlaying && sIdx == currentStep

                    val hit = visualHits.find { it.trackIdx == tIdx && it.stepIdx == sIdx && nowMs - it.scheduledTimeMs < 200 }
                    val hitIntensity = if (hit != null) (1.0f - (nowMs - hit.scheduledTimeMs) / 200f).coerceIn(0f, 1f) else 0f

                    if (hitIntensity > 0) trackPulse = true

                    val centerOffset = Offset(
                        ox + (cell.absX * scaleFactor) + jitterX,
                        oy + (cell.absY * scaleFactor) + jitterY
                    )
                    val hexRadius = 22f * 0.9f * scaleFactor

                    // 1. Signal Rays
                    if (hitIntensity > 0) {
                        val hubCenter = Offset(ox + 300f * scaleFactor + jitterX, oy + 300f * scaleFactor + jitterY)
                        drawLine(
                            color = trackColor.copy(alpha = hitIntensity * 0.5f),
                            start = hubCenter,
                            end = centerOffset,
                            strokeWidth = (2f + hitIntensity * 3f) * scaleFactor,
                            cap = StrokeCap.Round
                        )
                    }

                    // 2. Base Hex Frame
                    updateHexPath(centerOffset, hexRadius)
                    drawPath(path = tempPath, color = Color(0xFF08080A))

                    val frameColor = if (isAnchor) Color.White else Color(0xFF1A1A24)
                    val strokeWidth = if (isAnchor) 2.5f * scaleFactor else 1.2f * scaleFactor
                    drawPath(
                        path = tempPath,
                        color = frameColor,
                        style = Stroke(width = strokeWidth)
                    )

                    // 3. Playhead highlight
                    if (isPlayhead) {
                        updateHexPath(centerOffset, hexRadius * 1.1f)
                        drawPath(
                            path = tempPath,
                            color = Color.White.copy(alpha = 0.85f),
                            style = Stroke(width = 2.5f * scaleFactor)
                        )
                    }

                    // 4. Hit / Bit Active Bloom
                    if (isActive) {
                        val bloomRadius = hexRadius * (0.6f + hitIntensity * 0.3f)
                        updateHexPath(centerOffset, bloomRadius)
                        val alpha = (0.45f + hitIntensity * 0.55f).coerceIn(0f, 1f)
                        drawPath(
                            path = tempPath,
                            color = trackColor.copy(alpha = alpha)
                        )
                    }
                }

                // Instrument Track Label
                val labelX = ox + (300f + track[0].pushX * 5.6f) * scaleFactor + jitterX
                val labelY = oy + (300f + track[0].pushY * 5.6f) * scaleFactor + jitterY
                val labelResult = trackLabelLayouts[tIdx]

                drawText(
                    textLayoutResult = labelResult,
                    topLeft = Offset(labelX - labelResult.size.width / 2f, labelY - labelResult.size.height / 2f)
                )
            }

            // Draw Segmented Center Hub
            val hubCenter = Offset(ox + 300f * scaleFactor + jitterX, oy + 300f * scaleFactor + jitterY)
            val hubRadius = 55f * scaleFactor

            updateHexPath(hubCenter, hubRadius)
            drawPath(path = tempPath, color = Color(0xEC0A0A10))
            drawPath(
                path = tempPath,
                color = if (isPlaying) Color.White else Color(0xFF444455),
                style = Stroke(width = 3f * scaleFactor)
            )

            // Dividers
            drawLine(
                color = Color.White.copy(alpha = 0.15f),
                start = Offset(hubCenter.x - 18f * scaleFactor, hubCenter.y - 48f * scaleFactor),
                end = Offset(hubCenter.x - 18f * scaleFactor, hubCenter.y + 48f * scaleFactor),
                strokeWidth = 1.5f * scaleFactor
            )
            drawLine(
                color = Color.White.copy(alpha = 0.15f),
                start = Offset(hubCenter.x + 18f * scaleFactor, hubCenter.y - 48f * scaleFactor),
                end = Offset(hubCenter.x + 18f * scaleFactor, hubCenter.y + 48f * scaleFactor),
                strokeWidth = 1.5f * scaleFactor
            )

            // Arrows `<` and `>`
            drawText(prevTextLayout, topLeft = Offset(hubCenter.x - 36f * scaleFactor - prevTextLayout.size.width / 2f, hubCenter.y - prevTextLayout.size.height / 2f))
            drawText(nextTextLayout, topLeft = Offset(hubCenter.x + 36f * scaleFactor - nextTextLayout.size.width / 2f, hubCenter.y - nextTextLayout.size.height / 2f))

            // Play / Pause Icon
            if (isPlaying) {
                drawRect(
                    color = Color.White,
                    topLeft = Offset(hubCenter.x - 7f * scaleFactor, hubCenter.y - 10f * scaleFactor),
                    size = androidx.compose.ui.geometry.Size(4f * scaleFactor, 20f * scaleFactor)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(hubCenter.x + 3f * scaleFactor, hubCenter.y - 10f * scaleFactor),
                    size = androidx.compose.ui.geometry.Size(4f * scaleFactor, 20f * scaleFactor)
                )
            } else {
                tempPath.reset()
                tempPath.moveTo(hubCenter.x - 4f * scaleFactor, hubCenter.y - 10f * scaleFactor)
                tempPath.lineTo(hubCenter.x + 10f * scaleFactor, hubCenter.y)
                tempPath.lineTo(hubCenter.x - 4f * scaleFactor, hubCenter.y + 10f * scaleFactor)
                tempPath.close()
                drawPath(tempPath, color = Color.White)
            }
        }
    }
}

private fun createHexagonPath(center: Offset, radius: Float): Path {
    val path = Path()
    for (i in 0 until 6) {
        val angleRad = (PI / 180.0) * (60.0 * i + 30.0)
        val x = center.x + radius * cos(angleRad).toFloat()
        val y = center.y + radius * sin(angleRad).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
