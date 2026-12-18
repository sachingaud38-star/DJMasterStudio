package com.djmasterstudio.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.djmasterstudio.audio.BpmDetector
import com.djmasterstudio.audio.MusicFolder
import com.djmasterstudio.audio.MusicFolderScanner
import com.djmasterstudio.audio.PcmDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryTrack(val title: String, val uri: Uri)

private val LibBg = Color(0xFF0A0A0C)
private val LibPanel = Color(0xFF16181F)
private val LibBorder = Color(0xFF2B2F3C)
private val LibRed = Color(0xFFFF1744)
private val LibCyan = Color(0xFF00E5FF)
private val LibGold = Color(0xFFFFC107)
private val LibText = Color(0xFFF5F6FA)
private val LibSub = Color(0xFF9AA0B0)

private val BpmRegexA = Regex("""(?i)\b(\d{2,3}(?:\.\d)?)\s*bpm\b""")
private val BpmRegexB = Regex("""(?i)\bbpm[\s_\-:]+(\d{2,3}(?:\.\d)?)\b""")

private fun parseBpmFromTitle(title: String): Float? {
    val raw = BpmRegexA.find(title)?.groupValues?.get(1)
        ?: BpmRegexB.find(title)?.groupValues?.get(1)
        ?: return null
    return raw.toFloatOrNull()?.takeIf { it in 60f..200f }
}

private fun loadBpmCache(context: Context): Map<String, Float> {
    val prefs = context.getSharedPreferences("baba_bpm_cache", Context.MODE_PRIVATE)
    return prefs.all.mapNotNull { (k, v) ->
        (v as? Float)?.takeIf { it in 60f..200f }?.let { k to it }
    }.toMap()
}

private fun saveBpmCache(context: Context, key: String, bpm: Float) {
    context.getSharedPreferences("baba_bpm_cache", Context.MODE_PRIVATE)
        .edit().putFloat(key, bpm).apply()
}

@Composable
fun LibraryScreen(
    tracks: List<LibraryTrack>,
    onAddTrack: () -> Unit,
    onLoadDeckA: (LibraryTrack) -> Unit,
    onLoadDeckB: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED)
    }
    var folders by remember { mutableStateOf<List<MusicFolder>>(emptyList()) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var bpmMap by remember { mutableStateOf(loadBpmCache(context)) }
    var detectingUri by remember { mutableStateOf<String?>(null) }

    fun scanNow() {
        if (isScanning) return
        isScanning = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { MusicFolderScanner.scanFolders(context) }
            folders = result
            if (selectedFolder == null || result.none { it.name == selectedFolder }) {
                selectedFolder = result.firstOrNull()?.name
            }
            isScanning = false
        }
    }

    fun detectBpm(track: LibraryTrack) {
        val key = track.uri.toString()
        if (detectingUri != null) return
        detectingUri = key
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    val decoded = PcmDecoder.decode(context, track.uri, 22050)
                    BpmDetector.estimateBpm(decoded.interleavedStereo, 22050).bpm
                }.getOrNull()
            }
            if (found != null && found in 60f..200f) {
                saveBpmCache(context, key, found)
                bpmMap = bpmMap + (key to found)
            }
            detectingUri = null
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) scanNow()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && folders.isEmpty()) scanNow()
    }

    val activeTracks = remember(folders, selectedFolder, tracks) {
        if (selectedFolder == "__ADDED__") tracks
        else folders.firstOrNull { it.name == selectedFolder }?.tracks
            ?.map { LibraryTrack(it.title, it.uri) } ?: tracks
    }

    Column(Modifier.fillMaxSize().background(LibBg).padding(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isScanning) "SCANNING FOLDERS..." else "MUSIC FOLDERS (${folders.size})",
                color = LibText, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill(if (hasPermission) "RESCAN" else "ALLOW FOLDERS", LibPanel, LibCyan) {
                    if (hasPermission) scanNow() else permLauncher.launch(perm)
                }
                ActionPill("+ ADD TRACK", LibRed, LibRed, onClick = onAddTrack)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(
                Modifier.width(168.dp).fillMaxHeight()
                    .background(LibPanel, RoundedCornerShape(10.dp))
                    .border(1.dp, LibBorder, RoundedCornerShape(10.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(folders, key = { it.name }) { folder ->
                    FolderRow(folder.name, folder.tracks.size, selectedFolder == folder.name) {
                        selectedFolder = folder.name
                    }
                }
                if (tracks.isNotEmpty()) {
                    item {
                        FolderRow("Added Manually", tracks.size, selectedFolder == "__ADDED__") {
                            selectedFolder = "__ADDED__"
                        }
                    }
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(LibPanel, RoundedCornerShape(10.dp))
                    .border(1.dp, LibBorder, RoundedCornerShape(10.dp))
                    .padding(6.dp)
            ) {
                if (activeTracks.isEmpty()) {
                    Text(
                        if (!hasPermission) "Tap ALLOW FOLDERS to load phone music"
                        else if (isScanning) "Loading music folders..."
                        else "No songs found in this folder",
                        color = LibSub, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(activeTracks) { track ->
                            val key = track.uri.toString()
                            val bpm = bpmMap[key] ?: parseBpmFromTitle(track.title)
                            val busy = detectingUri == key
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(LibBg, RoundedCornerShape(8.dp))
                                    .border(1.dp, LibBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    track.title, color = LibText, fontSize = 11.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(5.dp))
                                ActionPill(
                                    label = when {
                                        busy -> "..."
                                        bpm != null -> "${bpm.toInt()} BPM"
                                        else -> "? BPM"
                                    },
                                    bg = LibPanel,
                                    border = if (bpm != null) LibGold else LibBorder
                                ) { if (bpm == null) detectBpm(track) }
                                Spacer(Modifier.width(5.dp))
                                ActionPill("A", LibBg, LibRed) { onLoadDeckA(track) }
                                Spacer(Modifier.width(4.dp))
                                ActionPill("B", LibBg, LibCyan) { onLoadDeckB(track) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(name: String, count: Int, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
            .background(if (active) LibRed.copy(alpha = 0.2f) else LibBg)
            .border(1.dp, if (active) LibRed else LibBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = LibText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("$count", color = if (active) LibRed else LibSub, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionPill(label: String, bg: Color, border: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) { Text(label, color = LibText, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}