package com.vibetraining.assistant.bike.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.bike.ActiveRide
import com.vibetraining.assistant.bike.BikeDevices
import com.vibetraining.assistant.bike.BikeRole
import com.vibetraining.assistant.bike.ble.ClickDiagnosis
import com.vibetraining.assistant.bike.ble.ClickProtocol
import com.vibetraining.assistant.bike.ble.GearShift
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.data.BikeSettings
import com.vibetraining.assistant.bike.data.BikeSettingsStore
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.ScreenTitle
import com.vibetraining.assistant.update.AppUpdater
import kotlinx.coroutines.delay

/** Shows live what the Zwift Click sends, says where a press gets lost, and copies a report. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClickTroubleshootScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    remember { BikeDevices.init(context); true }
    val click = BikeDevices.click
    val state by click.connectionState.collectAsState()
    val stats by click.stats.collectAsState()
    val log by click.log.collectAsState()
    val saved by BikeDevices.saved.collectAsState()
    val settings by remember { BikeSettingsStore(context).settings }.collectAsState(initial = BikeSettings())
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(BikeDevices.allowed(context)) }
    var bluetoothOn by remember { mutableStateOf(click.bluetoothOn) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = BikeDevices.allowed(context)
        if (allowed) BikeDevices.open()
    }
    DisposableEffect(Unit) {
        BikeDevices.open()
        onDispose { if (ActiveRide.engine.value == null) BikeDevices.close() }
    }
    // Neither of these tells when it changes, and both are changed outside the app.
    LaunchedEffect(Unit) {
        while (true) {
            val now = BikeDevices.allowed(context)
            if (now && !allowed) BikeDevices.open()
            allowed = now
            bluetoothOn = click.bluetoothOn
            delay(1_000)
        }
    }

    val erg = settings.mode == ResistanceMode.ERG
    val diagnosis = ClickDiagnosis.of(allowed, bluetoothOn, saved[BikeRole.CLICK] != null, state, stats, erg)
    val connected = state == TrainerConnectionState.Connected

    fun report() = buildString {
        appendLine("Zwift Click report, app ${AppUpdater.currentVersion(context)}")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine("Result: ${diagnosis.title}")
        appendLine("Link: $state, type ${stats.pod ?: "unknown"}, mode ${settings.mode}")
        appendLine("Messages ${stats.received}, about buttons ${stats.buttonMessages}, presses ${stats.shifts}")
        log.forEach { appendLine(it) }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { ScreenTitle("Zwift Click check") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            diagnosis.title, fontWeight = FontWeight.SemiBold,
                            color = if (diagnosis.works) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        )
                        Text(diagnosis.advice)
                        if (!allowed) PrimaryButton("Allow Bluetooth", onClick = { launcher.launch(BikeDevices.permissions()) })
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (connected) "${ClickProtocol.podName(stats.pod)} · connected" else "Not connected")
                        Text("Messages received: ${stats.received}")
                        Text("About buttons: ${stats.buttonMessages}")
                        Text("Gear presses: ${stats.shifts}")
                        Text(
                            "Last press: " + when (stats.lastShift) {
                                GearShift.UP -> "harder"
                                GearShift.DOWN -> "easier"
                                null -> "none yet"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        "Wake up: one pod", onClick = { click.wakeUp(firstGeneration = true) },
                        enabled = connected, modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(
                        "Wake up: pair", onClick = { click.wakeUp(firstGeneration = false) },
                        enabled = connected, modifier = Modifier.fillMaxWidth(),
                    )
                    PrimaryButton(
                        if (copied) "Report copied" else "Copy report",
                        onClick = { clipboard.setText(AnnotatedString(report())); copied = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item { Text("What the Click and the app said, newest first", fontWeight = FontWeight.SemiBold) }
            items(log.asReversed()) {
                Text(it.toString(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
