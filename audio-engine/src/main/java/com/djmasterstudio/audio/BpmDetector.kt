package com.djmasterstudio.audio

import kotlin.math.abs
import kotlin.math.floor

data class BpmResult(
    val bpm: Float,
    val confidence: Float,
    val firstBeatSec: Double = 0.0
)

object BpmDetector {

    fun estimateBpm(interleavedStereo: FloatArray, sampleRate: Int): BpmResult {
        val totalFrames = interleavedStereo.size / 2
        if (totalFrames < sampleRate * 4 || sampleRate <= 0) {
            return BpmResult(bpm = 0f, confidence = 0f, firstBeatSec = 0.0)
        }

        // Analyze up to 60s for speed + accuracy, focused on low-end kick energy
        val maxFrames = (sampleRate * 60).coerceAtMost(totalFrames)
        val hop = (sampleRate / 100).coerceAtLeast(1) // ~10ms per envelope frame
        val envLen = maxFrames / hop
        if (envLen < 400) return BpmResult(0f, 0f, 0.0)

        val bassEnv = FloatArray(envLen)
        val onset = FloatArray(envLen)
        var lp = 0f
        var prevBass = 0f

        for (i in 0 until envLen) {
            val start = i * hop
            val end = (start + hop).coerceAtMost(maxFrames)
            var energy = 0f
            for (f in start until end) {
                val mono = (interleavedStereo[f * 2] + interleavedStereo[f * 2 + 1]) * 0.5f
                lp += 0.04f * (mono - lp) // ~low-pass focusing on kick/bass
                energy += lp * lp
            }
            val rms = kotlin.math.sqrt(energy / (end - start).coerceAtLeast(1))
            bassEnv[i] = rms
            val diff = rms - prevBass
            onset[i] = if (diff > 0f) diff else 0f
            prevBass = rms
        }

        val envRate = sampleRate.toDouble() / hop.toDouble() // ~100 Hz
        val minLag = (envRate * 60.0 / 180.0).toInt().coerceAtLeast(1)
        val maxLag = (envRate * 60.0 / 70.0).toInt().coerceAtMost(envLen / 2)

        var bestLag = minLag
        var bestScore = -1.0
        var sumScore = 0.0
        var count = 0

        for (lag in minLag..maxLag) {
            var corr = 0.0
            val limit = envLen - lag
            var idx = 0
            while (idx < limit) {
                corr += onset[idx] * onset[idx + lag]
                idx += 2
            }
            sumScore += corr
            count++
            if (corr > bestScore) {
                bestScore = corr
                bestLag = lag
            }
        }

        var bpm = (60.0 * envRate / bestLag.toDouble()).toFloat()
        while (bpm < 80f) bpm *= 2f
        while (bpm > 170f) bpm /= 2f

        val avgScore = if (count > 0) sumScore / count else 1.0
        val confidence = ((bestScore / (avgScore + 1e-6)) - 1.0).coerceIn(0.0, 1.0).toFloat()

        // Find exact real kick-drum beat phase offset (folded across 64 phase bins)
        val beatEnvFrames = envRate * 60.0 / bpm.toDouble()
        val bins = 64
        val phaseSum = DoubleArray(bins)
        for (i in 0 until envLen) {
            val frac = ((i % beatEnvFrames) / beatEnvFrames).coerceIn(0.0, 0.9999)
            val b = floor(frac * bins).toInt().coerceIn(0, bins - 1)
            phaseSum[b] += onset[i].toDouble() + bassEnv[i].toDouble() * 0.25
        }
        var bestBin = 0
        var bestPhaseVal = -1.0
        for (b in 0 until bins) {
            if (phaseSum[b] > bestPhaseVal) {
                bestPhaseVal = phaseSum[b]
                bestBin = b
            }
        }
        val firstBeatSec = (bestBin.toDouble() / bins.toDouble()) * (60.0 / bpm.toDouble())

        return BpmResult(
            bpm = bpm,
            confidence = confidence,
            firstBeatSec = abs(firstBeatSec)
        )
    }
}