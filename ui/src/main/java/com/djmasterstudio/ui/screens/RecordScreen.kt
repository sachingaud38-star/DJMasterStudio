package com.djmasterstudio.ui.screens

import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import com.djmasterstudio.audio.WavMixRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val RecPanel = Color(0xFF1B1C22)
private val RecBorder = Color(0xFF2D2F3A)
private val RecRed = Color(0xFFFF1744)
private val RecText = Color(0xFFF5F7FA)
private val RecMuted = Color(0xFF9AA0AE)

private data class SavedRec(val name: String, val sizeBytes: Long)

@Composable
fun RecordScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRecording by remember { mutableStateOf(WavMixRecorder.isRecording()) }
    var elapsedSec by remember { mutableLongStateOf(WavMixRecorder.getElapsedSec()) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMsg by remember {
        mutableStateOf(if (isRecording) "Recording live master mix..." else "Ready to record live mix (WAV 48kHz)")
    }
    var recordings by remember { mutableStateOf(loadSavedRecordings(context)) }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsedSec = WavMixRecorder.getElapsedSec()
            delay(500)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("LIVE MIX RECORDER (WAV)", color = RecRed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(statusMsg, color = RecMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60),
                        color = if (isRecording) RecRed else RecText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            if (!isRecording) {
                                if (WavMixRecorder.start(context)) {
                                    isRecording = true
                                    elapsedSec = 0L
                                    statusMsg = "Recording live master mix..."
                                } else {
                                    statusMsg = "Could not start recording"
                                }
                            } else {
                                isRecording = false
                                isSaving = true
                                statusMsg = "Saving WAV file..."
                                scope.launch {
                                    val savedPath = withContext(Dispatchers.IO) { WavMixRecorder.stop(context) }
                                    recordings = withContext(Dispatchers.IO) { loadSavedRecordings(context) }
                                    isSaving = false
                                    statusMsg = if (savedPath != null) "Saved: $savedPath" else "No audio captured"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) Color(0xFF2D2F3A) else RecRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            text = when {
                                isSaving -> "SAVING..."
                                isRecording -> "■ STOP"
                                else -> "● RECORD"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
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
                    items(recordings, key = { it.name }) { rec ->
                        val sizeLabel = if (rec.sizeBytes >= 1024L * 1024L) {
                            "%.1f MB".format(rec.sizeBytes / (1024f * 1024f))
                        } else {
                            "${(rec.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                        }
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
                                Text(rec.name, color = RecText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(sizeLabel, color = RecMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadSavedRecordings(context: Context): List<SavedRec> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val list = mutableListOf<SavedRec>()
        val cols = arrayOf(MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE)
        val sel = "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("BABA_Mix_%.wav")
        val sort = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, sel, args, sort)?.use { c ->
            val nameIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            while (c.moveToNext()) {
                val n = c.getString(nameIdx) ?: continue
                val s = c.getLong(sizeIdx)
                list.add(SavedRec(n, s))
            }
        }
        return list
    } else {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "BABA_Recordings")
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".wav") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { SavedRec(it.name, it.length()) }
            ?: emptyList()
    }
}