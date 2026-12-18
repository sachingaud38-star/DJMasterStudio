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
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private val BassColorMap = Collections.synchronizedMap(WeakHashMap<FloatArray, FloatArray>())

fun computeWaveformPeaks(interleavedStereo: FloatArray, buckets: Int = 128): FloatArray {
    val frames = interleavedStereo.size / 2
    val targetBuckets = max(buckets, 128)
    if (frames <= 0) return FloatArray(0)

    val rmsValues = FloatArray(targetBuckets)
    val bassRatio = FloatArray(targetBuckets)
    val framesPerBucket = max(1, frames / targetBuckets)

    // Simple 1-pole low-pass (~180 Hz at 48kHz) to detect bass/kick energy
    var lpState = 0f
    val lpAlpha = 0.023f
    var maxRms = 0.001f

    for (b in 0 until targetBuckets) {
        val start = b * framesPerBucket
        val end = min(frames, start + framesPerBucket)
        var sumSq = 0.0
        var bassSq = 0.0
        var count = 0

        var f = start
        while (f < end) {
            val mono = 0.5f * (interleavedStereo[f * 2] + interleavedStereo[f * 2 + 1])
            lpState += lpAlpha * (mono - lpState)
            sumSq += (mono * mono).toDouble()
            bassSq += (lpState * lpState).toDouble()
            count++
            f += 4
        }

        if (count > 0) {
            val rms = sqrt(sumSq / count).toFloat()
            val bassRms = sqrt(bassSq / count).toFloat()
            rmsValues[b] = rms
            bassRatio[b] = (bassRms / max(rms, 0.0001f)).coerceIn(0f, 1f)
            if (rms > maxRms) maxRms = rms
        }
    }

    // Apply contrast curve so silent breaks shrink and bass drops pop out
    val out = FloatArray(targetBuckets)
    for (b in 0 until targetBuckets) {
        val norm = (rmsValues[b] / maxRms).coerceIn(0f, 1f)
        out[b] = if (norm < 0.04f) 0.03f else norm.pow(1.45f).coerceIn(0.05f, 1f)
    }

    BassColorMap[out] = bassRatio
    return out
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
    val bassMap = BassColorMap[peaks]

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) onSeek((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h / 2f

        drawLine(color = Color(0xFF2D2F3A), start = Offset(0f, centerY), end = Offset(w, centerY), strokeWidth = 1.5f)

        val count = if (peaks.isNotEmpty()) peaks.size else 64
        val step = w / count.toFloat()
        val barWidth = max(1.2f, step * 0.72f)

        for (i in 0 until count) {
            val amp = if (peaks.isNotEmpty()) peaks[i] else 0.08f
            val bass = if (bassMap != null && i < bassMap.size) bassMap[i] else 0.5f
            val barH = max(2f, amp * (h * 0.94f))
            val frac = i.toFloat() / count.toFloat()
            val played = frac <= safeProgress

            val baseColor = when {
                amp < 0.14f -> Color(0xFF4A5060)     // Silent / break
                bass > 0.62f -> Color(0xFFFF3D00)    // Heavy bass / kick
                bass > 0.40f -> Color(0xFFFFC107)    // Mid / vocal
                else -> accent                        // High / melody
            }
            val barColor = if (played) baseColor else baseColor.copy(alpha = 0.42f)

            drawRect(
                color = barColor,
                topLeft = Offset(i * step, centerY - barH / 2f),
                size = Size(barWidth, barH)
            )
        }

        val playX = w * safeProgress
        drawLine(color = Color.White, start = Offset(playX, 0f), end = Offset(playX, h), strokeWidth = 2.5f)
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
    val angleRad = (((positionFrames / sr) / 1.8) * 2.0 * Math.PI).toFloat()

    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(sr) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onScratchDeltaFrames(dragAmount.x * (sr * 0.008))
                }
            }
    ) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        drawCircle(color = Color(0xFF121318), radius = radius, center = center)
        drawCircle(color = if (isPlaying) accent else Color(0xFF3A3E4B), radius = radius - 2f, center = center, style = Stroke(width = 3.5f))
        drawCircle(color = Color(0xFF262933), radius = radius * 0.72f, center = center, style = Stroke(width = 1.5f))
        drawCircle(color = Color(0xFF1F222B), radius = radius * 0.50f, center = center, style = Stroke(width = 1.5f))

        val mx = center.x + cos(angleRad) * (radius * 0.80f)
        val my = center.y + sin(angleRad) * (radius * 0.80f)
        drawLine(color = accent, start = center, end = Offset(mx, my), strokeWidth = 3f)
        drawCircle(color = Color(0xFF1B1C22), radius = radius * 0.22f, center = center)
        drawCircle(color = accent, radius = radius * 0.08f, center = center)
    }
}