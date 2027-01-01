package com.vibetraining.assistant.bike.ui

import com.vibetraining.assistant.road.BikeUnlocks
import com.vibetraining.assistant.road.GameLook
import com.vibetraining.assistant.road.RoadStore
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vibetraining.assistant.bike.ActiveRide
import com.vibetraining.assistant.bike.BikeDevices
import com.vibetraining.assistant.bike.BikeRole
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.data.BikeSettingsStore
import com.vibetraining.assistant.bike.data.RideStore
import com.vibetraining.assistant.bike.session.RideSnapshot
import com.vibetraining.assistant.bike.session.RideStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.vibetraining.assistant.bike.ble.ClickProtocol
import com.vibetraining.assistant.bike.ble.GearShift
import com.vibetraining.assistant.bike.data.BikeRiders
import com.vibetraining.assistant.bike.data.BikeSettings
import androidx.compose.runtime.LaunchedEffect
import com.vibetraining.assistant.bike.data.CustomWorkouts
import com.vibetraining.assistant.bike.session.BlockKind
import com.vibetraining.assistant.bike.session.IndoorRideEngine
import com.vibetraining.assistant.bike.session.Workout

private enum class Page { Setup, ScanTrainer, ScanHr, ScanClick, Detail, Ride, Summary }

/** The indoor bike section: setup, pairing, the ride with its game, and the summary. */
@Composable
fun BikeSection(onBack: () -> Unit) {
    val context = LocalContext.current
    remember { BikeDevices.init(context); CustomWorkouts.init(context); RideStore.init(context); true }
    LaunchedEffect(Unit) { runCatching { CustomWorkouts.syncWithDrive(context) } }
    val scope = rememberCoroutineScope()
    val engine by ActiveRide.engine.collectAsState()
    var page by remember { mutableStateOf(Page.Setup) }
    /** Start was pressed while the remembered trainer isn't connected: what to start once he chose. */
    var askTrainer by remember { mutableStateOf<Pair<Workout, BikeSettings>?>(null) }
    var theme by remember { mutableStateOf("chicago") }
    var rider by remember { mutableStateOf(BikeRiders.DEFAULT) }
    var look by remember { mutableStateOf<GameLook?>(null) }
    var steps by remember { mutableStateOf(emptyList<GameStep>()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Workout?>(null) }
    var detailFtp by remember { mutableStateOf(200) }

    /** Dresses the game for [ride] and shows it, or its summary when it was already ended. */
    fun show(ride: IndoorRideEngine, s: BikeSettings) {
        val w = ride.workout
        val kinds = IndoorRideEngine.classify(w)
        steps = w.steps.mapIndexed { i, st ->
            GameStep(
                when (kinds[i]) {
                    BlockKind.WARMUP -> "warm"; BlockKind.HARD -> "hard"
                    BlockKind.EASY -> "easy"; BlockKind.COOLDOWN -> "cool"
                },
                st.seconds,
            )
        }
        val l = BikeUnlocks.look(s, RoadStore.state.value.unlocked)
        look = l
        theme = l.theme
        rider = l.rider
        page = if (ride.state.value.status == RideStatus.Finished) Page.Summary else Page.Ride
    }

    fun begin(w: Workout, s: BikeSettings, demo: Boolean) {
        val ride = IndoorRideEngine(
            workout = w,
            trainer = BikeDevices.trainer,
            riderMassKg = s.weightKg.toDouble(),
            ftp = s.ftp,
            mode = s.mode,
            heartRate = BikeDevices.heartRate.heartRate,
            demo = demo,
        )
        ActiveRide.begin(ride)
        show(ride, s)
    }

    fun start(w: Workout, s: BikeSettings) {
        val connected = BikeDevices.trainer.connectionState.value == TrainerConnectionState.Connected
        if (!connected && BikeDevices.saved.value[BikeRole.TRAINER] != null) askTrainer = w to s
        else begin(w, s, demo = !connected)
    }

    fun reopen(r: RideSnapshot, finish: Boolean) {
        scope.launch {
            val ride = IndoorRideEngine.from(
                if (finish) r.copy(finished = true) else r, BikeDevices.trainer, BikeDevices.heartRate.heartRate,
            )
            if (finish && !r.finished) RideStore.update(r.startMillis) { it.copy(finished = true) }
            ActiveRide.begin(ride)
            show(ride, BikeSettingsStore(context).settings.first())
        }
    }

    // A ride that was going when the screen was rebuilt: back to it.
    LaunchedEffect(Unit) {
        ActiveRide.engine.value?.let { show(it, BikeSettingsStore(context).settings.first()) }
    }
    DisposableEffect(Unit) {
        BikeDevices.open()
        onDispose { if (ActiveRide.engine.value == null) BikeDevices.close() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { ActiveRide.saveNow() }

    BackHandler(enabled = page == Page.ScanTrainer || page == Page.ScanHr || page == Page.ScanClick) { page = Page.Setup }

    when (page) {
        Page.Setup -> BikeSetupScreen(
            onBack = onBack,
            onScanTrainer = { page = Page.ScanTrainer },
            onScanHr = { page = Page.ScanHr },
            onScanClick = { page = Page.ScanClick },
            selectedId = selectedId,
            onSelect = { selectedId = it.id },
            onOpen = { w, ftp -> detail = w; detailFtp = ftp; page = Page.Detail },
            onStart = ::start,
            onReopenRide = ::reopen,
        )
        Page.ScanTrainer -> SensorScanScreen(
            "Smart trainer", "Looking for trainers (FTMS or power)…", BikeRole.TRAINER,
        ) { page = Page.Setup }
        Page.ScanHr -> SensorScanScreen(
            "Heart-rate strap", "Looking for heart-rate straps…", BikeRole.HEART_RATE,
        ) { page = Page.Setup }
        Page.ScanClick -> {
            var lastShift by remember { mutableStateOf<GearShift?>(null) }
            val stats by BikeDevices.click.stats.collectAsState()
            LaunchedEffect(Unit) { BikeDevices.click.gearEvents.collect { lastShift = it } }
            SensorScanScreen(
                "Zwift Click",
                "Press a button on the Click to wake it. If yours is a pair, pick the + side: + is harder, B is easier.",
                BikeRole.CLICK,
                connectedNote = when (lastShift) {
                    GearShift.UP -> "It works: harder gear"
                    GearShift.DOWN -> "It works: easier gear"
                    null ->
                        if (stats.pod == ClickProtocol.POD_V2_MINUS) "This is the − side, which is locked to Zwift. Scan again and pick the + side."
                        else "Press a button on the Click to test it. If nothing happens, see Settings, Zwift Click."
                },
            ) { page = Page.Setup }
        }
        Page.Detail -> detail?.let { w ->
            WorkoutDetailScreen(
                workout = w,
                ftp = detailFtp,
                onClose = { detail = null; page = Page.Setup },
                onSaved = { saved -> selectedId = saved.id; detail = null; page = Page.Setup },
            )
        } ?: run { page = Page.Setup }
        Page.Ride -> engine?.let { BikeRideScreen(it, theme, rider, steps, look?.chaser, look?.coach ?: "sarge", look?.chaseAll == true) { page = Page.Summary } } ?: run { page = Page.Setup }
        Page.Summary -> engine?.let {
            BikeSummaryScreen(it) { ActiveRide.end(); page = Page.Setup }
        } ?: run { page = Page.Setup }
    }

    askTrainer?.let { (w, s) ->
        val name = BikeDevices.saved.value[BikeRole.TRAINER]?.name ?: "Your trainer"
        AlertDialog(
            onDismissRequest = { askTrainer = null },
            title = { Text("$name isn't connected") },
            text = { Text("Turn the pedals to wake it up. If you start now, 0 W is recorded until it joins.") },
            confirmButton = { TextButton(onClick = { askTrainer = null; begin(w, s, demo = false) }) { Text("Start anyway") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { askTrainer = null; begin(w, s, demo = true) }) { Text("Demo ride") }
                    TextButton(onClick = { askTrainer = null }) { Text("Wait") }
                }
            },
        )
    }
}
