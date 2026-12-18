package com.djmasterstudio.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class LibraryTrack(
    val uri: Uri,
    val title: String
)

private val LibPanel = Color(0xFF1B1C22)
private val LibBorder = Color(0xFF2D2F3A)
private val LibRed = Color(0xFFFF1744)
private val LibCyan = Color(0xFF00E5FF)
private val LibText = Color(0xFFF5F7FA)
private val LibMuted = Color(0xFF9AA0AE)

@Composable
fun LibraryScreen(
    tracks: List<LibraryTrack>,
    onAddTrack: () -> Unit,
    onLoadToDeck: (Int, Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = LibPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, LibBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TRACK LIBRARY (${tracks.size})",
                    color = LibText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Button(
                    onClick = onAddTrack,
                    colors = ButtonDefaults.buttonColors(containerColor = LibRed, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("+ ADD TRACK", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No tracks yet. Tap + ADD TRACK or LOAD on Deck A/B.",
                        color = LibMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(tracks, key = { it.uri.toString() }) { track ->
                        Surface(
                            color = Color(0xFF14151A),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, LibBorder)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = track.title,
                                    color = LibText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { onLoadToDeck(0, track.uri) },
                                    colors = ButtonDefaults.buttonColors(containerColor = LibRed, contentColor = Color.Black),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("DECK A", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onLoadToDeck(1, track.uri) },
                                    colors = ButtonDefaults.buttonColors(containerColor = LibCyan, contentColor = Color.Black),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("DECK B", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}