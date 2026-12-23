package com.vibetraining.assistant.bike.ui

import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.ui.components.LakeChip
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.ScreenTitle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.bike.BikeDevices
import com.vibetraining.assistant.bike.data.BikeChicagoLog
import com.vibetraining.assistant.bike.data.BikeStrava
import com.vibetraining.assistant.bike.data.StravaUploadResult
import com.vibetraining.assistant.bike.export.TcxWriter
import com.vibetraining.assistant.bike.export.FitWriter
import com.vibetraining.assistant.bike.garmin.GarminImport
import com.vibetraining.assistant.bike.garmin.GarminImportScreen
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vibetraining.assistant.bike.session.BlockKind
import com.vibetraining.assistant.bike.session.IndoorRideEngine
import com.vibetraining.assistant.bike.session.StepStatus
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BikeSummaryScreen(engine: IndoorRideEngine, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by engine.state.collectAsState()
    val points = remember { engine.recorder.snapshot() }
    val startMillis = remember { engine.recorder.startTimeMillis }
    val name = remember { engine.workout.name }
    val tcx = remember { TcxWriter.write(name, points) }
    val avgHr = remember { points.filter { it.heartRate > 0 }.map { it.heartRate }.average().takeIf { !it.isNaN() } }
    val hard = remember { IndoorRideEngine.classify(engine.workout).any { it == BlockKind.HARD } }
    val fitSteps = remember {
        val kinds = IndoorRideEngine.classify(engine.workout)
        val anyHard = kinds.any { it == BlockKind.HARD }
        val live = engine.state.value.workout?.steps.orEmpty()
        engine.workout.steps.mapIndexed { i, st ->
            FitWriter.Step(
                seconds = st.seconds,
                targetWatts = live.getOrNull(i)?.targetWatts ?: 0,
                kind = when (kinds.getOrNull(i)) {
                    BlockKind.WARMUP -> FitWriter.StepKind.WARMUP
                    BlockKind.COOLDOWN -> FitWriter.StepKind.COOLDOWN
                    BlockKind.HARD -> FitWriter.StepKind.WORK
                    else -> if (anyHard) FitWriter.StepKind.RECOVERY else FitWriter.StepKind.WORK
                },
            )
        }
    }
    val score = s.workout?.overallScore ?: 0
    val fileBase = remember { "vibe-bike-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(startMillis)) }

    var effort by remember { mutableIntStateOf(if (hard) 4 else 2) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var stravaMsg by remember { mutableStateOf<String?>(null) }
    var logMsg by remember { mutableStateOf<String?>(null) }
    var garminMsg by remember { mutableStateOf<String?>(null) }
    var garminFile by remember { mutableStateOf<File?>(null) }
    var stravaId by remember { mutableStateOf<Long?>(null) }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.garmin.tcx+xml")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(tcx.toByteArray()) }
        }
    }
    BackHandler { onDone() }

    val note = buildString {
        append(name)
        if (score > 0) append(" · score $score%")
        append(" · avg ${s.avgPowerWatts} W")
        if (!engine.recordedWithTrainer) append(" · demo, no trainer")
    }

    fun save() {
        saving = true
        scope.launch {
            val res = BikeStrava.upload(
                context, name, "$note\nRidden in Vibe Training", tcx.toByteArray(), fileBase,
            ) { stravaMsg = it }
            stravaMsg = when (res) {
                is StravaUploadResult.Success -> { stravaId = res.activityId; "On Strava." }
                StravaUploadResult.NotConfigured -> "Strava keys aren't set in Settings, so it wasn't uploaded."
                is StravaUploadResult.Error -> "Strava: ${res.message}"
            }
            logMsg = BikeChicagoLog.add(
                context,
                BikeChicagoLog.Entry(
                    stravaId = stravaId, startMillis = startMillis, name = name,
                    km = s.distanceMeters / 1000.0, movingSec = s.elapsedSeconds.toInt(), avgHr = avgHr,
                    hard = hard, effort = effort, note = note,
                ),
            )
            saving = false
            saved = true
        }
    }

    Scaffold(topBar = { TopAppBar(title = { ScreenTitle("Ride done") }) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row { Stat("Time", clock(s.elapsedSeconds), Modifier.weight(1f)); Stat("Distance", "%.1f km".format(s.distanceMeters / 1000), Modifier.weight(1f)) }
                    Row { Stat("Avg power", "${s.avgPowerWatts} W", Modifier.weight(1f)); Stat("Energy", "%.0f kJ".format(s.energyKilojoules), Modifier.weight(1f)) }
                    Row { Stat("Avg heart rate", avgHr?.let { "${it.toInt()} bpm" } ?: "–", Modifier.weight(1f)); Stat("Score", if (score > 0) "$score%" else "–", Modifier.weight(1f)) }
                }
            }
            val done = s.workout?.steps?.filter { it.status == StepStatus.DONE && it.ftpFraction >= 0.85 }.orEmpty()
            if (done.isNotEmpty()) {
                Text("Hard intervals", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                done.forEachIndexed { i, st ->
                    Text("${i + 1}. ${clock(st.seconds.toLong())} at ${st.targetWatts} W target: averaged ${st.avgWatts} W (${st.scorePct}%)")
                }
            }
            Text("How hard did it feel?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "Easy", 2 to "Light", 3 to "OK", 4 to "Hard", 5 to "Max").forEach { (v, l) ->
                    LakeChip(l, selected = effort == v, onClick = { if (!saved) effort = v })
                }
            }
            PrimaryButton(
                if (saving) "Saving…" else if (saved) "Saved" else "Save to Strava and the log",
                onClick = { save() },
                enabled = !saving && !saved,
                modifier = Modifier.fillMaxWidth(),
            )
            stravaMsg?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            logMsg?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedButton(
                onClick = {
                    garminMsg = null
                    scope.launch {
                        val f = GarminImport.rideFile(context, fileBase)
                        val ok = withContext(Dispatchers.IO) { runCatching { FitWriter.write(f, points, startMillis, name, fitSteps) }.isSuccess }
                        if (ok) garminFile = f else garminMsg = "Couldn't make the ride file for Garmin."
                    }
                },
                enabled = points.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = MaterialTheme.shapes.medium,
            ) { Text("SEND TO GARMIN", fontFamily = com.vibetraining.assistant.ui.theme.Barlow, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            garminMsg?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            SecondaryButton("Save the TCX file", onClick = { saveFile.launch("$fileBase.tcx") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onDone, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                Text(if (saved) "Done" else "Close without saving")
            }
        }
    }
    garminFile?.let { f ->
        Dialog(onDismissRequest = { garminFile = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            GarminImportScreen(rideFile = f, onClose = { garminFile = null; garminMsg = "Check Garmin Connect for the ride." })
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}
