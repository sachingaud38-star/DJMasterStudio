package com.djmasterstudio.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.djmasterstudio.audio.NativeAudioEngine
import com.djmasterstudio.audio.PcmDecoder
import com.djmasterstudio.ui.theme.DeckAAccent
import com.djmasterstudio.ui.theme.DeckBAccent
import com.djmasterstudio.ui.theme.DjBlack
import com.djmasterstudio.ui.theme.DjBorderSubtle
import com.djmasterstudio.ui.theme.DjGreenPeak
import com.djmasterstudio.ui.theme.DjPanelElevated
import com.djmasterstudio.ui.theme.DjPanelMetal
import com.djmasterstudio.ui.theme.DjRedNeon
import com.djmasterstudio.ui.theme.DjSurfaceDark
import com.djmasterstudio.ui.theme.DjTextPrimary
import com.djmasterstudio.ui.theme.DjTextSecondary
import kotlinx.coroutines.delay
import java.util.Locale

private data class DeckUiState(
    val title: String = "No Track Loaded",
    val isLoading: Boolean = false,
    val isLoaded: Boolean = false,
    val isPlaying: Boolean = false,
    val durationSec: Double = 0.0,
    val positionSec: Double = 0.0,
    val volume: Float = 0.9f,
    val pitchPercent: Float = 0f,
    val error: String? = null
)

