package com.vibetraining.assistant.bike.ui

import com.vibetraining.assistant.road.BikeUnlocks
import com.vibetraining.assistant.road.GameLook
import com.vibetraining.assistant.road.RoadStore
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vibetraining.assistant.bike.BikeDevices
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
    remember { BikeDevices.init(context); CustomWorkouts.init(context); true }
    LaunchedEffect(Unit) { runCatching { CustomWorkouts.syncWithDrive(context) } }
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(Page.Setup) }
    var engine by remember { mutableStateOf<IndoorRideEngine?>(null) }
    var theme by remember { mutableStateOf("chicago") }
    var rider by remember { mutableStateOf(BikeRiders.DEFAULT) }
    var look by remember { mutableStateOf<GameLook?>(null) }
    var steps by remember { mutableStateOf(emptyList<GameStep>()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Workout?>(null) }
    var detailFtp by remember { mutableStateOf(200) }

    fun start(w: Workout, s: BikeSettings) {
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
        engine = IndoorRideEngine(
            workout = w,
            trainer = BikeDevices.trainer,
            riderMassKg = s.weightKg.toDouble(),
            ftp = s.ftp,
            mode = s.mode,
            heartRateManager = BikeDevices.heartRate,
        ).also { it.start(scope) }
        page = Page.Ride
    }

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
        )
        Page.ScanTrainer -> SensorScanScreen(
            "Smart trainer", "Looking for trainers (FTMS or power)…", BikeDevices.trainer,
        ) { page = Page.Setup }
        Page.ScanHr -> SensorScanScreen(
            "Heart-rate strap", "Looking for heart-rate straps…", BikeDevices.heartRate,
        ) { page = Page.Setup }
        Page.ScanClick -> {
            var lastShift by remember { mutableStateOf<GearShift?>(null) }
            LaunchedEffect(Unit) { BikeDevices.click.gearEvents.collect { lastShift = it } }
            SensorScanScreen(
                "Zwift Click",
                "Press a button on the Click to wake it. If yours is a pair, pick the + side: + is harder, B is easier.",
                BikeDevices.click,
                connectedNote = when (lastShift) {
                    GearShift.UP -> "It works: harder gear"
                    GearShift.DOWN -> "It works: easier gear"
                    null -> "Press a button on the Click to test it."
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
            BikeSummaryScreen(it) { it.discard(); engine = null; page = Page.Setup }
        } ?: run { page = Page.Setup }
    }
}
