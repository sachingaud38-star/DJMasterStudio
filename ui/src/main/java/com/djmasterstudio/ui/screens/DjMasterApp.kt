package com.djmasterstudio.ui.screens

import android.content.*
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import kotlinx.coroutines.*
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
    val deckIndex: Int, val label: String, val accent: Color,
    val title: String = "No Track Loaded", val isLoading: Boolean = false,
    val isPlaying: Boolean = false, val positionSec: Double = 0.0,
    val durationSec: Double = 0.0, val volume: Float = 0.85f,
    val pitchPercent: Float = 0f, val bpm: Float = 0f,
    val waveformPeaks: FloatArray = FloatArray(0), val error: String? = null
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
    var fxState by remember { mutableStateOf(MasterFxState()) }
    var libraryTracks by remember { mutableStateOf(listOf<LibraryTrack>()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    NativeAudioEngine.setDeckPlaying(0, false); NativeAudioEngine.setDeckPlaying(1, false)
                    deckA = deckA.copy(isPlaying = false); deckB = deckB.copy(isPlaying = false)
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        onDispose { try { context.unregisterReceiver(receiver) } catch (_: Throwable) {} }
    }

    DisposableEffect(Unit) {
        if (NativeAudioEngine.start()) {
            sampleRate = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: 48000
            engineStatus = "${NativeAudioEngine.getAudioApiName()} ${sampleRate / 1000}kHz • ${NativeAudioEngine.getFramesPerBurst()} buf"
            NativeAudioEngine.setMasterVolume(masterVolume); NativeAudioEngine.setCrossfader(crossfader)
            NativeAudioEngine.setDeckVolume(0, deckA.volume); NativeAudioEngine.setDeckVolume(1, deckB.volume)
        } else engineStatus = "Engine Failed"
        onDispose { NativeAudioEngine.stop() }
    }

    LaunchedEffect(sampleRate) {
        while (true) {
            val sr = sampleRate.toDouble().coerceAtLeast(1.0)
            val totalA = NativeAudioEngine.getDeckTotalFrames(0).toDouble() / sr
            var posA = NativeAudioEngine.getDeckPositionFrames(0) / sr
            val playA = NativeAudioEngine.isDeckPlaying(0)
            if (smartA.loopActive && playA && posA >= smartA.loopEndSec && smartA.loopEndSec > smartA.loopStartSec) {
                NativeAudioEngine.seekDeck(0, smartA.loopStartSec * sr); posA = smartA.loopStartSec
            }
            if (deckA.isPlaying != playA || deckA.positionSec != posA) {
                deckA = deckA.copy(isPlaying = playA, positionSec = posA.coerceIn(0.0, totalA.coerceAtLeast(0.0)), durationSec = if (totalA > 0) totalA else deckA.durationSec)
            }
            val totalB = NativeAudioEngine.getDeckTotalFrames(1).toDouble() / sr
            var posB = NativeAudioEngine.getDeckPositionFrames(1) / sr
            val playB = NativeAudioEngine.isDeckPlaying(1)
            if (smartB.loopActive && playB && posB >= smartB.loopEndSec && smartB.loopEndSec > smartB.loopStartSec) {
                NativeAudioEngine.seekDeck(1, smartB.loopStartSec * sr); posB = smartB.loopStartSec
            }
            if (deckB.isPlaying != playB || deckB.positionSec != posB) {
                deckB = deckB.copy(isPlaying = playB, positionSec = posB.coerceIn(0.0, totalB.coerceAtLeast(0.0)), durationSec = if (totalB > 0) totalB else deckB.durationSec)
            }
            delay(50)
        }
    }

    fun applyPitch(idx: Int, pct: Float) {
        val c = pct.coerceIn(-12f, 12f)
        NativeAudioEngine.setDeckPlaybackRate(idx, 1.0 + c / 100.0)
        if (idx == 0) { deckA = deckA.copy(pitchPercent = c); smartA = smartA.copy(pitchPercent = c) }
        else { deckB = deckB.copy(pitchPercent = c); smartB = smartB.copy(pitchPercent = c) }
    }

    fun onCrossfaderChanged(v: Float) {
        val prev = crossfader
        crossfader = v
        NativeAudioEngine.setCrossfader(v)
        if (v > prev && v > -0.75f && !deckB.isPlaying && deckB.durationSec > 0.0) {
            if (smartA.bpm > 0f && smartB.bpm > 0f && deckA.isPlaying) applyPitch(1, ((smartA.effectiveBpm / smartB.bpm) - 1f) * 100f)
            NativeAudioEngine.setDeckPlaying(1, true); deckB = deckB.copy(isPlaying = true)
        }
        if (v < prev && v < 0.75f && !deckA.isPlaying && deckA.durationSec > 0.0) {
            if (smartA.bpm > 0f && smartB.bpm > 0f && deckB.isPlaying) applyPitch(0, ((smartB.effectiveBpm / smartA.bpm) - 1f) * 100f)
            NativeAudioEngine.setDeckPlaying(0, true); deckA = deckA.copy(isPlaying = true)
        }
        if (v >= 0.98f && deckA.isPlaying) { NativeAudioEngine.setDeckPlaying(0, false); deckA = deckA.copy(isPlaying = false) }
        if (v <= -0.98f && deckB.isPlaying) { NativeAudioEngine.setDeckPlaying(1, false); deckB = deckB.copy(isPlaying = false) }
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
                NativeAudioEngine.setDeckCue(deckIndex, 0.0); NativeAudioEngine.seekDeck(deckIndex, 0.0)
                Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "DJ MASTER STUDIO",
                color = NeonRed,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp
            )
            Box(
                modifier = Modifier
                    .background(PanelDark, RoundedCornerShape(8.dp))
                    .border(1.dp, NeonRed.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "B A B A",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }
            Box(
                modifier = Modifier
                    .background(PanelDark, RoundedCornerShape(8.dp))
                    .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(text = engineStatus, color = TextSecondary, fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Navigation Tabs (All 8 Phases)
        val tabs = listOf("DECKS", "MIXER", "FX", "SAMPLER", "LIBRARY", "REC", "SYNC", "SETTINGS")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = selectedTab == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) NeonRed else PanelDark)
                        .border(
                            width = 1.dp,
                            color = if (selected) NeonRed else PanelBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { selectedTab = index }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Active Tab Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeckCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = "DECK A",
                        accent = NeonRed,
                        state = deckA,
                        onSync = { syncDeck(0, 1) },
                        onLoad = { loadLauncherA.launch(arrayOf("audio/*")) },
                        onPlayPause = { togglePlay(0) },
                        onCue = { jumpCue(0) },
                        onSetCue = { setCue(0) },
                        onVolumeChange = { v -> setDeckVol(0, v) },
                        onPitchChange = { p -> setDeckPitch(0, p) },
                        onSeek = { frac -> seekDeckFraction(0, frac) },
                        onScratch = { delta -> scratchDeck(0, delta) }
                    )
                    MixerPanel(
                        modifier = Modifier.width(128.dp).fillMaxHeight(),
                        masterVolume = masterVolume,
                        crossfader = crossfader,
                        onMasterChange = { v ->
                            masterVolume = v
                            NativeAudioEngine.setMasterVolume(v)
                        },
                        onCrossfaderChange = { v -> onCrossfaderChanged(v) }
                    )
                    DeckCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = "DECK B",
                        accent = DeckCyan,
                        state = deckB,
                        onSync = { syncDeck(1, 0) },
                        onLoad = { loadLauncherB.launch(arrayOf("audio/*")) },
                        onPlayPause = { togglePlay(1) },
                        onCue = { jumpCue(1) },
                        onSetCue = { setCue(1) },
                        onVolumeChange = { v -> setDeckVol(1, v) },
                        onPitchChange = { p -> setDeckPitch(1, p) },
                        onSeek = { frac -> seekDeckFraction(1, frac) },
                        onScratch = { delta -> scratchDeck(1, delta) }
                    )
                }

                1 -> MixerScreen(
                    deckAEq = deckAEq,
                    deckBEq = deckBEq,
                    masterVolume = masterVolume,
                    crossfader = crossfader,
                    onDeckAEqChange = { eq ->
                        deckAEq = eq
                        applyDeckEq(0, eq)
                    },
                    onDeckBEqChange = { eq ->
                        deckBEq = eq
                        applyDeckEq(1, eq)
                    },
                    onMasterChange = { v ->
                        masterVolume = v
                        NativeAudioEngine.setMasterVolume(v)
                    },
                    onCrossfaderChange = { v -> onCrossfaderChanged(v) }
                )

                2 -> FxScreen(fxState = fxState, onFxChange = { fxState = it })
                3 -> SamplerScreen()
                4 -> LibraryScreen(
                    tracks = libraryTracks,
                    onAddTrack = { libraryPicker.launch(arrayOf("audio/*")) },
                    onLoadDeckA = { track -> loadTrackToDeck(0, track.uri) },
                    onLoadDeckB = { track -> loadTrackToDeck(1, track.uri) }
                )
                5 -> RecordScreen()
                6 -> SmartDjScreen(
                    deckA = smartA,
                    deckB = smartB,
                    onSyncAtoB = { syncDeck(0, 1) },
                    onSyncBtoA = { syncDeck(1, 0) },
                    onSmartAChange = { smartA = it },
                    onSmartBChange = { smartB = it },
                    onJumpFrame = { deckIdx, frame ->
                        NativeAudioEngine.seekDeck(deckIdx, frame.toDouble())
                    }
                )
                7 -> SettingsScreen(engineStatus = engineStatus)
            }
        }
    }
}

private fun formatTime(seconds: Double): String {
    val safe = seconds.coerceAtLeast(0.0).toInt()
    val m = safe / 60
    val s = safe % 60
    return "%02d:%02d".format(m, s)
}