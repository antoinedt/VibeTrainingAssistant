package com.vibetraining.assistant.bike.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.bike.BikeDevices
import com.vibetraining.assistant.bike.ble.GearShift
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.session.BlockKind
import com.vibetraining.assistant.bike.session.IndoorRideEngine
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.bike.session.RideStatus
import com.vibetraining.assistant.bike.session.StepStatus

/** Power zone colour for a step's share of FTP. */
fun zoneColor(frac: Double): Color = when {
    frac < 0.56 -> Color(0xFF8A8FA3)
    frac < 0.76 -> Color(0xFF3B8FE0)
    frac < 0.91 -> Color(0xFF3FB950)
    frac < 1.06 -> Color(0xFFF2C230)
    frac < 1.21 -> Color(0xFFF0883E)
    else -> Color(0xFFE5484D)
}

fun clock(sec: Long): String = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60)
    else "%d:%02d".format(sec / 60, sec % 60)

private fun kindLabel(k: BlockKind) = when (k) {
    BlockKind.WARMUP -> "Warm-up"
    BlockKind.HARD -> "Hard"
    BlockKind.EASY -> "Recovery"
    BlockKind.COOLDOWN -> "Cool-down"
}

@Composable
fun BikeRideScreen(engine: IndoorRideEngine, theme: String, rider: String, steps: List<GameStep>, onFinished: () -> Unit) {
    val s by engine.state.collectAsState()
    val trainerState by BikeDevices.trainer.connectionState.collectAsState()
    var confirmEnd by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(engine) {
        BikeDevices.click.gearEvents.collect { if (it == GearShift.UP) engine.shiftUp() else engine.shiftDown() }
    }
    LaunchedEffect(s.status) { if (s.status == RideStatus.Finished) onFinished() }
    BackHandler { confirmEnd = true }

    val w = s.workout
    val active = w?.steps?.getOrNull(w.activeIndex)
    val target = w?.targetWatts ?: 0

    val game = @Composable { m: Modifier ->
        GameView(
            theme = theme,
            rider = rider,
            steps = steps,
            elapsedMillis = s.elapsedMillis,
            chaserGap = s.chaserGap,
            underTarget = s.underTarget,
            cadence = s.cadenceRpm,
            running = s.status == RideStatus.Running,
            modifier = m,
        )
    }
    val demoBanner = @Composable {
        if (trainerState != TrainerConnectionState.Connected) {
            Text(
                "No trainer connected: this is a demo ride.",
                color = Color(0xFFFFD24A), fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF2A2412)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
    val intervalInfo = @Composable {
        // Interval line
        if (w != null && !w.completed && active != null) {
            val doneFrac = 1f - active.remainingSeconds.toFloat() / active.seconds.coerceAtLeast(1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${kindLabel(s.blockKind)} · step ${w.activeIndex + 1} of ${w.steps.size}",
                    color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                Text("${clock(active.remainingSeconds.toLong())} left", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(
                progress = { doneFrac.coerceIn(0f, 1f) },
                color = zoneColor(active.ftpFraction),
                trackColor = Color(0xFF2A2A3D),
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
        } else if (w?.completed == true) {
            Text("Workout done. Keep spinning or tap Finish.", color = Color(0xFF3FB950), fontWeight = FontWeight.SemiBold)
        }
    }
    val bigNumbers = @Composable {
        // Big numbers
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val powerColor = when {
                target <= 0 -> Color.White
                s.underTarget -> Color(0xFFE5484D)
                s.powerWatts > target * 1.08 -> Color(0xFFF2C230)
                else -> Color(0xFF3FB950)
            }
            Metric("Power", "${s.powerWatts}", "W", powerColor, Modifier.weight(1.3f), big = true)
            Metric("Target", if (target > 0) "$target" else "–", "W", Color.White, Modifier.weight(1f), big = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("Cadence", "${s.cadenceRpm}", "rpm", Color.White, Modifier.weight(1f))
            Metric("Heart rate", if (s.heartRate > 0) "${s.heartRate}" else "–", "bpm", Color(0xFFFF7A90), Modifier.weight(1f))
            Metric("Time", clock(s.elapsedSeconds), "", Color.White, Modifier.weight(1f))
        }
    }
    val gearsRow = @Composable {
        // Gears or ERG
        if (engine.mode == ResistanceMode.GEARS) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { engine.shiftDown() }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Easier", fontSize = 18.sp) }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(80.dp)) {
                    Text("Gear", color = Color(0xFFA9A9C2), fontSize = 12.sp)
                    Text("${s.gear}/${s.gearCount}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(onClick = { engine.shiftUp() }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Harder", fontSize = 18.sp) }
            }
        } else {
            Text(
                "ERG: the trainer holds $target W for you.",
                color = Color(0xFFA9A9C2), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val stepStrip = @Composable {
        // Step strip
        if (w != null) {
            Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                w.steps.forEach { st ->
                    val h = (0.35f + (st.ftpFraction.toFloat() - 0.4f).coerceIn(0f, 1f) * 0.65f)
                    Box(Modifier.weight(st.seconds.toFloat()).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(h)
                                .background(zoneColor(st.ftpFraction).copy(alpha = if (st.status == StepStatus.DONE) 0.45f else 1f))
                                .then(if (st.status == StepStatus.ACTIVE) Modifier.border(2.dp, Color.White) else Modifier)
                        )
                    }
                }
            }
        }
    }
    val smallStats = @Composable {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            SmallStat("Distance", "%.1f km".format(s.distanceMeters / 1000))
            SmallStat("Avg power", "${s.avgPowerWatts} W")
            SmallStat("Energy", "%.0f kJ".format(s.energyKilojoules))
            SmallStat("Score", if ((w?.overallScore ?: 0) > 0) "${w!!.overallScore}%" else "–")
        }
    }
    val controls = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.status == RideStatus.Paused) {
                Button(onClick = { engine.resume() }, modifier = Modifier.weight(1f)) { Text("Resume") }
            } else {
                OutlinedButton(onClick = { engine.pause() }, modifier = Modifier.weight(1f)) { Text("Pause") }
            }
            OutlinedButton(onClick = { confirmEnd = true }, modifier = Modifier.weight(1f)) { Text("Finish") }
        }
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (landscape) {
        // Game as large as the height allows on the left, the numbers beside it.
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0E0E16)).systemBarsPadding()) {
            val gameW = minOf(maxWidth * 0.6f, maxHeight * (16f / 9f))
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(gameW).fillMaxHeight()) {
                    game(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    demoBanner()
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        intervalInfo()
                        stepStrip()
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    bigNumbers()
                    gearsRow()
                    smallStats()
                    controls()
                }
            }
        }
    } else {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0E0E16)).systemBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            game(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            demoBanner()
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                intervalInfo()
                bigNumbers()
                gearsRow()
                stepStrip()
                smallStats()
                controls()
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("Finish the ride?") },
            text = { Text("You'll see the summary and can save or upload it there.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; engine.finish() }) { Text("Finish") } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep riding") } },
        )
    }
}

@Composable
private fun Metric(label: String, value: String, unit: String, color: Color, modifier: Modifier, big: Boolean = false) {
    Column(
        modifier.background(Color(0xFF1A1A28), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = Color(0xFFA9A9C2), fontSize = 12.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = color, fontSize = if (big) 40.sp else 24.sp, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) Text(" $unit", color = Color(0xFFA9A9C2), fontSize = 13.sp, modifier = Modifier.padding(bottom = if (big) 8.dp else 4.dp))
        }
    }
}

@Composable
private fun SmallStat(label: String, value: String) {
    Column {
        Text(label, color = Color(0xFFA9A9C2), fontSize = 11.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}
