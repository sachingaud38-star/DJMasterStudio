package com.djmasterstudio.audio

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class BpmResult(
    val bpm: Float,
    val confidence: Float
)

object BpmDetector {
    fun estimateBpm(interleavedStereo: FloatArray, sampleRate: Int): BpmResult {
        val sr = sampleRate.coerceAtLeast(8000)
        val totalFrames = interleavedStereo.size / 2
        if (totalFrames < sr * 4) return BpmResult(120f, 0f)

        // Analyze up to first 60 seconds for fast mobile performance
        val maxFrames = min(totalFrames, sr * 60)
        val hop = max(1, sr / 100) // ~100 Hz energy envelope
        val envSize = maxFrames / hop
        if (envSize < 300) return BpmResult(120f, 0f)

        // Low-pass + RMS energy envelope (focuses on kick/bass beats)
        val env = FloatArray(envSize)
        var lp = 0f
        val lpAlpha = 0.03f
        for (i in 0 until envSize) {
            val start = i * hop
            val end = min(maxFrames, start + hop)
            var sumSq = 0.0
            var count = 0
            var f = start
            while (f < end) {
                val mono = 0.5f * (interleavedStereo[f * 2] + interleavedStereo[f * 2 + 1])
                lp += lpAlpha * (mono - lp)
                sumSq += (lp * lp).toDouble()
                count++
                f += 2
            }
            env[i] = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
        }

        // Half-wave rectified onset difference
        val onset = FloatArray(envSize)
        for (i in 1 until envSize) {
            val diff = env[i] - env[i - 1]
            onset[i] = if (diff > 0f) diff else 0f
        }

        // Autocorrelation over 70..180 BPM lag range
        val envRate = sr.toFloat() / hop.toFloat()
        val minLag = (envRate * 60f / 180f).roundToInt().coerceAtLeast(1)
        val maxLag = (envRate * 60f / 70f).roundToInt().coerceAtMost(envSize / 2)

        var bestLag = minLag
        var bestScore = 0.0
        var avgScore = 0.0
        var lagCount = 0

        for (lag in minLag..maxLag) {
            var sum = 0.0
            val limit = envSize - lag
            var i = 0
            while (i < limit) {
                sum += (onset[i] * onset[i + lag]).toDouble()
                i++
            }
            val score = if (limit > 0) sum / limit else 0.0
            avgScore += score
            lagCount++
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }

        if (bestScore <= 0.0 || lagCount == 0) return BpmResult(120f, 0f)
        val mean = avgScore / lagCount
        val confidence = ((bestScore / max(mean, 1e-9)) / 3.0).toFloat().coerceIn(0f, 1f)
        var rawBpm = (60f * envRate) / bestLag.toFloat()

        // Normalize double/half-time ambiguity into typical DJ range
        while (rawBpm < 80f) rawBpm *= 2f
        while (rawBpm > 170f) rawBpm *= 0.5f

        val rounded = (rawBpm * 10f).roundToInt() / 10f
        return BpmResult(rounded, confidence)
    }
}