package com.echo.app.features.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.echo.app.ui.theme.AccentPrimary
import java.io.File
import java.io.FileOutputStream

@Composable
fun ImageCropScreen(
    imageUri: Uri,
    onCropDone: (Uri) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var imgDisplaySize by remember { mutableStateOf(Size.Zero) }
    
    val cropSizeDp = 300.dp
    val cropSizePx = with(density) { cropSizeDp.toPx() }

    // Helper: calculate fitted image metrics
    fun getImgMetrics(currentScale: Float): FittedImageMetrics? {
        if (imgDisplaySize.width == 0f || containerSize.width == 0) return null
        
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val iw = imgDisplaySize.width
        val ih = imgDisplaySize.height
        
        val scaleFit = Math.min(cw / iw, ch / ih)
        val fw = iw * scaleFit
        val fh = ih * scaleFit
        
        val actualW = fw * currentScale
        val actualH = fh * currentScale
        
        return FittedImageMetrics(cw, ch, fw, fh, actualW, actualH, scaleFit)
    }

    fun clampOffset(currentOffset: Offset, currentScale: Float): Offset {
        val m = getImgMetrics(currentScale) ?: return currentOffset
        
        val boxL = (m.cw - cropSizePx) / 2
        val boxT = (m.ch - cropSizePx) / 2
        val boxR = boxL + cropSizePx
        val boxB = boxT + cropSizePx
        
        // Image is centered + offset
        val imgL = (m.cw - m.actualW) / 2
        val imgT = (m.ch - m.actualH) / 2
        
        // Boundaries: 
        // imgL + offset.x <= boxL  => offset.x <= boxL - imgL
        // imgR + offset.x >= boxR  => (imgL + actualW) + offset.x >= boxR => offset.x >= boxR - imgL - actualW
        
        val maxX = boxL - imgL
        val minX = boxR - (imgL + m.actualW)
        
        val maxY = boxT - imgT
        val minY = boxB - (imgT + m.actualH)
        
        return Offset(
            currentOffset.x.coerceIn(minX.coerceAtMost(maxX), maxX.coerceAtLeast(minX)),
            currentOffset.y.coerceIn(minY.coerceAtMost(maxY), maxY.coerceAtLeast(minY))
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // IMAGE & GUIDES
        Box(
            modifier = Modifier.fillMaxSize().onSizeChanged { containerSize = it },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUri,
                contentDescription = null,
                onSuccess = { state ->
                    imgDisplaySize = Size(state.painter.intrinsicSize.width, state.painter.intrinsicSize.height)
                    val m = getImgMetrics(1f)
                    if (m != null) {
                        // Initial scale to cover the box
                        val requiredScale = Math.max(cropSizePx / m.fw, cropSizePx / m.fh)
                        scale = Math.max(1f, requiredScale)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
                    .pointerInput(imgDisplaySize, containerSize) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val m = getImgMetrics(1f) ?: return@detectTransformGestures
                            val minS = Math.max(cropSizePx / m.fw, cropSizePx / m.fh)
                            
                            val nextS = (scale * zoom).coerceAtLeast(minS)
                            scale = nextS
                            offset = clampOffset(offset + pan, scale)
                        }
                    },
                contentScale = ContentScale.Fit
            )
            
            // Dimmed areas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boxL = (size.width - cropSizePx) / 2
                val boxT = (size.height - cropSizePx) / 2
                
                drawRect(Color.Black.copy(alpha = 0.7f), size = Size(size.width, boxT))
                drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(0f, boxT + cropSizePx), size = Size(size.width, size.height - (boxT + cropSizePx)))
                drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(0f, boxT), size = Size(boxL, cropSizePx))
                drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(boxL + cropSizePx, boxT), size = Size(size.width - (boxL + cropSizePx), cropSizePx))
            }
            
            // Box Border
            Box(modifier = Modifier.size(cropSizeDp).border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(2.dp)))
        }

        // HEADER
        Surface(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            color = Color.Black.copy(alpha = 0.4f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                }
                Text("CROP PHOTO", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    try {
                        val inputStream = context.contentResolver.openInputStream(imageUri)
                        val original = BitmapFactory.decodeStream(inputStream)
                        inputStream?.close()

                        val m = getImgMetrics(scale)
                        if (original != null && m != null) {
                            // Coordinate mapping: Bitmap space
                            val fittedL = (m.cw - m.fw) / 2
                            val fittedT = (m.ch - m.fh) / 2
                            val boxL = (m.cw - cropSizePx) / 2
                            val boxT = (m.ch - cropSizePx) / 2

                            fun cToB(x: Float, y: Float): Pair<Int, Int> {
                                // Formula: (container_pos - offset - fitted_start) / (fit_scale * drag_scale)
                                val bx = (x - offset.x - fittedL) / (m.scaleFit * scale)
                                val by = (y - offset.y - fittedT) / (m.scaleFit * scale)
                                return bx.toInt() to by.toInt()
                            }

                            val (bLeft, bTop) = cToB(boxL, boxT)
                            val (bRight, bBottom) = cToB(boxL + cropSizePx, boxT + cropSizePx)

                            val finalL = bLeft.coerceIn(0, original.width - 1)
                            val finalT = bTop.coerceIn(0, original.height - 1)
                            val finalW = (bRight - bLeft).coerceIn(1, original.width - finalL)
                            val finalH = (bBottom - bTop).coerceIn(1, original.height - finalT)

                            val cropped = Bitmap.createBitmap(original, finalL, finalT, finalW, finalH)
                            val tempFile = File(context.cacheDir, "pfp_crop_${System.currentTimeMillis()}.jpg")
                            FileOutputStream(tempFile).use { it -> cropped.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                            
                            Log.d("ECHO_DEBUG", "STEP 1: Cropped image created. ${cropped.width}x${cropped.height}")
                            onCropDone(Uri.fromFile(tempFile))
                        }
                    } catch (e: Exception) {
                        Log.e("ECHO_DEBUG", "STEP 1 ERROR: ${e.message}")
                        onCropDone(imageUri)
                    }
                }) {
                    Text("DONE", color = AccentPrimary, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

private data class FittedImageMetrics(
    val cw: Float, val ch: Float,
    val fw: Float, val fh: Float,
    val actualW: Float, val actualH: Float,
    val scaleFit: Float
)

