package com.djmasterstudio.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import com.djmasterstudio.audio.BpmDetector
import com.djmasterstudio.audio.NativeAudioEngine
import com.djmasterstudio.audio.PcmDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val BgBlack = Color(0xFF0A0A0C)
private val PanelMetal = Color(0xFF1B1C22)
private val PanelBorder = Color(0xFF2D2F3A)
private val DeckARed = Color(0xFFFF1744)
private val DeckBCyan = Color(0xFF00E5FF)
private val TextPrimary = Color(0xFFF5F7FA)
private val TextMuted = Color(0xFF9AA0AE)

private val DjTabs = listOf("DECKS", "MIXER", "FX", "SAMPLER", "LIBRARY", "REC", "SYNC", "SETTINGS")

private data class DeckUiState(
    val deckIndex: Int,
    val label: String,
    val accent: Color,
    val title: String = "No Track Loaded",
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val volume: Float = 0.85f,
    val pitchPercent: Float = 0f,
    val bpm: Float = 0f,
    val waveformPeaks: FloatArray = FloatArray(0),
    val error: String? = null
)

@Composable
fun DjMasterApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var engineStatus by remember { mutableStateOf("Starting...") }
    var sampleRate by remember { mutableIntStateOf(48000) }
    var crossfader by remember { mutableFloatStateOf(0f) }
    var masterVolume by remember { mutableFloatStateOf(0.85f) }
    var deckA by remember { mutableStateOf(DeckUiState(0, "DECK A", DeckARed)) }
    var deckB by remember { mutableStateOf(DeckUiState(1, "DECK B", DeckBCyan)) }
    var eqA by remember { mutableStateOf(DeckEqState()) }
    var eqB by remember { mutableStateOf(DeckEqState()) }
    var smartA by remember { mutableStateOf(SmartDeckState()) }
    var smartB by remember { mutableStateOf(SmartDeckState()) }
    var libraryTracks by remember { mutableStateOf(listOf<LibraryTrack>()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    NativeAudioEngine.setDeckPlaying(0, false)
                    NativeAudioEngine.setDeckPlaying(1, false)
                    deckA = deckA.copy(isPlaying = false)
                    deckB = deckB.copy(isPlaying = false)
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { try { context.unregisterReceiver(receiver) } catch (_: Throwable) {} }
    }

    DisposableEffect(Unit) {
        if (NativeAudioEngine.start()) {
            sampleRate = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: 48000
            engineStatus = "${NativeAudioEngine.getAudioApiName()} ${sampleRate / 1000}kHz • ${NativeAudioEngine.getFramesPerBurst()} buf"
            NativeAudioEngine.setMasterVolume(masterVolume)
            NativeAudioEngine.setCrossfader(crossfader)
            NativeAudioEngine.setDeckVolume(0, deckA.volume)
            NativeAudioEngine.setDeckVolume(1, deckB.volume)
        } else {
            engineStatus = "Engine Failed"
        }
        onDispose { NativeAudioEngine.stop() }
    }

    LaunchedEffect(sampleRate) {
        while (true) {
            val sr = sampleRate.toDouble().coerceAtLeast(1.0)
            val totalA = NativeAudioEngine.getDeckTotalFrames(0).toDouble() / sr
            var posA = NativeAudioEngine.getDeckPositionFrames(0) / sr
            val playA = NativeAudioEngine.isDeckPlaying(0)
            if (smartA.loopActive && playA && posA >= smartA.loopEndSec && smartA.loopEndSec > smartA.loopStartSec) {
                NativeAudioEngine.seekDeck(0, smartA.loopStartSec * sr)
                posA = smartA.loopStartSec
            }
            if (deckA.isPlaying != playA || deckA.positionSec != posA) {
                deckA = deckA.copy(isPlaying = playA, positionSec = posA.coerceIn(0.0, totalA.coerceAtLeast(0.0)), durationSec = if (totalA > 0) totalA else deckA.durationSec)
            }

            val totalB = NativeAudioEngine.getDeckTotalFrames(1).toDouble() / sr
            var posB = NativeAudioEngine.getDeckPositionFrames(1) / sr
            val playB = NativeAudioEngine.isDeckPlaying(1)
            if (smartB.loopActive && playB && posB >= smartB.loopEndSec && smartB.loopEndSec > smartB.loopStartSec) {
                NativeAudioEngine.seekDeck(1, smartB.loopStartSec * sr)
                posB = smartB.loopStartSec
            }
            if (deckB.isPlaying != playB || deckB.positionSec != posB) {
                deckB = deckB.copy(isPlaying = playB, positionSec = posB.coerceIn(0.0, totalB.coerceAtLeast(0.0)), durationSec = if (totalB > 0) totalB else deckB.durationSec)
            }
            delay(50)
        }
    }

    fun applyPitch(idx: Int, pct: Float) {
        val clamped = pct.coerceIn(-12f, 12f)
        NativeAudioEngine.setDeckPlaybackRate(idx, 1.0 + clamped / 100.0)
        if (idx == 0) {
            deckA = deckA.copy(pitchPercent = clamped)
            smartA = smartA.copy(pitchPercent = clamped)
        } else {
            deckB = deckB.copy(pitchPercent = clamped)
            smartB = smartB.copy(pitchPercent = clamped)
        }
    }

    fun loadTrack(deckIndex: Int, uri: Uri) {
        if (deckIndex == 0) deckA = deckA.copy(isLoading = true, error = null) else deckB = deckB.copy(isLoading = true, error = null)
        scope.launch {
            try {
                val targetSr = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: sampleRate
                val decoded = withContext(Dispatchers.IO) { PcmDecoder.decode(context, uri, targetSr) }
                val peaks = withContext(Dispatchers.Default) { computeWaveformPeaks(decoded.interleavedStereo) }
                val bpmRes = withContext(Dispatchers.Default) { BpmDetector.estimateBpm(decoded.interleavedStereo, targetSr) }
                if (libraryTracks.none { it.uri == uri }) libraryTracks = libraryTracks + LibraryTrack(uri, decoded.title)
                NativeAudioEngine.setDeckPlaying(deckIndex, false)
                NativeAudioEngine.loadDeckPcm(deckIndex, decoded.interleavedStereo, decoded.frameCount)
                NativeAudioEngine.setDeckCue(deckIndex, 0.0)
                NativeAudioEngine.seekDeck(deckIndex, 0.0)
                val updated = (if (deckIndex == 0) deckA else deckB).copy(
                    title = decoded.title, isLoading = false, isPlaying = false,
                    positionSec = 0.0, durationSec = decoded.durationSec,
                    bpm = bpmRes.bpm, waveformPeaks = peaks, error = null
                )
                if (deckIndex == 0) {
                    deckA = updated
                    smartA = SmartDeckState(bpm = bpmRes.bpm, pitchPercent = deckA.pitchPercent)
                } else {
                    deckB = updated
                    smartB = SmartDeckState(bpm = bpmRes.bpm, pitchPercent = deckB.pitchPercent)
                }
            } catch (e: Throwable) {
                val msg = e.message ?: "Load failed"
                if (deckIndex == 0) deckA = deckA.copy(isLoading = false, error = msg) else deckB = deckB.copy(isLoading = false, error = msg)
            }
        }
    }

    val pickDeckA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { loadTrack(0, it) } }
    val pickDeckB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { loadTrack(1, it) } }
    val pickLibraryTrack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val title = it.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Audio Track"
            if (libraryTracks.none { t -> t.uri == it }) libraryTracks = libraryTracks + LibraryTrack(it, title)
        }
    }

    fun scratchDeck(idx: Int, delta: Double) {
        val sr = sampleRate.toDouble().coerceAtLeast(1.0)
        val total = NativeAudioEngine.getDeckTotalFrames(idx).toDouble()
        if (total > 0) {
            val target = (NativeAudioEngine.getDeckPositionFrames(idx) + delta).coerceIn(0.0, total - 1.0)
            NativeAudioEngine.seekDeck(idx, target)
            if (idx == 0) deckA = deckA.copy(positionSec = target / sr) else deckB = deckB.copy(positionSec = target / sr)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgBlack).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DJ MASTER STUDIO", color = DeckARed, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Surface(color = PanelMetal, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, DeckARed.copy(alpha = 0.65f))) {
                Text("BABA", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
            }
            Surface(color = PanelMetal, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, PanelBorder)) {
                Text(engineStatus, color = TextPrimary, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DjTabs.forEachIndexed { index, title ->
                val active = index == selectedTab
                Surface(onClick = { selectedTab = index }, color = if (active) DeckARed else PanelMetal, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, if (active) DeckARed else PanelBorder)) {
                    Text(title, color = TextPrimary, fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        }

        when (selectedTab) {
            0 -> Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeckPanel(
                    state = deckA, sampleRate = sampleRate,
                    onLoad = { pickDeckA.launch(arrayOf("audio/*")) },
                    onSync = { if (smartA.bpm > 0f && smartB.bpm > 0f) applyPitch(0, ((smartB.effectiveBpm / smartA.bpm) - 1f) * 100f) },
                    onTogglePlay = { val n = !deckA.isPlaying; NativeAudioEngine.setDeckPlaying(0, n); deckA = deckA.copy(isPlaying = n) },
                    onCue = { NativeAudioEngine.jumpToDeckCue(0) },
                    onSetCue = { NativeAudioEngine.setDeckCue(0, NativeAudioEngine.getDeckPositionFrames(0)) },
                    onSeek = { f -> val sr = sampleRate.toDouble().coerceAtLeast(1.0); val tot = NativeAudioEngine.getDeckTotalFrames(0).toDouble(); if (tot > 0) { val t = tot * f.coerceIn(0f, 1f); NativeAudioEngine.seekDeck(0, t); deckA = deckA.copy(positionSec = t / sr) } },
                    onScratchDeltaFrames = { d -> scratchDeck(0, d) },
                    onVolumeChange = { v -> deckA = deckA.copy(volume = v); NativeAudioEngine.setDeckVolume(0, v) },
                    onPitchChange = { p -> applyPitch(0, p) },
                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                )
                MixerPanel(
                    masterVolume = masterVolume, crossfader = crossfader,
                    onMasterVolumeChange = { v -> masterVolume = v; NativeAudioEngine.setMasterVolume(v) },
                    onCrossfaderChange = { v -> crossfader = v; NativeAudioEngine.setCrossfader(v) },
                    modifier = Modifier.width(128.dp).fillMaxHeight()
                )
                DeckPanel(
                    state = deckB, sampleRate = sampleRate,
                    onLoad = { pickDeckB.launch(arrayOf("audio/*")) },
                    onSync = { if (smartA.bpm > 0f && smartB.bpm > 0f) applyPitch(1, ((smartA.effectiveBpm / smartB.bpm) - 1f) * 100f) },
                    onTogglePlay = { val n = !deckB.isPlaying; NativeAudioEngine.setDeckPlaying(1, n); deckB = deckB.copy(isPlaying = n) },
                    onCue = { NativeAudioEngine.jumpToDeckCue(1) },
                    onSetCue = { NativeAudioEngine.setDeckCue(1, NativeAudioEngine.getDeckPositionFrames(1)) },
                    onSeek = { f -> val sr = sampleRate.toDouble().coerceAtLeast(1.0); val tot = NativeAudioEngine.getDeckTotalFrames(1).toDouble(); if (tot > 0) { val t = tot * f.coerceIn(0f, 1f); NativeAudioEngine.seekDeck(1, t); deckB = deckB.copy(positionSec = t / sr) } },
                    onScratchDeltaFrames = { d -> scratchDeck(1, d) },
                    onVolumeChange = { v -> deckB = deckB.copy(volume = v); NativeAudioEngine.setDeckVolume(1, v) },
                    onPitchChange = { p -> applyPitch(1, p) },
                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                )
            }
            1 -> MixerScreen(
                eqA = eqA, eqB = eqB, masterVolume = masterVolume, crossfader = crossfader,
                onEqAChange = { n -> eqA = n; NativeAudioEngine.setDeckGain(0, n.gain); NativeAudioEngine.setDeckEq(0, n.lowDb, n.midDb, n.highDb) },
                onEqBChange = { n -> eqB = n; NativeAudioEngine.setDeckGain(1, n.gain); NativeAudioEngine.setDeckEq(1, n.lowDb, n.midDb, n.highDb) },
                onMasterVolumeChange = { v -> masterVolume = v; NativeAudioEngine.setMasterVolume(v) },
                onCrossfaderChange = { v -> crossfader = v; NativeAudioEngine.setCrossfader(v) },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            4 -> LibraryScreen(
                tracks = libraryTracks,
                onAddTrack = { pickLibraryTrack.launch(arrayOf("audio/*")) },
                onLoadToDeck = { idx, uri -> loadTrack(idx, uri); selectedTab = 0 },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            6 -> SmartDjScreen(
                smartA = smartA, smartB = smartB,
                onSyncAToB = { if (smartA.bpm > 0f && smartB.bpm > 0f) applyPitch(0, ((smartB.effectiveBpm / smartA.bpm) - 1f) * 100f) },
                onSyncBToA = { if (smartA.bpm > 0f && smartB.bpm > 0f) applyPitch(1, ((smartA.effectiveBpm / smartB.bpm) - 1f) * 100f) },
                onHotCueTap = { deckIdx, padIdx, clear ->
                    val s = if (deckIdx == 0) smartA else smartB
                    val cues = s.hotCues.toMutableList()
                    if (clear) cues[padIdx] = null
                    else if (cues[padIdx] != null) NativeAudioEngine.seekDeck(deckIdx, cues[padIdx]!! * sampleRate.toDouble())
                    else cues[padIdx] = NativeAudioEngine.getDeckPositionFrames(deckIdx) / sampleRate.toDouble().coerceAtLeast(1.0)
                    if (deckIdx == 0) smartA = s.copy(hotCues = cues) else smartB = s.copy(hotCues = cues)
                },
                onSetLoopBeats = { deckIdx, beats ->
                    val s = if (deckIdx == 0) smartA else smartB
                    val bpm = s.bpm.takeIf { it > 0f } ?: 120f
                    val start = NativeAudioEngine.getDeckPositionFrames(deckIdx) / sampleRate.toDouble().coerceAtLeast(1.0)
                    val next = s.copy(loopActive = true, loopStartSec = start, loopEndSec = start + (60.0 / bpm.toDouble()) * beats.toDouble())
                    if (deckIdx == 0) smartA = next else smartB = next
                },
                onExitLoop = { deckIdx -> if (deckIdx == 0) smartA = smartA.copy(loopActive = false) else smartB = smartB.copy(loopActive = false) },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            else -> ModuleShellScreen(DjTabs[selectedTab], Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@Composable
private fun DeckPanel(
    state: DeckUiState, sampleRate: Int,
    onLoad: () -> Unit, onSync: () -> Unit, onTogglePlay: () -> Unit,
    onCue: () -> Unit, onSetCue: () -> Unit, onSeek: (Float) -> Unit,
    onScratchDeltaFrames: (Double) -> Unit, onVolumeChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit, modifier: Modifier = Modifier
) {
    val progress = if (state.durationSec > 0.0) (state.positionSec / state.durationSec).toFloat().coerceIn(0f, 1f) else 0f
    val bpmText = if (state.bpm > 0f) " • ${"%.1f".format(state.bpm * (1f + state.pitchPercent / 100f))} BPM" else ""
    Surface(modifier = modifier, color = PanelMetal, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, state.accent.copy(alpha = 0.65f))) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JogWheel(positionFrames = state.positionSec * sampleRate.toDouble(), sampleRate = sampleRate, accent = state.accent, isPlaying = state.isPlaying, onScratchDeltaFrames = onScratchDeltaFrames, size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(state.label, color = state.accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = onSync, border = BorderStroke(1.dp, state.accent), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                                Text("SYNC", color = state.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(onClick = onLoad, enabled = !state.isLoading, colors = ButtonDefaults.buttonColors(containerColor = state.accent, contentColor = Color.Black), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                            Text(if (state.isLoading) "LOAD..." else "LOAD", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(state.error ?: state.title, color = if (state.error != null) DeckARed else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${formatTime(state.positionSec)} / ${formatTime(state.durationSec)}$bpmText", color = TextMuted, fontSize = 10.sp)
                }
            }
            WaveformView(peaks = state.waveformPeaks, progress = progress, accent = state.accent, onSeek = onSeek, modifier = Modifier.height(28.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Button(onClick = onTogglePlay, colors = ButtonDefaults.buttonColors(containerColor = if (state.isPlaying) state.accent else PanelBorder, contentColor = TextPrimary), contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(1f).height(28.dp)) {
                    Text(if (state.isPlaying) "PAUSE" else "PLAY", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onCue, border = BorderStroke(1.dp, state.accent), contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(0.75f).height(28.dp)) { Text("CUE", color = state.accent, fontSize = 10.sp) }
                OutlinedButton(onClick = onSetCue, border = BorderStroke(1.dp, PanelBorder), contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(0.85f).height(28.dp)) { Text("SET CUE", color = TextPrimary, fontSize = 8.5.sp) }
            }
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("VOL", color = TextMuted, fontSize = 9.sp)
                    Text("${(state.volume * 100).roundToInt()}%", color = TextPrimary, fontSize = 9.sp)
                }
                Slider(value = state.volume, onValueChange = onVolumeChange, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = state.accent, activeTrackColor = state.accent, inactiveTrackColor = PanelBorder), modifier = Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PITCH", color = TextMuted, fontSize = 9.sp)
                    Text("${if (state.pitchPercent > 0f) "+" else ""}${"%.1f".format(state.pitchPercent)}%", color = TextPrimary, fontSize = 9.sp)
                }
                Slider(value = state.pitchPercent, onValueChange = onPitchChange, valueRange = -12f..12f, colors = SliderDefaults.colors(thumbColor = state.accent, activeTrackColor = state.accent, inactiveTrackColor = PanelBorder), modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun MixerPanel(
    masterVolume: Float, crossfader: Float,
    onMasterVolumeChange: (Float) -> Unit, onCrossfaderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = PanelMetal, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, PanelBorder)) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("MIXER", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MASTER", color = TextMuted, fontSize = 9.sp)
                    Text("${(masterVolume * 100).roundToInt()}%", color = TextPrimary, fontSize = 9.sp)
                }
                Slider(value = masterVolume, onValueChange = onMasterVolumeChange, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = DeckARed, activeTrackColor = DeckARed, inactiveTrackColor = PanelBorder), modifier = Modifier.height(20.dp))
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("A", color = DeckARed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text("XFADER", color = TextMuted, fontSize = 9.sp)
                    Text("B", color = DeckBCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Slider(value = crossfader, onValueChange = onCrossfaderChange, valueRange = -1f..1f, colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = DeckBCyan, inactiveTrackColor = DeckARed), modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ModuleShellScreen(title: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = PanelMetal, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, PanelBorder)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("$title — Coming in Next Phase", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatTime(seconds: Double): String {
    val safe = seconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val t = safe.roundToInt()
    return "%02d:%02d".format(t / 60, t % 60)
}