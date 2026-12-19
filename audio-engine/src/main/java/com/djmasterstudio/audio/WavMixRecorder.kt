package com.djmasterstudio.audio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object WavMixRecorder {
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private var tempFile: File? = null
    private var fileName: String = ""
    private var sampleRate: Int = 48000
    private var totalFrames: Long = 0L

    fun isRecording(): Boolean = running.get()

    fun getElapsedSec(): Long {
        val sr = sampleRate.coerceAtLeast(1)
        return totalFrames / sr
    }

    fun start(context: Context): Boolean {
        if (running.get()) return true
        sampleRate = NativeAudioEngine.getSampleRate().coerceAtLeast(44100)
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        fileName = "BABA_Mix_$ts.wav"
        tempFile = File(context.cacheDir, fileName)
        totalFrames = 0L

        val out = BufferedOutputStream(FileOutputStream(tempFile!!), 64 * 1024)
        out.write(ByteArray(44)) // Placeholder WAV header

        NativeAudioEngine.setRecording(true)
        running.set(true)

        workerThread = Thread {
            val floatBuf = FloatArray(4096 * 2)
            val pcmBuf = ByteArray(4096 * 4)
            try {
                while (running.get() || true) {
                    val readFrames = NativeAudioEngine.readRecordedFrames(floatBuf, 4096)
                    if (readFrames > 0) {
                        var b = 0
                        for (i in 0 until readFrames * 2) {
                            val clamped = floatBuf[i].coerceIn(-1f, 1f)
                            val s = (clamped * 32767f).toInt()
                            pcmBuf[b++] = (s and 0xFF).toByte()
                            pcmBuf[b++] = ((s shr 8) and 0xFF).toByte()
                        }
                        out.write(pcmBuf, 0, b)
                        totalFrames += readFrames
                    } else if (!running.get()) {
                        break
                    } else {
                        Thread.sleep(10)
                    }
                }
            } finally {
                out.flush()
                out.close()
            }
        }.apply {
            name = "BabaWavWriter"
            start()
        }
        return true
    }

    fun stop(context: Context): String? {
        if (!running.get()) return null
        NativeAudioEngine.setRecording(false)
        running.set(false)
        workerThread?.join(2000)
        workerThread = null

        val wav = tempFile ?: return null
        tempFile = null
        if (!wav.exists() || totalFrames <= 0L) {
            wav.delete()
            return null
        }

        patchWavHeader(wav, totalFrames * 4L, sampleRate, 2, 16)
        val saved = saveToMusicFolder(context, wav, fileName)
        wav.delete()
        return if (saved) "Music/BABA_Recordings/$fileName" else null
    }

    private fun patchWavHeader(file: File, dataBytes: Long, sr: Int, ch: Int, bits: Int) {
        val byteRate = sr * ch * (bits / 8)
        val blockAlign = ch * (bits / 8)
        val header = ByteArray(44)
        fun putStr(pos: Int, s: String) = s.forEachIndexed { i, c -> header[pos + i] = c.code.toByte() }
        fun putInt(pos: Int, v: Int) {
            header[pos] = (v and 0xFF).toByte()
            header[pos + 1] = ((v shr 8) and 0xFF).toByte()
            header[pos + 2] = ((v shr 16) and 0xFF).toByte()
            header[pos + 3] = ((v shr 24) and 0xFF).toByte()
        }
        fun putShort(pos: Int, v: Int) {
            header[pos] = (v and 0xFF).toByte()
            header[pos + 1] = ((v shr 8) and 0xFF).toByte()
        }
        putStr(0, "RIFF")
        putInt(4, (36L + dataBytes).toInt())
        putStr(8, "WAVE")
        putStr(12, "fmt ")
        putInt(16, 16)
        putShort(20, 1)
        putShort(22, ch)
        putInt(24, sr)
        putInt(28, byteRate)
        putShort(32, blockAlign)
        putShort(34, bits)
        putStr(36, "data")
        putInt(40, dataBytes.toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private fun saveToMusicFolder(context: Context, src: File, name: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/BABA_Recordings")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { dst -> src.inputStream().use { it.copyTo(dst) } }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "BABA_Recordings")
                dir.mkdirs()
                src.copyTo(File(dir, name), overwrite = true)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}