package com.djmasterstudio.ui.screens

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private data class SamplerPadInfo(val id: Int, val name: String, val color: Color)

private val DefaultPads = listOf(
    SamplerPadInfo(0, "AIRHORN", Color(0xFFFF1744)),
    SamplerPadInfo(1, "SIREN", Color(0xFFFF6D00)),
    SamplerPadInfo(2, "LASER", Color(0xFF00E5FF)),
    SamplerPadInfo(3, "SUB BOOM", Color(0xFFD500F9)),
    SamplerPadInfo(4, "CLAP", Color(0xFFFFC107)),
    SamplerPadInfo(5, "SWEEP", Color(0xFF00E676)),
    SamplerPadInfo(6, "RISER", Color(0xFF2979FF)),
    SamplerPadInfo(7, "DROP", Color(0xFFFF4081))
)

@Composable
fun SamplerScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var volume by remember { mutableFloatStateOf(0.85f) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF1B1C22),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFF2D2F3A))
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
                Text("8-SLOT DJ SAMPLER", color = Color(0xFFFF1744), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(180.dp)) {
                    Text("VOL", color = Color(0xFF9AA0AE), fontSize = 10.sp)
                    Spacer(Modifier.width(6.dp))
                    Slider(
                        value = volume,
                        onValueChange = { volume = it },
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFFF1744), activeTrackColor = Color(0xFFFF1744)),
                        modifier = Modifier.height(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0..1) {
                    Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (col in 0..3) {
                            val pad = DefaultPads[row * 4 + col]
                            Button(
                                onClick = {
                                    val vol = volume
                                    scope.launch(Dispatchers.Default) { playSynthPad(pad.id, vol) }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14151A), contentColor = pad.color),
                                border = BorderStroke(1.5.dp, pad.color),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${pad.id + 1}", fontSize = 10.sp, color = Color(0xFF9AA0AE))
                                    Text(pad.name, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun playSynthPad(padId: Int, volume: Float) {
    val sr = 44100
    val durSec = when (padId) {
        0 -> 0.55; 1 -> 0.65; 2 -> 0.30; 3 -> 0.55
        4 -> 0.22; 5 -> 0.60; 6 -> 0.70; else -> 0.50
    }
    val count = (sr * durSec).toInt()
    val pcm = ShortArray(count)
    var phase = 0.0
    val rng = Random(padId * 31 + 7)

    for (i in 0 until count) {
        val t = i.toDouble() / sr
        val norm = t / durSec
        val sample = when (padId) {
            0 -> (sin(2 * PI * 420 * t) + sin(2 * PI * 525 * t) * 0.7 + sin(2 * PI * 630 * t) * 0.5) * 0.4 * exp(-norm * 1.4)
            1 -> {
                val freq = 600.0 + 420.0 * sin(2 * PI * 5.0 * t)
                phase += 2 * PI * freq / sr
                sin(phase) * 0.55 * (1.0 - norm * 0.5)
            }
            2 -> {
                val freq = 1800.0 * exp(-norm * 3.8)
                phase += 2 * PI * freq / sr
                sin(phase) * 0.65 * (1.0 - norm)
            }
            3 -> {
                val freq = 130.0 * exp(-norm * 4.0) + 38.0
                phase += 2 * PI * freq / sr
                sin(phase) * 0.85 * exp(-norm * 2.5)
            }
            4 -> (rng.nextDouble() * 2 - 1) * exp(-norm * 12.0) * 0.8
            5 -> (rng.nextDouble() * 2 - 1) * norm * (1.0 - norm) * 2.2
            6 -> {
                val freq = 220.0 + 1200.0 * norm * norm
                phase += 2 * PI * freq / sr
                sin(phase) * 0.5 * norm
            }
            else -> {
                val freq = 320.0 * exp(-norm * 3.5) + 45.0
                phase += 2 * PI * freq / sr
                (sin(phase) + (rng.nextDouble() * 0.25 - 0.125)) * 0.75 * exp(-norm * 2.0)
            }
        }
        pcm[i] = (sample * volume.coerceIn(0f, 1f) * 30000.0).toInt().coerceIn(-32767, 32767).toShort()
    }

    val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sr)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

    try {
        track.write(pcm, 0, pcm.size)
        track.play()
        Thread.sleep((durSec * 1000).toLong() + 40)
    } catch (_: Throwable) {
    } finally {
        try { track.stop() } catch (_: Throwable) {}
        try { track.release() } catch (_: Throwable) {}
    }
}