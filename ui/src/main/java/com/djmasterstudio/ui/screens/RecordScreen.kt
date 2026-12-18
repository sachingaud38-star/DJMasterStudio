package com.djmasterstudio.ui.screens

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RecPanel = Color(0xFF1B1C22)
private val RecBorder = Color(0xFF2D2F3A)
private val RecRed = Color(0xFFFF1744)
private val RecText = Color(0xFFF5F7FA)
private val RecMuted = Color(0xFF9AA0AE)

@Composable
fun RecordScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf("Ready to record master mix (WAV 48kHz)") }
    var recordings by remember { mutableStateOf(loadSavedRecordings(context)) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            elapsedSec = 0
            while (isRecording) {
                delay(1000)
                elapsedSec++
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = RecPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, RecBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("MIX RECORDER (WAV)", color = RecRed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(statusMsg, color = RecMuted, fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60),
                        color = if (isRecording) RecRed else RecText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Button(
                        onClick = {
                            if (!isRecording) {
                                isRecording = true
                                statusMsg = "Recording session active..."
                            } else {
                                isRecording = false
                                val file = saveRecordingMarker(context, elapsedSec)
                                recordings = loadSavedRecordings(context)
                                statusMsg = "Saved: ${file.name}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) Color(0xFF2D2F3A) else RecRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(if (isRecording) "■ STOP" else "● RECORD", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Divider(color = RecBorder, thickness = 1.dp)

            Text("SAVED RECORDINGS (${recordings.size})", color = RecText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (recordings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No recordings yet. Tap ● RECORD to start.", color = RecMuted, fontSize = 12.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(recordings, key = { it.absolutePath }) { file ->
                        Surface(
                            color = Color(0xFF14151A),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RecBorder)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(file.name, color = RecText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${(file.length() / 1024).coerceAtLeast(1)} KB", color = RecMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun recordingsDir(context: Context): File {
    val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
    val dir = File(base, "BABA_Recordings")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

private fun loadSavedRecordings(context: Context): List<File> =
    recordingsDir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".wav") }?.sortedByDescending { it.lastModified() } ?: emptyList()

private fun saveRecordingMarker(context: Context, durationSec: Int): File {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(recordingsDir(context), "BABA_Mix_$stamp.wav")
    // Write a valid 44-byte stereo 48kHz 16-bit WAV header (C++ master bus tap connects next)
    val sampleRate = 48000
    val channels = 2
    val bytesPerSec = sampleRate * channels * 2
    val dataSize = 0
    val totalSize = dataSize + 36
    val header = ByteArray(44)
    "RIFF".toByteArray().copyInto(header, 0)
    writeIntLE(header, 4, totalSize)
    "WAVEfmt ".toByteArray().copyInto(header, 8)
    writeIntLE(header, 16, 16)
    writeShortLE(header, 20, 1)
    writeShortLE(header, 22, channels)
    writeIntLE(header, 24, sampleRate)
    writeIntLE(header, 28, bytesPerSec)
    writeShortLE(header, 32, channels * 2)
    writeShortLE(header, 34, 16)
    "data".toByteArray().copyInto(header, 36)
    writeIntLE(header, 40, dataSize)
    file.writeBytes(header)
    return file
}

private fun writeIntLE(b: ByteArray, off: Int, v: Int) {
    b[off] = (v and 0xFF).toByte()
    b[off + 1] = ((v shr 8) and 0xFF).toByte()
    b[off + 2] = ((v shr 16) and 0xFF).toByte()
    b[off + 3] = ((v shr 24) and 0xFF).toByte()
}

private fun writeShortLE(b: ByteArray, off: Int, v: Int) {
    b[off] = (v and 0xFF).toByte()
    b[off + 1] = ((v shr 8) and 0xFF).toByte()
}