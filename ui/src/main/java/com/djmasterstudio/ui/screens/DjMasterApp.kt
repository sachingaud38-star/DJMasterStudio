package com.djmasterstudio.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.djmasterstudio.audio.BpmDetector
import com.djmasterstudio.audio.NativeAudioEngine
import com.djmasterstudio.audio.PcmDecoder
import com.djmasterstudio.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private val BgBlack = Color(0xFF0A0A0C)
private val PanelDark = Color(0xCC16181F)
private val PanelBorder = Color(0xFF2B2F3C)
private val NeonRed = Color(0xFFFF1744)
private val DeckCyan = Color(0xFF00E5FF)
private val TextPrimary = Color(0xFFF5F6FA)
private val TextSecondary = Color(0xFF9AA0B0)

private data class DeckUiState(
    val title: String = "Tap LOAD to pick song",
    val isLoading: Boolean = false,
    val error: String? = null,
    val isPlaying: Boolean = false,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val volume: Float = 0.85f,
    val pitchPercent: Float = 0f,
    val cueFrame: Double = 0.0,
    val firstBeatSec: Double = 0.0,
    val peaks: FloatArray = FloatArray(0),
    val bass: FloatArray = FloatArray(0),
    val totalFrames: Long = 0L
)

@Composable
fun DjMasterApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var targetLoadDeck by remember { mutableIntStateOf(0) }
    var engineStatus by remember { mutableStateOf("Starting...") }
    var sampleRate by remember { mutableIntStateOf(48000) }
    var burstFrames by remember { mutableIntStateOf(192) }
    var deckA by remember { mutableStateOf(DeckUiState()) }
    var deckB by remember { mutableStateOf(DeckUiState()) }
    var smartA by remember { mutableStateOf(SmartDeckState()) }
    var smartB by remember { mutableStateOf(SmartDeckState()) }
    var eqA by remember { mutableStateOf(DeckEqState()) }
    var eqB by remember { mutableStateOf(DeckEqState()) }
    var fxState by remember { mutableStateOf(MasterFxState()) }
    var libraryTracks by remember { mutableStateOf<List<LibraryTrack>>(emptyList()) }
    var masterVolume by remember { mutableFloatStateOf(0.85f) }
    var crossfader by remember { mutableFloatStateOf(0.5f) }
    var autoSyncLock by remember { mutableStateOf(true) }
    var autoFadeJob by remember { mutableStateOf<Job?>(null) }
    fun getDeck(i: Int) = if (i == 0) deckA else deckB
    fun setDeck(i: Int, d: DeckUiState) { if (i == 0) deckA = d else deckB = d }
    fun getSmart(i: Int) = if (i == 0) smartA else smartB
    fun setSmart(i: Int, s: SmartDeckState) { if (i == 0) smartA = s else smartB = s }

    fun applyPitch(i: Int, pct: Float) {
        val c = pct.coerceIn(-16f, 16f)
        setDeck(i, getDeck(i).copy(pitchPercent = c))
        setSmart(i, getSmart(i).copy(pitchPercent = c))
        NativeAudioEngine.setDeckPlaybackRate(i, 1.0 + c / 100.0)
    }

    fun applyEq(i: Int, eq: DeckEqState) {
        NativeAudioEngine.setDeckGain(i, eq.gain)
        NativeAudioEngine.setDeckEq(i, eq.lowDb, eq.midDb, eq.highDb)
    }

    fun syncDeck(t: Int, s: Int, alignPhase: Boolean = true) {
        val src = getSmart(s); val tgt = getSmart(t)
        if (src.bpm <= 0f || tgt.bpm <= 0f) return
        var ratio = src.effectiveBpm / tgt.bpm
        if (ratio > 1.5f) ratio /= 2f
        if (ratio < 0.67f) ratio *= 2f
        val neededPct = ((ratio - 1f) * 100f).coerceIn(-16f, 16f)
        applyPitch(t, neededPct)
        if (alignPhase && getDeck(s).totalFrames > 0L && getDeck(t).totalFrames > 0L) {
            val srcBeatSec = 60.0 / src.effectiveBpm
            val srcPos = (NativeAudioEngine.getDeckPositionFrames(s) / sampleRate.toDouble()) - getDeck(s).firstBeatSec
            val phase = ((srcPos % srcBeatSec) + srcBeatSec) % srcBeatSec / srcBeatSec
            val tgtEffBpm = tgt.bpm * (1.0 + neededPct / 100.0)
            val tgtBeatSec = 60.0 / tgtEffBpm
            val tgtOff = getDeck(t).firstBeatSec
            val tgtPos = (NativeAudioEngine.getDeckPositionFrames(t) / sampleRate.toDouble()) - tgtOff
            val snapped = (tgtOff + (floor(tgtPos / tgtBeatSec) + phase) * tgtBeatSec)
                .coerceIn(0.0, getDeck(t).durationSec)
            NativeAudioEngine.seekDeck(t, snapped * sampleRate)
        }
    }

    fun setPlaying(i: Int, p: Boolean) {
        NativeAudioEngine.setDeckPlaying(i, p)
        setDeck(i, getDeck(i).copy(isPlaying = p))
    }

    fun togglePlay(i: Int) {
        if (getDeck(i).totalFrames <= 0L) return
        val next = !getDeck(i).isPlaying
        val other = if (i == 0) 1 else 0
        if (next && autoSyncLock && getDeck(other).isPlaying) syncDeck(i, other, alignPhase = true)
        setPlaying(i, next)
    }

    fun setCue(i: Int) {
        val f = NativeAudioEngine.getDeckPositionFrames(i)
        NativeAudioEngine.setDeckCue(i, f)
        setDeck(i, getDeck(i).copy(cueFrame = f))
    }
    fun jumpCue(i: Int) { NativeAudioEngine.jumpToDeckCue(i); setPlaying(i, false) }
    fun seekFraction(i: Int, frac: Float) {
        val total = getDeck(i).totalFrames
        if (total > 0L) NativeAudioEngine.seekDeck(i, (frac.coerceIn(0f, 1f) * total).toDouble())
    }
    fun scratchDeck(i: Int, dx: Float) {
        val total = getDeck(i).totalFrames.toDouble(); if (total <= 0.0) return
        NativeAudioEngine.seekDeck(i, (NativeAudioEngine.getDeckPositionFrames(i) + dx * sampleRate * 0.008).coerceIn(0.0, total))
    }

    fun onCrossfaderChanged(newVal: Float) {
        val old = crossfader; val v = newVal.coerceIn(0f, 1f)
        crossfader = v; NativeAudioEngine.setCrossfader(v)
        if (old <= 0.15f && v > 0.15f && deckB.totalFrames > 0L && !deckB.isPlaying) {
            if (autoSyncLock) syncDeck(1, 0, alignPhase = true); setPlaying(1, true)
        }
        if (old >= 0.85f && v < 0.85f && deckA.totalFrames > 0L && !deckA.isPlaying) {
            if (autoSyncLock) syncDeck(0, 1, alignPhase = true); setPlaying(0, true)
        }
        if (v > 0.58f && deckB.isPlaying && abs(deckB.pitchPercent) > 0.05f) {
            applyPitch(1, deckB.pitchPercent * ((0.98f - v) / 0.40f).coerceIn(0f, 1f))
        }
        if (v < 0.42f && deckA.isPlaying && abs(deckA.pitchPercent) > 0.05f) {
            applyPitch(0, deckA.pitchPercent * ((v - 0.02f) / 0.40f).coerceIn(0f, 1f))
        }
        if (v >= 0.98f) { if (deckA.isPlaying) setPlaying(0, false); if (deckB.totalFrames > 0L) applyPitch(1, 0f) }
        if (v <= 0.02f) { if (deckB.isPlaying) setPlaying(1, false); if (deckA.totalFrames > 0L) applyPitch(0, 0f) }
    }

    fun startAutoFade(toDeck: Int) {
        autoFadeJob?.cancel()
        val target = if (toDeck == 0) 0f else 1f; val other = if (toDeck == 0) 1 else 0
        if (getDeck(toDeck).totalFrames <= 0L) return
        if (autoSyncLock) syncDeck(toDeck, other, alignPhase = true)
        if (!getDeck(toDeck).isPlaying) setPlaying(toDeck, true)
        val start = crossfader; val steps = 120
        autoFadeJob = scope.launch {
            for (s in 1..steps) { onCrossfaderChanged(start + (target - start) * (s.toFloat() / steps)); delay(50L) }
            autoFadeJob = null
        }
    }

    fun loadTrack(i: Int, uri: Uri) {
        setDeck(i, getDeck(i).copy(isLoading = true, error = null, isPlaying = false))
        NativeAudioEngine.setDeckPlaying(i, false)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val d = PcmDecoder.decode(context, uri, sampleRate)
                    val bpmRes = BpmDetector.estimateBpm(d.interleavedStereo, sampleRate)
                    Triple(d, bpmRes, buildRgbWaveform(d.interleavedStereo, 110))
                }
            }
            res.onSuccess { (d, bpmRes, wave) ->
                NativeAudioEngine.loadDeckPcm(i, d.interleavedStereo, d.frameCount)
                NativeAudioEngine.setDeckVolume(i, getDeck(i).volume)
                NativeAudioEngine.setDeckCue(i, 0.0)
                setDeck(i, getDeck(i).copy(
                    title = d.title, isLoading = false, error = null,
                    durationSec = d.durationSec, positionSec = 0.0,
                    cueFrame = 0.0, totalFrames = d.frameCount.toLong(),
                    firstBeatSec = bpmRes.firstBeatSec,
                    peaks = wave.first, bass = wave.second, pitchPercent = 0f
                ))
                setSmart(i, SmartDeckState(bpm = bpmRes.bpm))
            }.onFailure { e -> setDeck(i, getDeck(i).copy(isLoading = false, error = e.message ?: "Load failed")) }
        }
    }
    val pickLib = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Track"
            libraryTracks = libraryTracks + LibraryTrack(name, uri)
        }
    }

    DisposableEffect(Unit) {
        val ok = NativeAudioEngine.start()
        sampleRate = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: 48000
        burstFrames = NativeAudioEngine.getFramesPerBurst().takeIf { it > 0 } ?: 192
        engineStatus = if (ok) "${NativeAudioEngine.getAudioApiName()} ${sampleRate / 1000}kHz • $burstFrames buf" else "Engine stopped"
        NativeAudioEngine.setMasterVolume(masterVolume)
        NativeAudioEngine.setCrossfader(crossfader)
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) { setPlaying(0, false); setPlaying(1, false) }
            }
        }
        context.registerReceiver(rx, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        onDispose { autoFadeJob?.cancel(); runCatching { context.unregisterReceiver(rx) }; NativeAudioEngine.stop() }
    }

    LaunchedEffect(sampleRate) {
        while (true) {
            delay(50L)
            for (i in 0..1) {
                val d = getDeck(i)
                if (d.totalFrames > 0L) {
                    var sec = NativeAudioEngine.getDeckPositionFrames(i) / sampleRate.toDouble()
                    val s = getSmart(i)
                    if (s.loopActive && s.loopEndSec > s.loopStartSec && sec >= s.loopEndSec) {
                        NativeAudioEngine.seekDeck(i, s.loopStartSec * sampleRate); sec = s.loopStartSec
                    }
                    setDeck(i, d.copy(positionSec = sec, isPlaying = NativeAudioEngine.isDeckPlaying(i)))
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(BgBlack)) {
        Image(
            painter = painterResource(R.drawable.baba_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(Color(0x550A0A0C)))
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DJ MASTER STUDIO", color = NeonRed, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Box(Modifier.background(PanelDark, RoundedCornerShape(8.dp)).border(1.dp, NeonRed.copy(alpha = 0.85f), RoundedCornerShape(8.dp)).padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Text("B A B A", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Box(Modifier.background(PanelDark, RoundedCornerShape(8.dp)).border(1.dp, PanelBorder, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(engineStatus, color = TextSecondary, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            val tabs = listOf("DECKS", "MIXER", "FX", "SAMPLER", "LIBRARY", "REC", "SYNC", "SETTINGS")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { idx, label ->
                    val sel = selectedTab == idx
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) NeonRed else PanelDark).border(1.dp, if (sel) NeonRed else PanelBorder, RoundedCornerShape(8.dp)).clickable { selectedTab = idx }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(label, color = if (sel) Color.White else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeckCard(Modifier.weight(1f).fillMaxHeight(), "DECK A", NeonRed, deckA, smartA, { syncDeck(0, 1, true) }, { targetLoadDeck = 0; selectedTab = 4 }, { togglePlay(0) }, { jumpCue(0) }, { setCue(0) }, { v -> setDeck(0, deckA.copy(volume = v)); NativeAudioEngine.setDeckVolume(0, v) }, { p -> applyPitch(0, p) }, { f -> seekFraction(0, f) }, { dx -> scratchDeck(0, dx) })
                        MixerPanel(Modifier.width(136.dp).fillMaxHeight(), masterVolume, crossfader, autoSyncLock, { autoSyncLock = !autoSyncLock }, { v -> masterVolume = v; NativeAudioEngine.setMasterVolume(v) }, { v -> autoFadeJob?.cancel(); onCrossfaderChanged(v) }, { startAutoFade(0) }, { startAutoFade(1) })
                        DeckCard(Modifier.weight(1f).fillMaxHeight(), "DECK B", DeckCyan, deckB, smartB, { syncDeck(1, 0, true) }, { targetLoadDeck = 1; selectedTab = 4 }, { togglePlay(1) }, { jumpCue(1) }, { setCue(1) }, { v -> setDeck(1, deckB.copy(volume = v)); NativeAudioEngine.setDeckVolume(1, v) }, { p -> applyPitch(1, p) }, { f -> seekFraction(1, f) }, { dx -> scratchDeck(1, dx) })
                    }
                    1 -> MixerScreen(eqA = eqA, eqB = eqB, masterVolume = masterVolume, crossfader = crossfader, onEqAChange = { eq -> eqA = eq; applyEq(0, eq) }, onEqBChange = { eq -> eqB = eq; applyEq(1, eq) }, onMasterVolumeChange = { v -> masterVolume = v; NativeAudioEngine.setMasterVolume(v) }, onCrossfaderChange = { v -> autoFadeJob?.cancel(); onCrossfaderChanged(v) })
                    2 -> FxScreen(state = fxState, onChange = { fxState = it })
                    3 -> SamplerScreen()
                    4 -> LibraryScreen(tracks = libraryTracks, targetDeck = targetLoadDeck, onAddTrack = { pickLib.launch(arrayOf("audio/*")) }, onLoadDeckA = { t -> loadTrack(0, t.uri); selectedTab = 0 }, onLoadDeckB = { t -> loadTrack(1, t.uri); selectedTab = 0 })
                    5 -> RecordScreen()
                    6 -> SmartDjScreen(
                        smartA = smartA, smartB = smartB, onSyncAToB = { syncDeck(0, 1, true) }, onSyncBToA = { syncDeck(1, 0, true) },
                        onHotCueTap = { dIdx, pIdx, clr ->
                            val s = getSmart(dIdx); val cues = s.hotCues.toMutableList()
                            if (clr) cues[pIdx] = null else if (cues[pIdx] == null) cues[pIdx] = getDeck(dIdx).positionSec
                            else NativeAudioEngine.seekDeck(dIdx, cues[pIdx]!! * sampleRate)
                            setSmart(dIdx, s.copy(hotCues = cues))
                        },
                        onSetLoopBeats = { dIdx, beats ->
                            val s = getSmart(dIdx)
                            if (s.bpm > 0f) { val st = getDeck(dIdx).positionSec; setSmart(dIdx, s.copy(loopActive = true, loopStartSec = st, loopEndSec = st + (60.0 / s.effectiveBpm) * beats)) }
                        },
                        onExitLoop = { dIdx -> setSmart(dIdx, getSmart(dIdx).copy(loopActive = false)) }
                    )
                    7 -> SettingsScreen(engineStatus = engineStatus, sampleRate = sampleRate, burstFrames = burstFrames)
                }
            }
        }
    }
}
@Composable
private fun DeckCard(
    mod: Modifier, label: String, accent: Color, d: DeckUiState, s: SmartDeckState,
    onSync: () -> Unit, onLoad: () -> Unit, onPlay: () -> Unit, onCue: () -> Unit,
    onSetCue: () -> Unit, onVol: (Float) -> Unit, onPitch: (Float) -> Unit,
    onSeek: (Float) -> Unit, onScratch: (Float) -> Unit
) {
    Column(
        mod.background(PanelDark, RoundedCornerShape(10.dp))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(10.dp)).padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val angle = (d.positionSec * 2.0 * PI * 0.55).toFloat()
            Canvas(Modifier.size(44.dp).pointerInput(Unit) { detectDragGestures { _, drag -> onScratch(drag.x) } }) {
                val r = size.minDimension / 2f
                drawCircle(Color(0xFF0E1015), r); drawCircle(PanelBorder, r, style = Stroke(2f))
                drawCircle(accent, r * 0.16f)
                drawLine(accent, center, Offset(center.x + cos(angle) * r * 0.85f, center.y + sin(angle) * r * 0.85f), 2.5f)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SmallBtn("SYNC", PanelDark, accent, onSync)
                        SmallBtn("LOAD", accent, accent, onLoad, Color.Black)
                    }
                }
                Text(if (d.isLoading) "Loading..." else d.error ?: d.title, color = if (d.error != null) NeonRed else TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatTime(d.positionSec)} / ${formatTime(d.durationSec)} •${if (s.bpm > 0f) "%.1f BPM".format(s.effectiveBpm) else "-- BPM"}", color = TextSecondary, fontSize = 9.sp)
            }
        }
        val prog = if (d.durationSec > 0.0) (d.positionSec / d.durationSec).toFloat().coerceIn(0f, 1f) else 0f
        Canvas(Modifier.fillMaxWidth().height(34.dp).pointerInput(d.totalFrames) { detectTapGestures { off -> onSeek(off.x / size.width) } }) {
            if (d.peaks.isNotEmpty()) {
                val bw = size.width / d.peaks.size; val cy = size.height / 2f
                d.peaks.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / d.peaks.size; val bass = d.bass.getOrElse(idx) { 0f }
                    val c = when { amp < 0.08f -> Color(0xFF4A5060); bass > 0.62f -> Color(0xFFFF3D00); bass > 0.35f -> Color(0xFFFFC107); else -> accent }
                    val hh = (amp * cy * 0.95f).coerceAtLeast(1.5f)
                    drawLine(if (frac < prog) c else c.copy(alpha = 0.45f), Offset(idx * bw + bw / 2f, cy - hh), Offset(idx * bw + bw / 2f, cy + hh), (bw * 0.72f).coerceAtLeast(1.5f))
                }
                drawLine(Color.White, Offset(prog * size.width, 0f), Offset(prog * size.width, size.height), 2f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            SmallBtn(if (d.isPlaying) "❚❚" else "▶", if (d.isPlaying) accent else Color(0xFF262933), accent, onPlay, if (d.isPlaying) Color.Black else TextPrimary, Modifier.weight(1f))
            SmallBtn("CUE", Color(0xFF1E2028), accent, onCue, TextPrimary, Modifier.weight(1f))
            SmallBtn("SET CUE", Color(0xFF1E2028), PanelBorder, onSetCue, TextPrimary, Modifier.weight(1f))
        }
        MiniSlider("VOL", "${(d.volume * 100).toInt()}%", d.volume, 0f..1f, accent, onVol)
        MiniSlider("PITCH", "${"%.1f".format(d.pitchPercent)}%", d.pitchPercent, -16f..16f, accent, onPitch)
    }
}

