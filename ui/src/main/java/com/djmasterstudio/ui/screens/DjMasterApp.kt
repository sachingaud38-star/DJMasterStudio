package com.djmasterstudio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.djmasterstudio.ui.theme.DeckAAccent
import com.djmasterstudio.ui.theme.DeckBAccent
import com.djmasterstudio.ui.theme.DjBlack
import com.djmasterstudio.ui.theme.DjBorderSubtle
import com.djmasterstudio.ui.theme.DjPanelElevated
import com.djmasterstudio.ui.theme.DjPanelMetal
import com.djmasterstudio.ui.theme.DjRedNeon
import com.djmasterstudio.ui.theme.DjSurfaceDark
import com.djmasterstudio.ui.theme.DjTextPrimary
import com.djmasterstudio.ui.theme.DjTextSecondary

@Composable
fun DjMasterApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: DjDestination.CONSOLE.route

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DjBlack)
    ) {
        TopStatusBar(
            onOpenSettings = {
                navController.navigate(DjDestination.SETTINGS.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )

        NavigationStrip(
            currentRoute = currentRoute,
            onNavigate = { destination ->
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            NavHost(
                navController = navController,
                startDestination = DjDestination.CONSOLE.route
            ) {
                DjDestination.entries.forEach { destination ->
                    composable(destination.route) {
                        if (destination == DjDestination.CONSOLE) {
                            ConsoleLayoutShell()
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
private fun TopStatusBar(onOpenSettings: () -> Unit) {
    Surface(
        color = DjSurfaceDark,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(DjRedNeon)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DJ MASTER STUDIO",
                    style = MaterialTheme.typography.titleMedium,
                    color = DjTextPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                StatusChip(text = "v0.1 PHASE 1", accent = DjRedNeon)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(text = "MASTER --.- BPM", accent = DjTextSecondary)
                StatusChip(text = "AUDIO: PHASE 2", accent = DeckBAccent)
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
                            .padding(6.dp)
                            .size(18.dp)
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.title,
                        tint = if (selected) DjRedNeon else DjTextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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
private fun ConsoleLayoutShell() {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DeckShellPanel(
            deckName = "DECK A",
            accent = DeckAAccent,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        MixerShellPanel(
            modifier = Modifier
                .width(150.dp)
                .fillMaxHeight()
        )
        DeckShellPanel(
            deckName = "DECK B",
            accent = DeckBAccent,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun DeckShellPanel(
    deckName: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DjPanelMetal,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = deckName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                StatusChip(text = "NO TRACK", accent = DjTextSecondary)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Jog Wheel & Waveform",
                    style = MaterialTheme.typography.titleMedium,
                    color = DjTextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Wired to Oboe C++ audio engine in Phases 2–4",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DjTextSecondary
                )
            }

            Surface(
                color = DjPanelElevated,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, DjBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("BPM --.-", style = MaterialTheme.typography.labelMedium, color = accent)
                    Text("PITCH 0.0%", style = MaterialTheme.typography.labelMedium, color = DjTextSecondary)
                }
            }
        }
    }
}

@Composable
private fun MixerShellPanel(modifier: Modifier = Modifier) {
    Surface(
        color = DjSurfaceDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DjBorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "MIXER",
                style = MaterialTheme.typography.labelMedium,
                color = DjRedNeon
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "3-Band EQ",
                    style = MaterialTheme.typography.labelSmall,
                    color = DjTextPrimary
                )
                Text(
                    text = "Gain • Filter",
                    style = MaterialTheme.typography.labelSmall,
                    color = DjTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Active in Phase 3",
                    style = MaterialTheme.typography.labelSmall,
                    color = DjTextSecondary
                )
            }
            Surface(
                color = DjPanelMetal,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, DjRedNeon.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "CROSSFADER",
                    style = MaterialTheme.typography.labelSmall,
                    color = DjTextPrimary,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ModuleShellScreen(destination: DjDestination) {
    Surface(
        color = DjPanelMetal,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DjBorderSubtle),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = destination.title,
                tint = DjRedNeon,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = destination.title.uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                color = DjTextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            StatusChip(text = "SCHEDULED: ${destination.phaseLabel}", accent = DjRedNeon)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = destination.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = DjTextSecondary
            )
        }
    }
}