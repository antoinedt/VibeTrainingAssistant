package com.vibetraining.assistant.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.ui.theme.FlagStripes
import com.vibetraining.assistant.ui.theme.Lake

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCalendar: () -> Unit,
    onTraining: () -> Unit,
    onCompare: () -> Unit,
    onGym: () -> Unit,
    onChicago: () -> Unit,
    onBike: () -> Unit,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    // null until the stored prefs have loaded, so the redirect can tell
    // "still loading" apart from "loaded but empty" (which means → Settings).
    val prefs by prefsManager.preferences.collectAsState(initial = null)

    // Strava sync now lives in the Training Log (a manual button next to
    // "End week"), so Home no longer syncs. It only steers a first-run user to
    // Settings when Strava credentials haven't been entered yet.
    LaunchedEffect(prefs?.stravaClientId, prefs?.stravaClientSecret) {
        val p = prefs ?: return@LaunchedEffect
        if (p.stravaClientId.isBlank() || p.stravaClientSecret.isBlank()) onSettings()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Text(
                    text = "CHICAGO 2027",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                FlagStripes()
                Text(
                    text = "TRAINING ASSISTANT",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MainButton("Calendar", "Everything done · what's planned", Icons.Rounded.CalendarMonth, Lake.Blue, onCalendar)
                MainButton("Chicago 2027", "Winter base · Dec–May", Icons.Rounded.Flag, Lake.Run, onChicago)
                MainButton("Indoor bike", "Interval sessions · side-scroller", Icons.Rounded.DirectionsBike, Lake.Ride, onBike)
                MainButton("Training Log", "Berlin W1–W26", Icons.Rounded.DirectionsRun, Lake.Run, onTraining)
                MainButton("Compare", "Montréal · Chicago · Berlin", Icons.Rounded.BarChart, Lake.Blue, onCompare)
                MainButton("Gym", "VibeGym sessions and workouts", Icons.Rounded.FitnessCenter, Lake.Gym, onGym)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MainButton(
    label: String,
    description: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = label.uppercase(), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
