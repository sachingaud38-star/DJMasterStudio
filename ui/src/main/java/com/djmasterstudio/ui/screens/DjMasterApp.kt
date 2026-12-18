package com.djmasterstudio.ui.screens

import android.net.Uri
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val DjTabs = listOf(
    "DECKS", "MIXER", "FX", "SAMPLER", "LIBRARY", "REC", "SYNC", "SETTINGS"
)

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
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Throwable) {}
        }
    }

    DisposableEffect(Unit) {
        val started = NativeAudioEngine.start()
        if (started) {
            sampleRate = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: 48000
            val api = NativeAudioEngine.getAudioApiName()
            val burst = NativeAudioEngine.getFramesPerBurst()
            engineStatus = "$api ${sampleRate / 1000}kHz • $burst buf"
            NativeAudioEngine.setMasterVolume(masterVolume)
            NativeAudioEngine.setCrossfader(crossfader)
            NativeAudioEngine.setDeckVolume(0, deckA.volume)
            NativeAudioEngine.setDeckVolume(1, deckB.volume)
        } else {
            engineStatus = "Engine Failed"
        }
        onDispose {
            NativeAudioEngine.stop()
        }
    }

    LaunchedEffect(sampleRate) {
        while (true) {
            val sr = sampleRate.toDouble().coerceAtLeast(1.0)
            val totalA = NativeAudioEngine.getDeckTotalFrames(0).toDouble() / sr
            val posA = NativeAudioEngine.getDeckPositionFrames(0) / sr
            val playA = NativeAudioEngine.isDeckPlaying(0)
            if (deckA.isPlaying != playA || deckA.positionSec != posA) {
                deckA = deckA.copy(
                    isPlaying = playA,
                    positionSec = posA.coerceIn(0.0, totalA.coerceAtLeast(0.0)),
                    durationSec = if (totalA > 0) totalA else deckA.durationSec
                )
            }

            val totalB = NativeAudioEngine.getDeckTotalFrames(1).toDouble() / sr
            val posB = NativeAudioEngine.getDeckPositionFrames(1) / sr
            val playB = NativeAudioEngine.isDeckPlaying(1)
            if (deckB.isPlaying != playB || deckB.positionSec != posB) {
                deckB = deckB.copy(
                    isPlaying = playB,
                    positionSec = posB.coerceIn(0.0, totalB.coerceAtLeast(0.0)),
                    durationSec = if (totalB > 0) totalB else deckB.durationSec
                )
            }
            delay(80)
        }
    }

    fun loadTrack(deckIndex: Int, uri: Uri) {
        if (deckIndex == 0) deckA = deckA.copy(isLoading = true, error = null)
        else deckB = deckB.copy(isLoading = true, error = null)

        scope.launch {
            try {
                val targetSr = NativeAudioEngine.getSampleRate().takeIf { it > 0 } ?: sampleRate
                val decoded = withContext(Dispatchers.IO) {
                    PcmDecoder.decode(context, uri, targetSr)
                }
                NativeAudioEngine.setDeckPlaying(deckIndex, false)
                NativeAudioEngine.loadDeckPcm(
                    deckIndex,
                    decoded.interleavedStereo,
                    decoded.frameCount
                )
                NativeAudioEngine.setDeckCue(deckIndex, 0.0)
                NativeAudioEngine.seekDeck(deckIndex, 0.0)

                val updated = (if (deckIndex == 0) deckA else deckB).copy(
                    title = decoded.title,
                    isLoading = false,
                    isPlaying = false,
                    positionSec = 0.0,
                    durationSec = decoded.durationSec,
                    error = null
                )
                if (deckIndex == 0) deckA = updated else deckB = updated
            } catch (e: Throwable) {
                val msg = e.message ?: "Load failed"
                if (deckIndex == 0) deckA = deckA.copy(isLoading = false, error = msg)
                else deckB = deckB.copy(isLoading = false, error = msg)
            }
        }
    }

    val pickDeckA = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { loadTrack(0, it) } }

    val pickDeckB = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { loadTrack(1, it) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "DJ MASTER STUDIO",
                color = DeckARed,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Surface(
                color = PanelMetal,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Text(
                    text = engineStatus,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DjTabs.forEachIndexed { index, title ->
                val active = index == selectedTab
                Surface(
                    onClick = { selectedTab = index },
                    color = if (active) DeckARed else PanelMetal,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (active) DeckARed else PanelBorder)
                ) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (selectedTab == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeckPanel(
                    state = deckA,
                    onLoad = { pickDeckA.launch(arrayOf("audio/*")) },
                    onTogglePlay = {
                        val next = !deckA.isPlaying
                        NativeAudioEngine.setDeckPlaying(0, next)
                        deckA = deckA.copy(isPlaying = next)
                    },
                    onCue = { NativeAudioEngine.jumpToDeckCue(0) },
                    onSetCue = {
                        val posFrame = NativeAudioEngine.getDeckPositionFrames(0)
                        NativeAudioEngine.setDeckCue(0, posFrame)
                    },
                    onSeek = { fraction ->
                        val sr = sampleRate.toDouble().coerceAtLeast(1.0)
                        val totalFrames = NativeAudioEngine.getDeckTotalFrames(0).toDouble()
                        if (totalFrames > 0) {
                            val target = totalFrames * fraction.coerceIn(0f, 1f)
                            NativeAudioEngine.seekDeck(0, target)
                            deckA = deckA.copy(positionSec = target / sr)
                        }
                    },
                    onVolumeChange = { v ->
                        deckA = deckA.copy(volume = v)
                        NativeAudioEngine.setDeckVolume(0, v)
                    },
                    onPitchChange = { pct ->
                        deckA = deckA.copy(pitchPercent = pct)
                        NativeAudioEngine.setDeckPlaybackRate(0, 1.0 + (pct / 100.0))
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight()
                )

                MixerPanel(
                    masterVolume = masterVolume,
                    crossfader = crossfader,
                    onMasterVolumeChange = { v ->
                        masterVolume = v
                        NativeAudioEngine.setMasterVolume(v)
                    },
                    onCrossfaderChange = { v ->
                        crossfader = v
                        NativeAudioEngine.setCrossfader(v)
                    },
                    modifier = Modifier
                        .width(150.dp)
                        .fillMaxHeight()
                )

                DeckPanel(
                    state = deckB,
                    onLoad = { pickDeckB.launch(arrayOf("audio/*")) },
                    onTogglePlay = {
                        val next = !deckB.isPlaying
                        NativeAudioEngine.setDeckPlaying(1, next)
                        deckB = deckB.copy(isPlaying = next)
                    },
                    onCue = { NativeAudioEngine.jumpToDeckCue(1) },
                    onSetCue = {
                        val posFrame = NativeAudioEngine.getDeckPositionFrames(1)
                        NativeAudioEngine.setDeckCue(1, posFrame)
                    },
                    onSeek = { fraction ->
                        val sr = sampleRate.toDouble().coerceAtLeast(1.0)
                        val totalFrames = NativeAudioEngine.getDeckTotalFrames(1).toDouble()
                        if (totalFrames > 0) {
                            val target = totalFrames * fraction.coerceIn(0f, 1f)
                            NativeAudioEngine.seekDeck(1, target)
                            deckB = deckB.copy(positionSec = target / sr)
                        }
                    },
                    onVolumeChange = { v ->
                        deckB = deckB.copy(volume = v)
                        NativeAudioEngine.setDeckVolume(1, v)
                    },
                    onPitchChange = { pct ->
                        deckB = deckB.copy(pitchPercent = pct)
                        NativeAudioEngine.setDeckPlaybackRate(1, 1.0 + (pct / 100.0))
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight()
                )
            }
        } else if (selectedTab == 1) {
            MixerScreen(
                eqA = eqA,
                eqB = eqB,
                masterVolume = masterVolume,
                crossfader = crossfader,
                onEqAChange = { next ->
                    eqA = next
                    NativeAudioEngine.setDeckGain(0, next.gain)
                    NativeAudioEngine.setDeckEq(0, next.lowDb, next.midDb, next.highDb)
                },
                onEqBChange = { next ->
                    eqB = next
                    NativeAudioEngine.setDeckGain(1, next.gain)
                    NativeAudioEngine.setDeckEq(1, next.lowDb, next.midDb, next.highDb)
                },
                onMasterVolumeChange = { v ->
                    masterVolume = v
                    NativeAudioEngine.setMasterVolume(v)
                },
                onCrossfaderChange = { v ->
                    crossfader = v
                    NativeAudioEngine.setCrossfader(v)
                },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            ModuleShellScreen(
                title = DjTabs[selectedTab],
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
            )
        }
    }
}

@Composable
private fun DeckPanel(
    state: DeckUiState,
    onLoad: () -> Unit,
    onTogglePlay: () -> Unit,
    onCue: () -> Unit,
    onSetCue: () -> Unit,
    onSeek: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = PanelMetal,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, state.accent.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(state.label, color = state.accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Button(
                    onClick = onLoad,
                    enabled = !state.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = state.accent, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(if (state.isLoading) "LOADING" else "LOAD", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column {
                Text(
                    text = state.error ?: state.title,
                    color = if (state.error != null) DeckARed else TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("${formatTime(state.positionSec)} / ${formatTime(state.durationSec)}", color = TextMuted, fontSize = 11.sp)
                val progress = if (state.durationSec > 0.0) (state.positionSec / state.durationSec).toFloat().coerceIn(0f, 1f) else 0f
                Slider(
                    value = progress,
                    onValueChange = onSeek,
                    colors = SliderDefaults.colors(thumbColor = state.accent, activeTrackColor = state.accent, inactiveTrackColor = PanelBorder),
                    modifier = Modifier.height(24.dp)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onTogglePlay,
                    colors = ButtonDefaults.buttonColors(containerColor = if (state.isPlaying) state.accent else PanelBorder, contentColor = TextPrimary),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.weight(1f).height(34.dp)
                ) {
                    Text(if (state.isPlaying) "PAUSE" else "PLAY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onCue,
                    border = BorderStroke(1.dp, state.accent),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.weight(0.8f).height(34.dp)
                ) {
                    Text("CUE", color = state.accent, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onSetCue,
                    border = BorderStroke(1.dp, PanelBorder),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.weight(0.9f).height(34.dp)
                ) {
                    Text("SET CUE", color = TextPrimary, fontSize = 9.sp)
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("VOL", color = TextMuted, fontSize = 10.sp)
                    Text("${(state.volume * 100).roundToInt()}%", color = TextPrimary, fontSize = 10.sp)
                }
                Slider(
                    value = state.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = state.accent, activeTrackColor = state.accent, inactiveTrackColor = PanelBorder),
                    modifier = Modifier.height(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PITCH", color = TextMuted, fontSize = 10.sp)
                    val sign = if (state.pitchPercent > 0f) "+" else ""
                    Text("$sign${"%.1f".format(state.pitchPercent)}%", color = TextPrimary, fontSize = 10.sp)
                }
                Slider(
                    value = state.pitchPercent,
                    onValueChange = onPitchChange,
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(thumbColor = state.accent, activeTrackColor = state.accent, inactiveTrackColor = PanelBorder),
                    modifier = Modifier.height(22.dp)
                )
            }
        }
    }
}

@Composable
private fun MixerPanel(
    masterVolume: Float,
    crossfader: Float,
    onMasterVolumeChange: (Float) -> Unit,
    onCrossfaderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = PanelMetal,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("MIXER", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MASTER", color = TextMuted, fontSize = 10.sp)
                    Text("${(masterVolume * 100).roundToInt()}%", color = TextPrimary, fontSize = 10.sp)
                }
                Slider(
                    value = masterVolume,
                    onValueChange = onMasterVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = DeckARed, activeTrackColor = DeckARed, inactiveTrackColor = PanelBorder)
                )
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("A", color = DeckARed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("XFADER", color = TextMuted, fontSize = 10.sp)
                    Text("B", color = DeckBCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = crossfader,
                    onValueChange = onCrossfaderChange,
                    valueRange = -1f..1f,
                    colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = DeckBCyan, inactiveTrackColor = DeckARed)
                )
            }
        }
    }
}

@Composable
private fun ModuleShellScreen(title: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = PanelMetal,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("$title — Coming in Next Phase", color = TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatTime(seconds: Double): String {
    val safe = seconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val total = safe.roundToInt()
    return "%02d:%02d".format(total / 60, total % 60)
}