@Composable
private fun MixerPanel(
    mod: Modifier, master: Float, xf: Float, syncLock: Boolean,
    onToggleSync: () -> Unit, onMaster: (Float) -> Unit, onXf: (Float) -> Unit,
    onAutoA: () -> Unit, onAutoB: () -> Unit
) {
    Column(mod.background(PanelDark, RoundedCornerShape(10.dp)).border(1.dp, PanelBorder, RoundedCornerShape(10.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        Text("MIXER", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        SmallBtn(if (syncLock) "SYNC: ON" else "SYNC: OFF", if (syncLock) DeckCyan.copy(0.22f) else BgBlack, if (syncLock) DeckCyan else PanelBorder, onToggleSync, if (syncLock) DeckCyan else TextSecondary, Modifier.fillMaxWidth())
        MiniSlider("MASTER", "${(master * 100).toInt()}%", master, 0f..1f, NeonRed, onMaster)
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("A", color = NeonRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("XFADER", color = TextSecondary, fontSize = 9.sp)
                Text("B", color = DeckCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            PremiumCrossfader(value = xf, onValueChange = onXf)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SmallBtn("◀ A", BgBlack, NeonRed, onAutoA, NeonRed, Modifier.weight(1f))
                SmallBtn("B ▶", BgBlack, DeckCyan, onAutoB, DeckCyan, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PremiumCrossfader(value: Float, onValueChange: (Float) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().height(34.dp)
            .pointerInput(Unit) { detectTapGestures { off -> onValueChange((off.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> ch.consume(); onValueChange((ch.position.x / size.width).coerceIn(0f, 1f)) } }
    ) {
        val cy = size.height / 2f; val pad = 12.dp.toPx(); val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
        drawRoundRect(Color(0xFF0A0B0F), Offset(pad, cy - 8.dp.toPx()), Size(trackW, 16.dp.toPx()), CornerRadius(8f, 8f))
        for (i in 0..8) {
            val tx = pad + (i / 8f) * trackW; val th = if (i == 4) 11.dp.toPx() else 6.dp.toPx()
            drawLine(if (i == 4) Color.White.copy(0.8f) else PanelBorder, Offset(tx, cy - th), Offset(tx, cy + th), if (i == 4) 2f else 1.2f)
        }
        drawRoundRect(Brush.horizontalGradient(listOf(NeonRed, Color.White, DeckCyan)), Offset(pad, cy - 2.dp.toPx()), Size(trackW, 4.dp.toPx()), CornerRadius(4f, 4f))
        val capX = pad + value.coerceIn(0f, 1f) * trackW; val capW = 18.dp.toPx(); val capH = 26.dp.toPx()
        val capColor = when { value < 0.45f -> NeonRed; value > 0.55f -> DeckCyan; else -> Color.White }
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A3E4A), Color(0xFF1A1C24), Color(0xFF2B2E38))), Offset(capX - capW / 2f, cy - capH / 2f), Size(capW, capH), CornerRadius(5f, 5f))
        drawRoundRect(capColor.copy(0.8f), Offset(capX - capW / 2f, cy - capH / 2f), Size(capW, capH), CornerRadius(5f, 5f), style = Stroke(1.5f))
        drawLine(capColor, Offset(capX, cy - capH * 0.36f), Offset(capX, cy + capH * 0.36f), 2.5f)
    }
}

@Composable
private fun MiniSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, color: Color, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 9.sp); Text(valueText, color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value, onChange, valueRange = range, modifier = Modifier.height(22.dp), colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color))
    }
}

@Composable
private fun SmallBtn(label: String, bg: Color, border: Color, onClick: () -> Unit, tc: Color = TextPrimary, mod: Modifier = Modifier) {
    Box(mod.clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, border, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
        Text(label, color = tc, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

private fun buildRgbWaveform(pcm: FloatArray, bars: Int): Pair<FloatArray, FloatArray> {
    val frames = pcm.size / 2; if (frames <= 0 || bars <= 0) return FloatArray(0) to FloatArray(0)
    val peaks = FloatArray(bars); val bass = FloatArray(bars); val step = (frames / bars).coerceAtLeast(1)
    var lp = 0f; var maxP = 0.001f
    for (b in 0 until bars) {
        val st = b * step; val en = ((b + 1) * step).coerceAtMost(frames)
        var sum = 0f; var bSum = 0f
        for (f in st until en) { val s = (pcm[f * 2] + pcm[f * 2 + 1]) * 0.5f; lp += 0.025f * (s - lp); sum += s * s; bSum += lp * lp }
        val cnt = (en - st).coerceAtLeast(1); val rms = kotlin.math.sqrt(sum / cnt); val bRms = kotlin.math.sqrt(bSum / cnt)
        peaks[b] = rms; bass[b] = (bRms / (rms + 0.0001f)).coerceIn(0f, 1f); if (rms > maxP) maxP = rms
    }
    for (b in 0 until bars) peaks[b] = (peaks[b] / maxP).pow(1.45f).coerceIn(0f, 1f)
    return peaks to bass
}

private fun formatTime(seconds: Double): String {
    val safe = seconds.coerceAtLeast(0.0).toInt(); return "%02d:%02d".format(safe / 60, safe % 60)
}