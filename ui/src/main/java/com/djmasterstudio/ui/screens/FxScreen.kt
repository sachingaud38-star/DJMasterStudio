package com.djmasterstudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class MasterFxState(
    val filterSweep: Float = 0f,     // -1 = Low-Pass, 0 = Off, +1 = High-Pass
    val echoMix: Float = 0f,         // 0..1
    val echoTimeMs: Float = 280f,    // 80..700 ms
    val echoFeedback: Float = 0.35f, // 0..0.85
    val reverbMix: Float = 0f        // 0..1
)

private val FxPanel = Color(0xFF1B1C22)
private val FxBorder = Color(0xFF2D2F3A)
private val FxRed = Color(0xFFFF1744)
private val FxCyan = Color(0xFF00E5FF)
private val FxText = Color(0xFFF5F7FA)
private val FxMuted = Color(0xFF9AA0AE)

@Composable
fun FxScreen(
    state: MasterFxState,
    onChange: (MasterFxState) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = FxPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, FxBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MASTER DJ FX", color = FxRed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedButton(
                    onClick = { onChange(MasterFxState()) },
                    border = BorderStroke(1.dp, FxBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) { Text("RESET FX", color = FxText, fontSize = 10.sp) }
            }

            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    color = Color(0xFF14151A),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FxRed.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text("FILTER & REVERB", color = FxRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        FxSliderRow(
                            label = "FILTER (LPF / HPF)",
                            valueText = when {
                                state.filterSweep < -0.05f -> "LPF ${(-state.filterSweep * 100).roundToInt()}%"
                                state.filterSweep > 0.05f -> "HPF ${(state.filterSweep * 100).roundToInt()}%"
                                else -> "OFF"
                            },
                            value = state.filterSweep,
                            range = -1f..1f,
                            accent = FxRed,
                            onValueChange = { onChange(state.copy(filterSweep = it)) }
                        )
                        FxSliderRow(
                            label = "REVERB MIX",
                            valueText = "${(state.reverbMix * 100).roundToInt()}%",
                            value = state.reverbMix,
                            range = 0f..1f,
                            accent = FxRed,
                            onValueChange = { onChange(state.copy(reverbMix = it)) }
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    color = Color(0xFF14151A),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FxCyan.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text("ECHO / DELAY", color = FxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        FxSliderRow(
                            label = "ECHO MIX",
                            valueText = "${(state.echoMix * 100).roundToInt()}%",
                            value = state.echoMix,
                            range = 0f..1f,
                            accent = FxCyan,
                            onValueChange = { onChange(state.copy(echoMix = it)) }
                        )
                        FxSliderRow(
                            label = "DELAY TIME",
                            valueText = "${state.echoTimeMs.roundToInt()} ms",
                            value = state.echoTimeMs,
                            range = 80f..700f,
                            accent = FxCyan,
                            onValueChange = { onChange(state.copy(echoTimeMs = it)) }
                        )
                        FxSliderRow(
                            label = "FEEDBACK",
                            valueText = "${(state.echoFeedback * 100).roundToInt()}%",
                            value = state.echoFeedback,
                            range = 0f..0.85f,
                            accent = FxCyan,
                            onValueChange = { onChange(state.copy(echoFeedback = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FxSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = FxMuted, fontSize = 10.sp)
            Text(valueText, color = FxText, fontSize = 10.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = FxBorder
            ),
            modifier = Modifier.height(22.dp)
        )
    }
}