package com.djmasterstudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val MxPanel = Color(0xFF1B1C22)
private val MxBorder = Color(0xFF2D2F3A)
private val MxRed = Color(0xFFFF1744)
private val MxCyan = Color(0xFF00E5FF)
private val MxText = Color(0xFFF5F7FA)
private val MxMuted = Color(0xFF9AA0AE)

data class DeckEqState(
    val gain: Float = 1.0f,
    val lowDb: Float = 0.0f,
    val midDb: Float = 0.0f,
    val highDb: Float = 0.0f
)

@Composable
fun MixerScreen(
    eqA: DeckEqState,
    eqB: DeckEqState,
    masterVolume: Float,
    crossfader: Float,
    onEqAChange: (DeckEqState) -> Unit,
    onEqBChange: (DeckEqState) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onCrossfaderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DeckEqCard(
            title = "DECK A EQ",
            accent = MxRed,
            state = eqA,
            onChange = onEqAChange,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )

        Surface(
            modifier = Modifier.weight(0.85f).fillMaxHeight(),
            color = MxPanel,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MxBorder)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MASTER BUS", color = MxText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                EqSliderRow(
                    label = "MASTER",
                    valueText = "${(masterVolume * 100).roundToInt()}%",
                    value = masterVolume,
                    range = 0f..1f,
                    accent = MxRed,
                    onValueChange = onMasterVolumeChange
                )
                EqSliderRow(
                    label = "XFADER (A / B)",
                    valueText = "%.2f".format(crossfader),
                    value = crossfader,
                    range = -1f..1f,
                    accent = MxCyan,
                    onValueChange = onCrossfaderChange
                )
            }
        }

        DeckEqCard(
            title = "DECK B EQ",
            accent = MxCyan,
            state = eqB,
            onChange = onEqBChange,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

@Composable
private fun DeckEqCard(
    title: String,
    accent: Color,
    state: DeckEqState,
    onChange: (DeckEqState) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MxPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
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
                Text(title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedButton(
                    onClick = { onChange(DeckEqState()) },
                    border = BorderStroke(1.dp, MxBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(24.dp)
                ) {
                    Text("RESET", color = MxText, fontSize = 9.sp)
                }
            }
            EqSliderRow(
                label = "GAIN",
                valueText = "${(state.gain * 100).roundToInt()}%",
                value = state.gain,
                range = 0f..2f,
                accent = accent,
                onValueChange = { onChange(state.copy(gain = it)) }
            )
            EqSliderRow(
                label = "HIGH",
                valueText = formatDb(state.highDb),
                value = state.highDb,
                range = -18f..12f,
                accent = accent,
                onValueChange = { onChange(state.copy(highDb = it)) }
            )
            EqSliderRow(
                label = "MID",
                valueText = formatDb(state.midDb),
                value = state.midDb,
                range = -18f..12f,
                accent = accent,
                onValueChange = { onChange(state.copy(midDb = it)) }
            )
            EqSliderRow(
                label = "LOW",
                valueText = formatDb(state.lowDb),
                value = state.lowDb,
                range = -18f..12f,
                accent = accent,
                onValueChange = { onChange(state.copy(lowDb = it)) }
            )
        }
    }
}

@Composable
private fun EqSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = MxMuted, fontSize = 10.sp)
            Text(valueText, color = MxText, fontSize = 10.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MxBorder
            ),
            modifier = Modifier.height(22.dp)
        )
    }
}

private fun formatDb(db: Float): String {
    val sign = if (db > 0.05f) "+" else ""
    return "$sign${"%.1f".format(db)} dB"
}