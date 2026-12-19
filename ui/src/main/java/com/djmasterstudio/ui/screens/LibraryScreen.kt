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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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

data class LibraryTrack(val title: String, val uri: Uri, val durationSec: Double = 0.0)

private val LibBg = Color(0xFF0A0A0C)
private val LibPanel = Color(0xFF16181F)
private val LibBorder = Color(0xFF2B2F3C)
private val LibRed = Color(0xFFFF1744)
private val LibCyan = Color(0xFF00E5FF)
private val LibGold = Color(0xFFFFC107)
private val LibText = Color(0xFFF5F6FA)
private val LibSub = Color(0xFF9AA0B0)

private val BpmRxA = Regex("""(?i)\b(\d{2,3}(?:\.\d)?)\s*bpm\b""")
private val BpmRxB = Regex("""(?i)\bbpm[\s_\-:]+(\d{2,3}(?:\.\d)?)\b""")
private val Sources = listOf("Local Music", "Files", "Spotify", "Apple Music", "TIDAL", "SoundCloud", "Beatport")

private fun titleBpm(t: String): Float? =
    (BpmRxA.find(t)?.groupValues?.get(1) ?: BpmRxB.find(t)?.groupValues?.get(1))
        ?.toFloatOrNull()?.takeIf { it in 60f..200f }

private fun fmtDur(sec: Double): String {
    val s = sec.coerceAtLeast(0.0).toInt()
    return if (s <= 0) "--:--" else "%02d:%02d".format(s / 60, s % 60)
}

private fun readBpmCache(c: Context): Map<String, Float> =
    c.getSharedPreferences("baba_bpm_cache", Context.MODE_PRIVATE).all
        .mapNotNull { (k, v) -> (v as? Float)?.takeIf { it in 60f..200f }?.let { k to it } }.toMap()

private fun writeBpmCache(c: Context, k: String, b: Float) {
    c.getSharedPreferences("baba_bpm_cache", Context.MODE_PRIVATE).edit().putFloat(k, b).apply()
}

