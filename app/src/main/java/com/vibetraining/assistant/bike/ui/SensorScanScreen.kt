package com.vibetraining.assistant.bike.ui

import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.theme.ScreenTitle
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.bike.ble.BleSensor
import com.vibetraining.assistant.bike.ble.TrainerConnectionState

/** Scan for and connect one Bluetooth device: trainer, heart-rate strap or Zwift Click. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorScanScreen(title: String, subtitle: String, sensor: BleSensor, connectedNote: String? = null, onBack: () -> Unit) {
    val state by sensor.connectionState.collectAsState()
    val discovered by sensor.discovered.collectAsState()
    val connectedName by sensor.connectedDeviceName.collectAsState()
    var granted by remember { mutableStateOf(false) }
    val perms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted = r.values.all { it }
        if (granted && sensor.connectionState.value != TrainerConnectionState.Connected) sensor.startScan()
    }
    LaunchedEffect(Unit) { launcher.launch(perms) }
    DisposableEffect(Unit) { onDispose { sensor.stopScan() } }

    Scaffold(topBar = {
        TopAppBar(
            title = { ScreenTitle(title) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            Text(
                when (state) {
                    TrainerConnectionState.Connected -> "Connected: ${connectedName ?: "device"}"
                    TrainerConnectionState.Connecting -> "Connecting…"
                    TrainerConnectionState.Failed -> "Nothing found. Make sure the device is awake and nearby."
                    else -> subtitle
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state == TrainerConnectionState.Connected && connectedNote != null) {
                Text(connectedNote, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state == TrainerConnectionState.Scanning || state == TrainerConnectionState.Connecting) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                SecondaryButton("Scan again", onClick = { if (granted) sensor.startScan() else launcher.launch(perms) })
                if (state == TrainerConnectionState.Connected) {
                    Spacer(Modifier.width(8.dp))
                    SecondaryButton("Disconnect", onClick = { sensor.disconnect() })
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(discovered, key = { it.address }) { d ->
                    Card(Modifier.fillMaxWidth().clickable { sensor.connect(d.address) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(d.name, fontWeight = FontWeight.SemiBold)
                            Text("${d.rssi} dBm", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (state == TrainerConnectionState.Connected) {
                PrimaryButton("Done", onClick = onBack, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
