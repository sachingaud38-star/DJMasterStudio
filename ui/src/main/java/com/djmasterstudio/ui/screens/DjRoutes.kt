package com.djmasterstudio.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class DjDestination(
    val route: String,
    val title: String,
    val phaseLabel: String,
    val subtitle: String,
    val icon: ImageVector
) {
    CONSOLE(
        route = "console",
        title = "DJ Console",
        phaseLabel = "Phase 2–4",
        subtitle = "Dual-Deck Mixer • Jog Wheels • Live Waveforms • Crossfader",
        icon = Icons.Filled.Tune
    ),
    LIBRARY(
        route = "library",
        title = "Library",
        phaseLabel = "Phase 4",
        subtitle = "Local Music • Storage Access Framework • Search & Playlists",
        icon = Icons.Filled.LibraryMusic
    ),
    EFFECTS(
        route = "effects",
        title = "Effects",
        phaseLabel = "Phase 6",
        subtitle = "Echo • Reverb • Flanger • Phaser • Filter • Bit Crusher • Brake",
        icon = Icons.Filled.AutoAwesome
    ),
    SAMPLER(
        route = "sampler",
        title = "Sampler",
        phaseLabel = "Phase 6",
        subtitle = "8-Slot Low-Latency Pad Bank • One-Shot & Loop Modes",
        icon = Icons.Filled.GridView
    ),
    RECORDING(
        route = "recording",
        title = "Record",
        phaseLabel = "Phase 7",
        subtitle = "Master Bus WAV Capture • Pause/Resume • Export & History",
        icon = Icons.Filled.FiberManualRecord
    ),
    ANALYZER(
        route = "analyzer",
        title = "Analyzer",
        phaseLabel = "Phase 5 & 8",
        subtitle = "BPM Detection • Beat Grid • Confidence Score • Musical Key",
        icon = Icons.Filled.Analytics
    ),
    SETTINGS(
        route = "settings",
        title = "Settings",
        phaseLabel = "Phase 2 & 8",
        subtitle = "Audio Output • Latency Buffer • Headphone Cue • USB Device",
        icon = Icons.Filled.Settings
    ),
    HELP(
        route = "help",
        title = "Help",
        phaseLabel = "Phase 10",
        subtitle = "DJ Master Studio Guides • Shortcuts • Hardware Limitations",
        icon = Icons.Filled.HelpOutline
    )
}