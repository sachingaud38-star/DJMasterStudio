package com.djmasterstudio.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import java.nio.ByteOrder
import kotlin.math.min

data class DecodedTrack(
    val title: String,
    val interleavedStereo: FloatArray,
    val frameCount: Int,
    val durationSec: Double
)

object PcmDecoder {
    private const val TIMEOUT_US = 3000L
    private const val MAX_SECONDS = 480 // 8 min safe RAM cap per deck

    fun decode(context: Context, uri: Uri, targetSampleRate: Int): DecodedTrack {
        val title = queryDisplayName(context, uri)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (_: Throwable) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalStateException("Cannot open audio file")
                pfd.use { extractor.setDataSource(it.fileDescriptor) }
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val m = fmt.getString(MediaFormat.KEY_MIME)?.lowercase() ?: continue
                if (m.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    mime = when (m) {
                        "audio/mp3" -> "audio/mpeg"
                        "audio/x-wav" -> "audio/raw"
                        else -> m
                    }
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                throw IllegalStateException("No audio track found in file")
            }

            extractor.selectTrack(audioTrackIndex)
            var sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else targetSampleRate
            var channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2
            var pcmEncoding = if (audioFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                audioFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else AudioFormat.ENCODING_PCM_16BIT

            // Pre-estimate capacity to avoid constant reallocation
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val maxSourceFrames = sampleRate * MAX_SECONDS
            val estFrames = if (durationUs > 0) {
                min(maxSourceFrames, ((durationUs / 1_000_000.0) * sampleRate).toInt() + sampleRate)
            } else min(maxSourceFrames, sampleRate * 240)

            val chunks = ArrayList<FloatArray>(256)
            var totalSourceFrames = 0

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idleLoops = 0

            while (!outputDone && idleLoops < 600) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        idleLoops = 0
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> idleLoops++
                    outIdx >= 0 -> {
                        idleLoops = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && totalSourceFrames < maxSourceFrames) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.nativeOrder())

                            val chunk = convertChunkToStereoFloat(outBuf, channels, pcmEncoding)
                            val chunkFrames = chunk.size / 2
                            val allowed = min(chunkFrames, maxSourceFrames - totalSourceFrames)
                            if (allowed > 0) {
                                chunks.add(if (allowed == chunkFrames) chunk else chunk.copyOf(allowed * 2))
                                totalSourceFrames += allowed
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || totalSourceFrames >= maxSourceFrames) {
                            outputDone = true
                        }
                    }
                }
            }

            if (totalSourceFrames <= 0) throw IllegalStateException("Unsupported or empty audio file")

            val merged = FloatArray(totalSourceFrames * 2)
            var writePos = 0
            for (c in chunks) {
                System.arraycopy(c, 0, merged, writePos, c.size)
                writePos += c.size
            }
            chunks.clear()

            val finalPcm = if (sampleRate != targetSampleRate && sampleRate > 0 && targetSampleRate > 0) {
                resampleStereoLinear(merged, totalSourceFrames, sampleRate, targetSampleRate)
            } else merged

            val finalFrames = finalPcm.size / 2
            val outRate = if (targetSampleRate > 0) targetSampleRate else sampleRate
            return DecodedTrack(title, finalPcm, finalFrames, finalFrames.toDouble() / outRate.toDouble())
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun convertChunkToStereoFloat(buf: java.nio.ByteBuffer, channels: Int, encoding: Int): FloatArray {
        val ch = channels.coerceAtLeast(1)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = buf.asFloatBuffer()
                val frames = fb.remaining() / ch
                val out = FloatArray(frames * 2)
                for (f in 0 until frames) {
                    val base = f * ch
                    val l = fb.get(base).coerceIn(-1f, 1f)
                    val r = if (ch >= 2) fb.get(base + 1).coerceIn(-1f, 1f) else l
                    out[f * 2] = l
                    out[f * 2 + 1] = r
                }
                out
            }
            else -> {
                val sb = buf.asShortBuffer()
                val frames = sb.remaining() / ch
                val out = FloatArray(frames * 2)
                for (f in 0 until frames) {
                    val base = f * ch
                    val l = sb.get(base) * (1f / 32768f)
                    val r = if (ch >= 2) sb.get(base + 1) * (1f / 32768f) else l
                    out[f * 2] = l
                    out[f * 2 + 1] = r
                }
                out
            }
        }
    }

    private fun resampleStereoLinear(input: FloatArray, inFrames: Int, inRate: Int, outRate: Int): FloatArray {
        val ratio = inRate.toDouble() / outRate.toDouble()
        val outFrames = (inFrames / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outFrames * 2)
        val maxIdx = inFrames - 1
        for (i in 0 until outFrames) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, maxIdx)
            val i1 = if (i0 < maxIdx) i0 + 1 else maxIdx
            val frac = (pos - i0).toFloat()
            val l0 = input[i0 * 2]
            val r0 = input[i0 * 2 + 1]
            out[i * 2] = l0 + (input[i1 * 2] - l0) * frac
            out[i * 2 + 1] = r0 + (input[i1 * 2 + 1] - r0) * frac
        }
        return out
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)?.substringBeforeLast('.') ?: "Unknown Track"
                }
            }
        } catch (_: Throwable) {}
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Unknown Track"
    }
}