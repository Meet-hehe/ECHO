package com.echo.app.features.echo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.random.Random

enum class SelectionMode {
    FIXED_15, FIXED_30, CUSTOM
}

private enum class DragMode {
    NONE, START_HANDLE, END_HANDLE, BODY, PAN
}

@Composable
fun MusicClipTimeline(
    mediaDurationMs: Long,
    trackId: String,
    clipStartMs: Long,
    clipEndMs: Long,
    selectionMode: SelectionMode,
    onClipChange: (Long, Long) -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMs: Long? = null,
    suggestedStartMs: Long? = null
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    
    val minClipMs = 3000L
    val maxClipMs = 30000L
    
    val viewportDurationMs = 45000L.coerceAtMost(mediaDurationMs)
    // Removed trackId from remember key to avoid reset, but usually trackId change should reset it.
    var viewportStartMs by remember(trackId) { mutableLongStateOf(0L) }

    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var currentTouchXPx by remember { mutableFloatStateOf(0f) }

    // Anchors for relative movement calculations
    var selectionStartAtDragStart by remember { mutableLongStateOf(0L) }
    var selectionEndAtDragStart by remember { mutableLongStateOf(0L) }
    var viewportStartAtDragStart by remember { mutableLongStateOf(0L) }
    var touchXAtDragStart by remember { mutableFloatStateOf(0f) }

    // Helper functions for mapping
    fun msToPx(ms: Long, currentVpStart: Long): Float {
        if (containerSize.width <= 0) return 0f
        val relativeMs = ms - currentVpStart
        return (relativeMs.toFloat() / viewportDurationMs) * containerSize.width
    }

    fun pxToMsDelta(px: Float): Long {
        if (containerSize.width <= 0) return 0L
        return ((px / containerSize.width) * viewportDurationMs).toLong()
    }

    val waveformPoints = remember(trackId) {
        val seed = trackId.hashCode().toLong()
        val random = Random(seed)
        List(150) { random.nextFloat().coerceIn(0.2f, 1f) }
    }

    // Smooth continuous auto-panning loop
    LaunchedEffect(dragMode, currentTouchXPx, containerSize.width) {
        if (dragMode == DragMode.NONE || containerSize.width <= 0) return@LaunchedEffect
        
        val edgeThresholdPx = with(density) { 48.dp.toPx() }
        val maxPanMsPerFrame = 300L // Panning speed
        
        while (true) {
            var panDeltaMs = 0L
            if (currentTouchXPx > containerSize.width - edgeThresholdPx) {
                panDeltaMs = (maxPanMsPerFrame * 16 / 1000f).toLong().coerceAtLeast(5L)
            } else if (currentTouchXPx < edgeThresholdPx) {
                panDeltaMs = -(maxPanMsPerFrame * 16 / 1000f).toLong().coerceAtMost(-5L)
            }

            if (panDeltaMs != 0L) {
                val oldVpStart = viewportStartMs
                viewportStartMs = (viewportStartMs + panDeltaMs).coerceIn(0L, (mediaDurationMs - viewportDurationMs).coerceAtLeast(0L))
                
                val actualVpDelta = viewportStartMs - oldVpStart
                if (actualVpDelta != 0L) {
                    // Update selection synchronously with viewport move so it stays under the finger
                    when (dragMode) {
                        DragMode.BODY -> {
                            val duration = clipEndMs - clipStartMs
                            val newStart = (clipStartMs + actualVpDelta).coerceIn(0L, mediaDurationMs - duration)
                            onClipChange(newStart, newStart + duration)
                        }
                        DragMode.START_HANDLE -> {
                            val newStart = (clipStartMs + actualVpDelta).coerceIn(0L, clipEndMs - minClipMs)
                            onClipChange(newStart, clipEndMs)
                        }
                        DragMode.END_HANDLE -> {
                            val newEnd = (clipEndMs + actualVpDelta).coerceIn(clipStartMs + minClipMs, mediaDurationMs)
                            onClipChange(clipStartMs, newEnd)
                        }
                        else -> {}
                    }
                }
            }
            kotlinx.coroutines.delay(16L) // ~60fps smooth loop
        }
    }

    // Auto-center viewport when selection changes (only if NOT dragging)
    LaunchedEffect(clipStartMs, clipEndMs) {
        if (dragMode != DragMode.NONE) return@LaunchedEffect
        val margin = 5000L
        if (clipStartMs < viewportStartMs) {
            viewportStartMs = (clipStartMs - margin).coerceAtLeast(0L)
        } else if (clipEndMs > viewportStartMs + viewportDurationMs) {
            viewportStartMs = (clipEndMs + margin - viewportDurationMs).coerceAtMost((mediaDurationMs - viewportDurationMs).coerceAtLeast(0L))
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary

    Column(modifier = modifier.fillMaxWidth()) {
        // 1. OVERVIEW (Mini-map)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(horizontal = 4.dp)
                .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                .pointerInput(mediaDurationMs, viewportDurationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun updateVp(x: Float) {
                            val ratio = (x / size.width).coerceIn(0f, 1f)
                            val centerMs = (ratio * mediaDurationMs).toLong()
                            viewportStartMs = (centerMs - viewportDurationMs / 2).coerceIn(0L, (mediaDurationMs - viewportDurationMs).coerceAtLeast(0L))
                        }
                        updateVp(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent()
                            val anyPressed = event.changes.any { it.pressed }
                            if (anyPressed) {
                                val move = event.changes.firstOrNull { it.id == down.id }
                                if (move != null) {
                                    updateVp(move.position.x)
                                    move.consume()
                                }
                            } else break
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRoundRect(Color.White.copy(alpha = 0.05f), size = size, cornerRadius = CornerRadius(8.dp.toPx()))
                
                val vpStartPx = (viewportStartMs.toFloat() / mediaDurationMs) * w
                val vpWidthPx = (viewportDurationMs.toFloat() / mediaDurationMs) * w
                drawRoundRect(Color.White.copy(alpha = 0.15f), topLeft = Offset(vpStartPx, 0f), size = Size(vpWidthPx, h), cornerRadius = CornerRadius(8.dp.toPx()))
                
                val selStartPx = (clipStartMs.toFloat() / mediaDurationMs) * w
                val selWidthPx = ((clipEndMs - clipStartMs).toFloat() / mediaDurationMs) * w
                drawRect(accentColor, topLeft = Offset(selStartPx, h * 0.3f), size = Size(selWidthPx.coerceAtLeast(2.dp.toPx()), h * 0.4f))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. MAIN TIMELINE (Zoomed View)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .onSizeChanged { containerSize = it }
                .background(Color.Black.copy(alpha = 0.05f))
                // IMPORTANT: Removed viewportStartMs from keys to prevent gesture cancellation during auto-panning
                .pointerInput(mediaDurationMs, trackId, selectionMode) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val startPx = msToPx(clipStartMs, viewportStartMs)
                            val endPx = msToPx(clipEndMs, viewportStartMs)
                            val handleHitboxPx = with(density) { 48.dp.toPx() }
                            
                            currentTouchXPx = offset.x
                            touchXAtDragStart = offset.x
                            selectionStartAtDragStart = clipStartMs
                            selectionEndAtDragStart = clipEndMs
                            viewportStartAtDragStart = viewportStartMs
                            
                            dragMode = when {
                                selectionMode == SelectionMode.CUSTOM && offset.x in (startPx - handleHitboxPx / 2)..(startPx + handleHitboxPx / 2) -> DragMode.START_HANDLE
                                selectionMode == SelectionMode.CUSTOM && offset.x in (endPx - handleHitboxPx / 2)..(endPx + handleHitboxPx / 2) -> DragMode.END_HANDLE
                                offset.x in startPx..endPx -> DragMode.BODY
                                else -> DragMode.PAN
                            }
                        },
                        onDrag = { change, _ ->
                            if (dragMode == DragMode.NONE) return@detectDragGestures
                            change.consume()
                            currentTouchXPx = change.position.x
                            
                            // Calculate movement relative to drag start, considering viewport changes
                            val touchDeltaXPx = change.position.x - touchXAtDragStart
                            val timeDeltaMs = pxToMsDelta(touchDeltaXPx)
                            val totalViewportShiftMs = viewportStartMs - viewportStartAtDragStart

                            when (dragMode) {
                                DragMode.START_HANDLE -> {
                                    val newStart = (selectionStartAtDragStart + timeDeltaMs + totalViewportShiftMs).coerceIn(0L, clipEndMs - minClipMs)
                                    if (clipEndMs - newStart <= maxClipMs) onClipChange(newStart, clipEndMs)
                                }
                                DragMode.END_HANDLE -> {
                                    val newEnd = (selectionEndAtDragStart + timeDeltaMs + totalViewportShiftMs).coerceIn(clipStartMs + minClipMs, mediaDurationMs)
                                    if (newEnd - clipStartMs <= maxClipMs) onClipChange(clipStartMs, newEnd)
                                }
                                DragMode.BODY -> {
                                    val duration = selectionEndAtDragStart - selectionStartAtDragStart
                                    val newStart = (selectionStartAtDragStart + timeDeltaMs + totalViewportShiftMs).coerceIn(0L, mediaDurationMs - duration)
                                    onClipChange(newStart, newStart + duration)
                                }
                                DragMode.PAN -> {
                                    val panDeltaXPx = change.position.x - change.previousPosition.x
                                    val panDeltaMs = pxToMsDelta(panDeltaXPx)
                                    viewportStartMs = (viewportStartMs - panDeltaMs).coerceIn(0L, (mediaDurationMs - viewportDurationMs).coerceAtLeast(0L))
                                }
                                else -> {}
                            }
                        },
                        onDragEnd = { dragMode = DragMode.NONE },
                        onDragCancel = { dragMode = DragMode.NONE }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val trackHeight = 80.dp.toPx()
                val trackTop = (height - trackHeight) / 2
                
                val barWidth = 3.dp.toPx()
                val totalBars = waveformPoints.size
                
                for (i in 0 until totalBars) {
                    val barTimeMs = (i.toFloat() / totalBars) * mediaDurationMs
                    val barXPx = msToPx(barTimeMs.toLong(), viewportStartMs)
                    if (barXPx in -barWidth..width + barWidth) {
                        val barHeight = waveformPoints[i] * trackHeight
                        val isSelected = barTimeMs >= clipStartMs && barTimeMs <= clipEndMs
                        drawRoundRect(
                            color = if (isSelected) accentColor else Color.White.copy(alpha = 0.2f),
                            topLeft = Offset(barXPx, trackTop + (trackHeight - barHeight) / 2),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }

                val markerIntervalMs = 5000L
                var currentMarkerMs = (viewportStartMs / markerIntervalMs) * markerIntervalMs
                while (currentMarkerMs <= viewportStartMs + viewportDurationMs) {
                    if (currentMarkerMs in 0L..mediaDurationMs) {
                        val x = msToPx(currentMarkerMs, viewportStartMs)
                        val textLayout = textMeasurer.measure(formatTime(currentMarkerMs), style = TextStyle(color = Color.White.copy(alpha = 0.3f), fontSize = 10.sp))
                        drawText(textLayout, topLeft = Offset(x - textLayout.size.width / 2, height - 20.dp.toPx()))
                    }
                    currentMarkerMs += markerIntervalMs
                }

                val startPx = msToPx(clipStartMs, viewportStartMs)
                val endPx = msToPx(clipEndMs, viewportStartMs)
                drawRect(accentColor.copy(alpha = 0.1f), topLeft = Offset(startPx, trackTop), size = Size(endPx - startPx, trackHeight))
                
                val strokeWidth = 2.dp.toPx()
                drawLine(accentColor, Offset(startPx, trackTop), Offset(startPx, trackTop + trackHeight), strokeWidth)
                drawLine(accentColor, Offset(endPx, trackTop), Offset(endPx, trackTop + trackHeight), strokeWidth)

                if (selectionMode == SelectionMode.CUSTOM) {
                    val hWidth = 8.dp.toPx()
                    val hHeight = 32.dp.toPx()
                    drawRoundRect(accentColor, topLeft = Offset(startPx - hWidth / 2, trackTop + (trackHeight - hHeight) / 2), size = Size(hWidth, hHeight), cornerRadius = CornerRadius(4.dp.toPx()))
                    drawRoundRect(accentColor, topLeft = Offset(endPx - hWidth / 2, trackTop + (trackHeight - hHeight) / 2), size = Size(hWidth, hHeight), cornerRadius = CornerRadius(4.dp.toPx()))
                }

                if (playbackPositionMs != null) {
                    val playheadX = msToPx(playbackPositionMs, viewportStartMs)
                    if (playheadX in 0f..width) {
                        drawLine(Color.White, start = Offset(playheadX, trackTop - 10.dp.toPx()), end = Offset(playheadX, trackTop + trackHeight + 10.dp.toPx()), strokeWidth = 2.dp.toPx())
                    }
                }

                if (suggestedStartMs != null) {
                    val sugPx = msToPx(suggestedStartMs, viewportStartMs)
                    if (sugPx in 0f..width) {
                        drawCircle(Color.White.copy(alpha = 0.8f), radius = 4.dp.toPx(), center = Offset(sugPx, trackTop - 15.dp.toPx()))
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
