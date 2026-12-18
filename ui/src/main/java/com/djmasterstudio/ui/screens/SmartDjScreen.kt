package com.djmasterstudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SmartDeckState(
    val bpm: Float = 0f,
    val pitchPercent: Float = 0f,
    val hotCues: List<Double?> = List(8) { null },
    val loopActive: Boolean = false,
    val loopStartSec: Double = 0.0,
    val loopEndSec: Double = 0.0
) {
    val effectiveBpm: Float get() = bpm * (1f + pitchPercent / 100f)
}

private val SmPanel = Color(0xFF1B1C22)
private val SmBorder = Color(0xFF2D2F3A)
private val SmRed = Color(0xFFFF1744)
private val SmCyan = Color(0xFF00E5FF)
private val SmText = Color(0xFFF5F7FA)
private val SmMuted = Color(0xFF9AA0AE)

@Composable
fun SmartDjScreen(
    smartA: SmartDeckState,
    smartB: SmartDeckState,
    onSyncAToB: () -> Unit,
    onSyncBToA: () -> Unit,
    onHotCueTap: (deckIdx: Int, padIdx: Int, clearMode: Boolean) -> Unit,
    onSetLoopBeats: (deckIdx: Int, beats: Float) -> Unit,
    onExitLoop: (deckIdx: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var clearMode by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Top Sync Bar
        Surface(color = SmPanel, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, SmBorder)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = onSyncAToB,
                    enabled = smartA.bpm > 0f && smartB.bpm > 0f,
                    colors = ButtonDefaults.buttonColors(containerColor = SmRed, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("SYNC A → B", fontSize = 10.sp, fontWeight = FontWeight.Bold) }

                OutlinedButton(
                    onClick = { clearMode = !clearMode },
                    border = BorderStroke(1.dp, if (clearMode) SmRed else SmBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(if (clearMode) "CLEAR: ON" else "CLEAR: OFF", color = if (clearMode) SmRed else SmText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onSyncBToA,
                    enabled = smartA.bpm > 0f && smartB.bpm > 0f,
                    colors = ButtonDefaults.buttonColors(containerColor = SmCyan, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("SYNC B → A", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }

        // Deck A & B Smart Cards
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmartDeckCard(
                title = "DECK A", accent = SmRed, state = smartA,
                onHotCueTap = { pad -> onHotCueTap(0, pad, clearMode) },
                onSetLoop = { beats -> onSetLoopBeats(0, beats) },
                onExitLoop = { onExitLoop(0) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            SmartDeckCard(
                title = "DECK B", accent = SmCyan, state = smartB,
                onHotCueTap = { pad -> onHotCueTap(1, pad, clearMode) },
                onSetLoop = { beats -> onSetLoopBeats(1, beats) },
                onExitLoop = { onExitLoop(1) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun SmartDeckCard(
    title: String,
    accent: Color,
    state: SmartDeckState,
    onHotCueTap: (Int) -> Unit,
    onSetLoop: (Float) -> Unit,
    onExitLoop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = SmPanel, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = if (state.bpm > 0f) "${"%.1f".format(state.effectiveBpm)} BPM" else "-- BPM",
                    color = SmText, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }

            // 8 Hot Cues (2 rows of 4)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("HOT CUES (1–8)", color = SmMuted, fontSize = 9.sp)
                for (row in 0..1) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (col in 0..3) {
                            val idx = row * 4 + col
                            val cueSec = state.hotCues[idx]
                            val isSet = cueSec != null
                            Button(
                                onClick = { onHotCueTap(idx) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSet) accent else Color(0xFF262933),
                                    contentColor = if (isSet) Color.Black else SmText
                                ),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(30.dp)
                            ) {
                                Text(if (isSet) "${idx + 1} • ${cueSec!!.toInt()}s" else "${idx + 1}", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Beat Loops
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (state.loopActive) "LOOP: ACTIVE" else "BEAT LOOPS", color = if (state.loopActive) accent else SmMuted, fontSize = 9.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.5f to "1/2", 1f to "1", 2f to "2", 4f to "4").forEach { (beats, label) ->
                        OutlinedButton(
                            onClick = { onSetLoop(beats) },
                            border = BorderStroke(1.dp, accent),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(26.dp)
                        ) { Text(label, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                    }
                    OutlinedButton(
                        onClick = onExitLoop,
                        border = BorderStroke(1.dp, SmBorder),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(26.dp)
                    ) { Text("EXIT", color = SmText, fontSize = 9.sp) }
                }
            }
        }
    }
}