package com.vibetraining.assistant.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.ScreenTitle

/** Past training blocks, kept read-only-ish for reference. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    onBack: () -> Unit,
    onLogChicago26: () -> Unit,
    onCompare: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle("Archive") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MainButton("Log Chicago 26", "Berlin W1–W26", Icons.Rounded.DirectionsRun, Lake.Run, onLogChicago26)
            MainButton("Compare", "Montréal · Chicago · Berlin", Icons.Rounded.BarChart, Lake.Blue, onCompare)
        }
    }
}
