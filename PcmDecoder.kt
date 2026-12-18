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
    private const val TIMEOUT_US = 10_000L
    private const val MAX_DURATION_SECONDS = 480 // Safety cap (~8 min) for in-memory Phase 2 buffer

    fun decode(context: Context, uri: Uri, targetSampleRate: Int): DecodedTrack {
        val title = queryDisplayName(context, uri)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || inputFormat == null) {
                throw IllegalArgumentException("Unsupported file: no audio track found")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Missing audio MIME type")

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var isInputDone = false
            var isOutputDone = false

            val maxSourceFrames = sampleRate * MAX_DURATION_SECONDS
            val rawStereoChunks = ArrayList<FloatArray>()
            var totalSourceFrames = 0

            while (!isOutputDone) {
                if (!isInputDone) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            isInputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex, 0, sampleSize, extractor.sampleTime, 0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }

                    outputIndex >= 0 -> {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0 && totalSourceFrames < maxSourceFrames) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

                            val chunk = decodeChunkToStereoFloat(outputBuffer, channels, pcmEncoding)
                            val chunkFrames = chunk.size / 2
                            val allowedFrames = min(chunkFrames, maxSourceFrames - totalSourceFrames)
                            if (allowedFrames > 0) {
                                rawStereoChunks.add(
                                    if (allowedFrames == chunkFrames) chunk else chunk.copyOf(allowedFrames * 2)
                                )
                                totalSourceFrames += allowedFrames
                            }
                        }

                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                            totalSourceFrames >= maxSourceFrames
                        ) {
                            isOutputDone = true
                        }
                    }
                }
            }

            if (totalSourceFrames <= 0) {
                throw IllegalStateException("Audio file decoded with 0 frames")
            }

            val merged = FloatArray(totalSourceFrames * 2)
            var writePos = 0
            for (chunk in rawStereoChunks) {
                System.arraycopy(chunk, 0, merged, writePos, chunk.size)
                writePos += chunk.size
            }

            val resampled = if (sampleRate != targetSampleRate && sampleRate > 0 && targetSampleRate > 0) {
                resampleStereoLinear(merged, totalSourceFrames, sampleRate, targetSampleRate)
            } else {
                merged
            }

            val finalFrames = resampled.size / 2
            val durationSec = finalFrames.toDouble() / targetSampleRate.toDouble()

            return DecodedTrack(
                title = title,
                interleavedStereo = resampled,
                frameCount = finalFrames,
                durationSec = durationSec
            )
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun decodeChunkToStereoFloat(
        buffer: java.nio.ByteBuffer,
        channels: Int,
        pcmEncoding: Int
    ): FloatArray {
        val safeChannels = if (channels <= 0) 1 else channels
        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatBuf = buffer.asFloatBuffer()
            val totalSamples = floatBuf.remaining()
            val frames = totalSamples / safeChannels
            val out = FloatArray(frames * 2)
            for (f in 0 until frames) {
                val base = f * safeChannels
                val l = floatBuf.get(base).coerceIn(-1f, 1f)
                val r = if (safeChannels >= 2) floatBuf.get(base + 1).coerceIn(-1f, 1f) else l
                out[f * 2] = l
                out[f * 2 + 1] = r
            }
            out
        } else {
            val shortBuf = buffer.asShortBuffer()
            val totalSamples = shortBuf.remaining()
            val frames = totalSamples / safeChannels
            val out = FloatArray(frames * 2)
            for (f in 0 until frames) {
                val base = f * safeChannels
                val l = shortBuf.get(base).toFloat() / 32768f
                val r = if (safeChannels >= 2) shortBuf.get(base + 1).toFloat() / 32768f else l
                out[f * 2] = l
                out[f * 2 + 1] = r
            }
            out
        }
    }

    private fun resampleStereoLinear(
        input: FloatArray,
        inputFrames: Int,
        inRate: Int,
        outRate: Int
    ): FloatArray {
        val ratio = inRate.toDouble() / outRate.toDouble()
        val outFrames = (inputFrames / ratio).toInt().coerceAtLeast(1)
        val output = FloatArray(outFrames * 2)
        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inputFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inputFrames - 1)
            val frac = (srcPos - idx0).toFloat()

            val l0 = input[idx0 * 2]
            val r0 = input[idx0 * 2 + 1]
            val l1 = input[idx1 * 2]
            val r1 = input[idx1 * 2 + 1]

            output[i * 2] = l0 + (l1 - l0) * frac
            output[i * 2 + 1] = r0 + (r1 - r0) * frac
        }
        return output
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    return cursor.getString(idx)?.substringBeforeLast('.') ?: "Unknown Track"
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Unknown Track"
    }
}