@Composable
fun DjMasterApp() {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: DjDestination.CONSOLE.route

    var engineStatus by remember { mutableStateOf("STARTING...") }
    var engineSampleRate by remember { mutableStateOf(48000) }
    var crossfader by remember { mutableFloatStateOf(0.5f) }
    var masterVolume by remember { mutableFloatStateOf(0.9f) }

    var deckA by remember { mutableStateOf(DeckUiState()) }
    var deckB by remember { mutableStateOf(DeckUiState()) }

    // Start & stop native Oboe C++ audio engine safely
    DisposableEffect(Unit) {
        val ok = NativeAudioEngine.start()
        if (ok) {
            engineSampleRate = NativeAudioEngine.getSampleRate().coerceAtLeast(16000)
            engineStatus = "${NativeAudioEngine.getAudioApiName()}${engineSampleRate / 1000}kHz"
            NativeAudioEngine.setCrossfader(crossfader)
            NativeAudioEngine.setMasterVolume(masterVolume)
        } else {
            engineStatus = "AUDIO ERROR"
        }
        onDispose {
            NativeAudioEngine.stop()
        }
    }

    // Poll real-time playhead positions from C++ engine at ~20 Hz
    LaunchedEffect(engineSampleRate) {
        while (true) {
            val sr = engineSampleRate.toDouble().coerceAtLeast(1.0)
            val totalA = NativeAudioEngine.getDeckTotalFrames(0)
            val totalB = NativeAudioEngine.getDeckTotalFrames(1)
            if (totalA > 0) {
                deckA = deckA.copy(
                    positionSec = NativeAudioEngine.getDeckPositionFrames(0) / sr,
                    isPlaying = NativeAudioEngine.isDeckPlaying(0)
                )
            }
            if (totalB > 0) {
                deckB = deckB.copy(
                    positionSec = NativeAudioEngine.getDeckPositionFrames(1) / sr,
                    isPlaying = NativeAudioEngine.isDeckPlaying(1)
                )
            }
            delay(50L)
        }
    }

    fun loadTrack(deckIndex: Int, uri: Uri) {
        val update: (DeckUiState) -> Unit = { s ->
            if (deckIndex == 0) deckA = s else deckB = s
        }
        val current = if (deckIndex == 0) deckA else deckB
        update(current.copy(isLoading = true, error = null, title = "Decoding..."))

        Thread {
            try {
                val decoded = PcmDecoder.decode(context, uri, engineSampleRate)
                NativeAudioEngine.loadDeckPcm(deckIndex, decoded.interleavedStereo, decoded.frameCount)
                NativeAudioEngine.setDeckVolume(deckIndex, current.volume)
                NativeAudioEngine.setDeckPlaybackRate(deckIndex, 1.0 + (current.pitchPercent / 100.0))
                update(
                    current.copy(
                        title = decoded.title,
                        isLoading = false,
                        isLoaded = true,
                        isPlaying = false,
                        durationSec = decoded.durationSec,
                        positionSec = 0.0,
                        error = null
                    )
                )
            } catch (e: Throwable) {
                update(
                    current.copy(
                        title = "Load Failed",
                        isLoading = false,
                        isLoaded = false,
                        isPlaying = false,
                        error = e.message ?: "Unsupported audio file"
                    )
                )
            }
        }.start()
    }

    val pickDeckA = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) loadTrack(0, uri) }

    val pickDeckB = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) loadTrack(1, uri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DjBlack)
    ) {
        TopStatusBar(
            engineStatus = engineStatus,
            onOpenSettings = {
                navController.navigate(DjDestination.SETTINGS.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )

        NavigationStrip(
            currentRoute = currentRoute,
            onNavigate = { destination ->
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            NavHost(
                navController = navController,
                startDestination = DjDestination.CONSOLE.route
            ) {
                DjDestination.entries.forEach { destination ->
                    composable(destination.route) {
                        if (destination == DjDestination.CONSOLE) {
                            ConsoleLayout(
                                deckA = deckA,
                                deckB = deckB,
                                crossfader = crossfader,
                                masterVolume = masterVolume,
                                onLoadA = { pickDeckA.launch(arrayOf("audio/*")) },
                                onLoadB = { pickDeckB.launch(arrayOf("audio/*")) },
                                onTogglePlayA = {
                                    if (deckA.isLoaded) {
                                        val next = !deckA.isPlaying
                                        NativeAudioEngine.setDeckPlaying(0, next)
                                        deckA = deckA.copy(isPlaying = next)
                                    }
                                },
                                onTogglePlayB = {
                                    if (deckB.isLoaded) {
                                        val next = !deckB.isPlaying
                                        NativeAudioEngine.setDeckPlaying(1, next)
                                        deckB = deckB.copy(isPlaying = next)
                                    }
                                },
                                onCueA = {
                                    if (deckA.isLoaded) {
                                        if (deckA.isPlaying) {
                                            NativeAudioEngine.jumpToDeckCue(0)
                                        } else {
                                            NativeAudioEngine.setDeckCue(0, NativeAudioEngine.getDeckPositionFrames(0))
                                        }
                                    }
                                },
                                onCueB = {
                                    if (deckB.isLoaded) {
                                        if (deckB.isPlaying) {
                                            NativeAudioEngine.jumpToDeckCue(1)
                                        } else {
                                            NativeAudioEngine.setDeckCue(1, NativeAudioEngine.getDeckPositionFrames(1))
                                        }
                                    }
                                },
                                onSeekA = { frac ->
                                    if (deckA.isLoaded) {
                                        val total = NativeAudioEngine.getDeckTotalFrames(0).toDouble()
                                        NativeAudioEngine.seekDeck(0, frac.coerceIn(0f, 1f) * total)
                                    }
                                },
                                onSeekB = { frac ->
                                    if (deckB.isLoaded) {
                                        val total = NativeAudioEngine.getDeckTotalFrames(1).toDouble()
                                        NativeAudioEngine.seekDeck(1, frac.coerceIn(0f, 1f) * total)
                                    }
                                },
                                onVolumeA = { v ->
                                    deckA = deckA.copy(volume = v)
                                    NativeAudioEngine.setDeckVolume(0, v)
                                },
                                onVolumeB = { v ->
                                    deckB = deckB.copy(volume = v)
                                    NativeAudioEngine.setDeckVolume(1, v)
                                },
                                onPitchA = { p ->
                                    deckA = deckA.copy(pitchPercent = p)
                                    NativeAudioEngine.setDeckPlaybackRate(0, 1.0 + (p / 100.0))
                                },
                                onPitchB = { p ->
                                    deckB = deckB.copy(pitchPercent = p)
                                    NativeAudioEngine.setDeckPlaybackRate(1, 1.0 + (p / 100.0))
                                },
                                onCrossfaderChange = { xf ->
                                    crossfader = xf
                                    NativeAudioEngine.setCrossfader(xf)
                                },
                                onMasterVolumeChange = { mv ->
                                    masterVolume = mv
                                    NativeAudioEngine.setMasterVolume(mv)
                                }
                            )
                        } else {
                            ModuleShellScreen(destination = destination)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopStatusBar(
    engineStatus: String,
    onOpenSettings: () -> Unit
) {
    Surface(color = DjSurfaceDark, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(DjRedNeon)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DJ MASTER STUDIO",
                    style = MaterialTheme.typography.titleMedium,
                    color = DjTextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusChip(text = "v0.2 PHASE 2", accent = DjRedNeon)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(
                    text = engineStatus,
                    accent = if (engineStatus.contains("ERROR")) DjRedNeon else DjGreenPeak
                )
                Surface(
                    color = DjPanelMetal,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, DjBorderSubtle),
                    modifier = Modifier.clickable { onOpenSettings() }
                ) {
                    Icon(
                        imageVector = DjDestination.SETTINGS.icon,
                        contentDescription = "Settings",
                        tint = DjTextPrimary,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, accent: Color) {
    Surface(
        color = DjPanelMetal,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun NavigationStrip(
    currentRoute: String,
    onNavigate: (DjDestination) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DjSurfaceDark)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DjDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            Surface(
                color = if (selected) DjRedNeon.copy(alpha = 0.18f) else DjPanelMetal,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) DjRedNeon else DjBorderSubtle
                ),
                modifier = Modifier.clickable { onNavigate(destination) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.title,
                        tint = if (selected) DjRedNeon else DjTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = destination.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) DjTextPrimary else DjTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsoleLayout(
    deckA: DeckUiState,
    deckB: DeckUiState,
    crossfader: Float,
    masterVolume: Float,
    onLoadA: () -> Unit,
    onLoadB: () -> Unit,
    onTogglePlayA: () -> Unit,
    onTogglePlayB: () -> Unit,
    onCueA: () -> Unit,
    onCueB: () -> Unit,
    onSeekA: (Float) -> Unit,
    onSeekB: (Float) -> Unit,
    onVolumeA: (Float) -> Unit,
    onVolumeB: (Float) -> Unit,
    onPitchA: (Float) -> Unit,
    onPitchB: (Float) -> Unit,
    onCrossfaderChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DeckPanel(
            deckName = "DECK A",
            accent = DeckAAccent,
            state = deckA,
            onLoad = onLoadA,
            onTogglePlay = onTogglePlayA,
            onCue = onCueA,
            onSeek = onSeekA,
            onVolumeChange = onVolumeA,
            onPitchChange = onPitchA,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        MixerPanel(
            crossfader = crossfader,
            masterVolume = masterVolume,
            onCrossfaderChange = onCrossfaderChange,
            onMasterVolumeChange = onMasterVolumeChange,
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
        )
        DeckPanel(
            deckName = "DECK B",
            accent = DeckBAccent,
            state = deckB,
            onLoad = onLoadB,
            onTogglePlay = onTogglePlayB,
            onCue = onCueB,
            onSeek = onSeekB,
            onVolumeChange = onVolumeB,
            onPitchChange = onPitchB,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun DeckPanel(
    deckName: String,
    accent: