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

private val StPanel = Color(0xFF1B1C22)
private val StBorder = Color(0xFF2D2F3A)
private val StRed = Color(0xFFFF1744)
private val StCyan = Color(0xFF00E5FF)
private val StText = Color(0xFFF5F7FA)
private val StMuted = Color(0xFF9AA0AE)

@Composable
fun SettingsScreen(
    engineStatus: String,
    sampleRate: Int,
    burstFrames: Int,
    modifier: Modifier = Modifier
) {
    val latencyMs = if (sampleRate > 0) (burstFrames * 1000f) / sampleRate.toFloat() else 0f

    Surface(
        modifier = modifier.fillMaxSize(),
        color = StPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, StBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("SETTINGS & AUDIO ENGINE", color = StRed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Surface(color = Color(0xFF14151A), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, StRed.copy(alpha = 0.65f))) {
                    Text("BABA", color = StText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
                }
            }

            Row(modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(modifier = Modifier.weight(1f).fillMaxHeight(), color = Color(0xFF14151A), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, StBorder)) {
                    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                        Text("HARDWARE AUDIO", color = StCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        InfoRow("Engine", engineStatus)
                        InfoRow("Sample Rate", "$sampleRate Hz")
                        InfoRow("Buffer Burst", "$burstFrames frames (~${"%.1f".format(latencyMs)} ms)")
                        InfoRow("Limiter", "Master Soft-Knee Tanh ON")
                        InfoRow("Safety", "Auto-Pause on Unplug ON")
                    }
                }

                Surface(modifier = Modifier.weight(1f).fillMaxHeight(), color = Color(0xFF14151A), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, StBorder)) {
                    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                        Text("ROUTING & ABOUT", color = StRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        InfoRow("Headphone Cue", "USB 4-ch interface needed for stereo cue")
                        InfoRow("Fallback Mode", "Split-Mono (L=Master, R=Cue)")
                        InfoRow("Recordings", "Music/BABA_Recordings/")
                        InfoRow("App", "DJ MASTER STUDIO v0.8")
                        InfoRow("Company", "BABA")
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = StMuted, fontSize = 10.sp)
        Text(value, color = StText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}