package com.djmasterstudio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

fun computeWaveformPeaks(interleavedStereo: FloatArray, buckets: Int = 96): FloatArray {
    val frames = interleavedStereo.size / 2
    if (frames <= 0 || buckets <= 0) return FloatArray(0)
    val peaks = FloatArray(buckets)
    val framesPerBucket = max(1, frames / buckets)
    var globalMax = 0.001f

    for (b in 0 until buckets) {
        val startFrame = b * framesPerBucket
        val endFrame = min(frames, startFrame + framesPerBucket)
        var maxAmp = 0f
        var f = startFrame
        while (f < endFrame) {
            val l = abs(interleavedStereo[f * 2])
            val r = abs(interleavedStereo[f * 2 + 1])
            val amp = max(l, r)
            if (amp > maxAmp) maxAmp = amp
            f += 4
        }
        peaks[b] = maxAmp
        if (maxAmp > globalMax) globalMax = maxAmp
    }

    for (b in 0 until buckets) {
        peaks[b] = (peaks[b] / globalMax).coerceIn(0.08f, 1f)
    }
    return peaks
}

@Composable
fun WaveformView(
    peaks: FloatArray,
    progress: Float,
    accent: Color,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeProgress = progress.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        onSeek((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h / 2f

        // Background track line
        drawLine(
            color = Color(0xFF2D2F3A),
            start = Offset(0f, centerY),
            end = Offset(w, centerY),
            strokeWidth = 2f
        )

        val count = if (peaks.isNotEmpty()) peaks.size else 48
        val step = w / count.toFloat()
        val barWidth = max(1.5f, step * 0.62f)

        for (i in 0 until count) {
            val amp = if (peaks.isNotEmpty()) peaks[i] else 0.14f
            val barH = max(3f, amp * (h * 0.88f))
            val frac = i.toFloat() / count.toFloat()
            val barColor = if (frac <= safeProgress) accent else Color(0xFF3E4250)
            drawRect(
                color = barColor,
                topLeft = Offset(i * step, centerY - barH / 2f),
                size = Size(barWidth, barH)
            )
        }

        // Playhead
        val playX = w * safeProgress
        drawLine(
            color = Color.White,
            start = Offset(playX, 0f),
            end = Offset(playX, h),
            strokeWidth = 2.5f
        )
    }
}

@Composable
fun JogWheel(
    positionFrames: Double,
    sampleRate: Int,
    accent: Color,
    isPlaying: Boolean,
    onScratchDeltaFrames: (Double) -> Unit,
    size: Dp = 62.dp,
    modifier: Modifier = Modifier
) {
    val sr = sampleRate.coerceAtLeast(1).toDouble()
    val rotations = (positionFrames / sr) / 1.8 // ~33.3 RPM feel
    val angleRad = (rotations * 2.0 * Math.PI).toFloat()

    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(sr) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaFrames = dragAmount.x * (sr * 0.008)
                    onScratchDeltaFrames(deltaFrames)
                }
            }
    ) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        // Outer metallic platter
        drawCircle(color = Color(0xFF121318), radius = radius, center = center)
        drawCircle(
            color = if (isPlaying) accent else Color(0xFF3A3E4B),
            radius = radius - 2f,
            center = center,
            style = Stroke(width = 3.5f)
        )

        // Vinyl groove rings
        drawCircle(
            color = Color(0xFF262933),
            radius = radius * 0.72f,
            center = center,
            style = Stroke(width = 1.5f)
        )
        drawCircle(
            color = Color(0xFF1F222B),
            radius = radius * 0.50f,
            center = center,
            style = Stroke(width = 1.5f)
        )

        // Rotating marker line
        val mx = center.x + cos(angleRad) * (radius * 0.80f)
        val my = center.y + sin(angleRad) * (radius * 0.80f)
        drawLine(
            color = accent,
            start = center,
            end = Offset(mx, my),
            strokeWidth = 3f
        )

        // Center spindle cap
        drawCircle(color = Color(0xFF1B1C22), radius = radius * 0.22f, center = center)
        drawCircle(color = accent, radius = radius * 0.08f, center = center)
    }
}