@Composable
fun LibraryScreen(
    tracks: List<LibraryTrack>,
    targetDeck: Int = 0,
    onAddTrack: () -> Unit,
    onLoadDeckA: (LibraryTrack) -> Unit,
    onLoadDeckB: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val targetColor = if (targetDeck == 0) LibRed else LibCyan
    val targetLabel = if (targetDeck == 0) "DECK A" else "DECK B"
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) }
    var activeSource by remember { mutableStateOf("Local Music") }
    var folders by remember { mutableStateOf<List<MusicFolder>>(emptyList()) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var bpmMap by remember { mutableStateOf(readBpmCache(context)) }
    var busyUri by remember { mutableStateOf<String?>(null) }

    fun scanNow() {
        if (scanning) return; scanning = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { MusicFolderScanner.scanFolders(context) }
            folders = res
            if (selectedFolder == null || res.none { it.name == selectedFolder }) selectedFolder = res.firstOrNull()?.name
            scanning = false
        }
    }

    fun analyzeBpm(t: LibraryTrack) {
        val k = t.uri.toString(); if (busyUri != null) return; busyUri = k
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { BpmDetector.estimateBpm(PcmDecoder.decode(context, t.uri, 22050).interleavedStereo, 22050).bpm }.getOrNull()
            }
            if (found != null && found in 60f..200f) { writeBpmCache(context, k, found); bpmMap = bpmMap + (k to found) }
            busyUri = null
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasPerm = ok; if (ok) scanNow()
    }
    LaunchedEffect(hasPerm) { if (hasPerm && folders.isEmpty()) scanNow() }

    val activeTracks = remember(folders, selectedFolder, tracks, activeSource, query) {
        val q = query.trim()
        val base = when {
            activeSource == "Files" -> tracks
            q.isNotEmpty() -> folders.flatMap { it.tracks }.map { LibraryTrack(it.title, it.uri, it.durationSec) } + tracks
            else -> folders.firstOrNull { it.name == selectedFolder }?.tracks?.map { LibraryTrack(it.title, it.uri, it.durationSec) } ?: tracks
        }
        if (q.isEmpty()) base else base.filter { it.title.contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().background(LibBg).padding(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("LOAD → $targetLabel  •  $activeSource", color = targetColor, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Row(Modifier.weight(1f).padding(horizontal = 8.dp).height(26.dp).background(LibPanel, RoundedCornerShape(13.dp)).border(1.dp, if (query.isNotEmpty()) targetColor else LibBorder, RoundedCornerShape(13.dp)).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Search songs...", color = LibSub, fontSize = 10.sp)
                    BasicTextField(value = query, onValueChange = { query = it }, singleLine = true, textStyle = TextStyle(color = LibText, fontSize = 10.sp), cursorBrush = SolidColor(targetColor), modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty()) Text("✕", color = LibSub, fontSize = 11.sp, modifier = Modifier.clickable { query = "" }.padding(start = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                PillBtn(if (hasPerm) "RESCAN" else "ALLOW", LibPanel, LibCyan) { if (hasPerm) scanNow() else permLauncher.launch(perm) }
                PillBtn("FILES +", targetColor, targetColor, onClick = onAddTrack)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LazyColumn(Modifier.width(122.dp).fillMaxHeight().background(LibPanel, RoundedCornerShape(10.dp)).border(1.dp, LibBorder, RoundedCornerShape(10.dp)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Text("SOURCES", color = LibSub, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp)) }
                items(Sources) { src ->
                    val sel = activeSource == src; val live = src == "Local Music" || src == "Files"
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (sel) targetColor.copy(0.2f) else LibBg).border(1.dp, if (sel) targetColor else LibBorder, RoundedCornerShape(6.dp)).clickable {
                        activeSource = src; if (src == "Files") onAddTrack()
                    }.padding(horizontal = 7.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(src, color = if (live) LibText else LibSub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (sel) Text("✓", color = LibCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().background(LibPanel, RoundedCornerShape(10.dp)).border(1.dp, LibBorder, RoundedCornerShape(10.dp)).padding(6.dp)) {
                if (activeSource == "Local Music" && folders.isNotEmpty() && query.isEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        folders.forEach { f ->
                            val active = selectedFolder == f.name
                            PillBtn("${f.name} (${f.tracks.size})", if (active) targetColor.copy(0.25f) else LibBg, if (active) targetColor else LibBorder) { selectedFolder = f.name }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (activeSource != "Local Music" && activeSource != "Files") {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("$activeSource needs official API & subscription.\nUse Local Music or Files for offline mixing.", color = LibSub, fontSize = 11.sp)
                    }
                } else if (activeTracks.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (!hasPerm) "Tap ALLOW to load phone folders" else if (scanning) "Scanning..." else "No matching songs", color = LibSub, fontSize = 11.sp)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(activeTracks) { t ->
                            val k = t.uri.toString(); val bpm = bpmMap[k] ?: titleBpm(t.title); val busy = busyUri == k
                            Row(Modifier.fillMaxWidth().background(LibBg, RoundedCornerShape(8.dp)).border(1.dp, LibBorder, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, color = LibText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(fmtDur(t.durationSec), color = LibSub, fontSize = 9.sp)
                                }
                                PillBtn(if (busy) "..." else if (bpm != null) "${bpm.toInt()} BPM" else "? BPM", LibPanel, if (bpm != null) LibGold else LibBorder) { if (bpm == null) analyzeBpm(t) }
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.size(28.dp).clip(CircleShape).background(targetColor).clickable { if (targetDeck == 0) onLoadDeckA(t) else onLoadDeckB(t) }, contentAlignment = Alignment.Center) {
                                    Text("+", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillBtn(label: String, bg: Color, border: Color, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).border(1.dp, border, RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 4.dp)) {
        Text(label, color = LibText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}