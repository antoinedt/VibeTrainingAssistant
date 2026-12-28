package com.vibetraining.assistant.bike.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.PlayArrow
import com.vibetraining.assistant.ui.components.LakeChip
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.ScreenTitle
import com.vibetraining.assistant.ui.theme.SectionLabel
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import com.vibetraining.assistant.bike.data.CustomWorkouts
import com.vibetraining.assistant.bike.data.BikeChasers
import com.vibetraining.assistant.road.AssetImage
import com.vibetraining.assistant.road.BikeUnlocks
import com.vibetraining.assistant.road.RoadStore
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.bike.BikeDevices
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.data.BikeSettings
import com.vibetraining.assistant.bike.data.BikeSettingsStore
import com.vibetraining.assistant.bike.data.BikeThemes
import com.vibetraining.assistant.bike.data.BikeRiders
import com.vibetraining.assistant.bike.garmin.GarminImportScreen
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibetraining.assistant.bike.session.ChicagoBikeSessions
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.bike.session.Workout
import com.vibetraining.assistant.bike.session.WorkoutLibrary
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import kotlinx.coroutines.launch
import com.vibetraining.assistant.bike.BikeRole
import com.vibetraining.assistant.bike.data.RideStore
import com.vibetraining.assistant.bike.session.RideSnapshot
import com.vibetraining.assistant.data.WeightStore
import com.vibetraining.assistant.ui.components.LakeCard
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Delete
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BikeSetupScreen(
    onBack: () -> Unit,
    onScanTrainer: () -> Unit,
    onScanHr: () -> Unit,
    onScanClick: () -> Unit,
    selectedId: String?,
    onSelect: (Workout) -> Unit,
    onOpen: (Workout, Int) -> Unit,
    onStart: (Workout, BikeSettings) -> Unit,
    onReopenRide: (RideSnapshot, finish: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { BikeSettingsStore(context) }
    val settings by store.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val trainerState by BikeDevices.trainer.connectionState.collectAsState()
    val trainerName by BikeDevices.trainer.connectedDeviceName.collectAsState()
    val hrState by BikeDevices.heartRate.connectionState.collectAsState()
    val hr by BikeDevices.heartRate.heartRate.collectAsState()
    val clickState by BikeDevices.click.connectionState.collectAsState()
    val saved by BikeDevices.saved.collectAsState()
    val openRides by RideStore.rides.collectAsState()
    var throwAway by remember { mutableStateOf<RideSnapshot?>(null) }
    var showGarmin by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    val road by RoadStore.state.collectAsState()
    val unlocked = road.unlocked
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { RoadStore.refresh(context) } }

    val today = remember { LocalDate.now() }
    remember { com.vibetraining.assistant.data.ChicagoPlanSync.init(context); true }
    val overrides by ChicagoPlanOverrides.state.collectAsState()
    val chicagoPlan by com.vibetraining.assistant.data.ChicagoPlan.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.vibetraining.assistant.data.ChicagoPlanSync.refresh(com.vibetraining.assistant.data.DriveService(context), 30_000)
    }
    // Only the next session the plan has for the bike; the rest live in the dropdown below.
    val next = remember(overrides, chicagoPlan, today) { ChicagoBikeSessions.nextPlanned(today, overrides, chicagoPlan) }
    val planSessions = listOfNotNull(next?.second)
    val custom by CustomWorkouts.all.collectAsState()
    val others = custom + WorkoutLibrary.all
    var otherId by remember { mutableStateOf<String?>(null) }
    val other = others.firstOrNull { it.id == (otherId ?: selectedId) } ?: others.first()
    val selected = (planSessions + others).firstOrNull { it.id == selectedId }
        ?: planSessions.firstOrNull() ?: WorkoutLibrary.all.first()
    val openDetail = { w: Workout -> onOpen(w, settings?.ftp ?: 200) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle("Indoor bike") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        bottomBar = {
            val s = settings
            val w: Workout? = selected
            PrimaryButton(
                if (w == null) "Pick a workout" else "Start · ${w.totalSeconds / 60} min",
                onClick = { if (s != null && w != null) onStart(w, s) },
                enabled = s != null && w != null,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                icon = Icons.Rounded.PlayArrow,
                tall = true,
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(openRides, key = { "ride-${it.startMillis}" }) { r ->
                OpenRideCard(r, onCarryOn = { onReopenRide(r, false) }, onSave = { onReopenRide(r, true) }, onThrowAway = { throwAway = r })
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Devices", fontWeight = FontWeight.SemiBold)
                        fun status(role: BikeRole, st: TrainerConnectionState, connected: String, none: String): String {
                            val known = saved[role]?.name
                            return when {
                                st == TrainerConnectionState.Connected -> connected
                                known == null -> none
                                !BikeDevices.sensor(role).bluetoothOn -> "$known · Bluetooth is off"
                                st == TrainerConnectionState.Connecting && role == BikeRole.CLICK -> "$known · asleep, press a button on it"
                                st == TrainerConnectionState.Connecting -> "Looking for $known…"
                                else -> "$known · not connected"
                            }
                        }
                        DeviceRow(
                            "Trainer", status(BikeRole.TRAINER, trainerState, trainerName ?: "Connected", "None yet (demo ride)"),
                            known = saved[BikeRole.TRAINER] != null, onScanTrainer,
                        )
                        DeviceRow(
                            "Heart rate", status(BikeRole.HEART_RATE, hrState, if (hr > 0) "$hr bpm" else "Connected", "None yet"),
                            known = saved[BikeRole.HEART_RATE] != null, onScanHr,
                        )
                        DeviceRow(
                            "Zwift Click", status(BikeRole.CLICK, clickState, "Connected", "None yet"),
                            known = saved[BikeRole.CLICK] != null, onScanClick,
                        )
                    }
                }
            }
            item {
                val s = settings
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Rider", fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (s == null) "…" else "${kgText(s.weightKg.toDouble())} kg · FTP ${s.ftp} W",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { showProfile = true }) { Text("Edit") }
                        }
                        Text("Resistance", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LakeChip("Gears", s?.mode == ResistanceMode.GEARS, { scope.launch { store.saveMode(ResistanceMode.GEARS) } })
                            LakeChip("ERG", s?.mode == ResistanceMode.ERG, { scope.launch { store.saveMode(ResistanceMode.ERG) } })
                        }
                        Text(
                            if (s?.mode == ResistanceMode.ERG) "The trainer sets the watts for each interval."
                            else "You hold the watts by shifting. Drop under target on a hard interval and the chaser closes in.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val themeKey = s?.theme ?: "chicago"
                        val look = s?.let { BikeUnlocks.look(it, unlocked) }
                        val riderKey = look?.rider ?: BikeRiders.DEFAULT
                        Text("Game look", fontWeight = FontWeight.SemiBold)
                        PickerDropdown(
                            options = BikeThemes.all,
                            selectedKey = themeKey,
                            onPick = { key -> scope.launch { store.saveTheme(key) } },
                        )
                        Text("Rider", fontWeight = FontWeight.SemiBold)
                        PickerDropdown(
                            options = BikeUnlocks.riders(unlocked),
                            selectedKey = riderKey,
                            onPick = { key -> scope.launch { store.saveRider(key) } },
                        )
                        val earnedChasers = BikeUnlocks.chasers(unlocked)
                        if (earnedChasers.isNotEmpty()) {
                            val everywhere = BikeUnlocks.chaseAll(unlocked)
                            Text(if (everywhere) "Chaser" else "Neon city chaser", fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.weight(1f)) {
                                    PickerDropdown(
                                        options = listOf(BikeChasers.AUTO to (if (everywhere) "Each look's own" else "Golden lucky cat")) + earnedChasers,
                                        selectedKey = look?.chaser ?: BikeChasers.AUTO,
                                        onPick = { key -> scope.launch { store.saveChaser(key) } },
                                    )
                                }
                                AssetImage("game/chasers/${look?.chaser ?: "neko_gold"}.png", 48.dp)
                            }
                            if (everywhere && look?.chaser != null) Text(
                                "${BikeChasers.label(look.chaser)} chases you in every look.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (BikeUnlocks.goldCoach(unlocked)) {
                            Text("Coach", fontWeight = FontWeight.SemiBold)
                            PickerDropdown(
                                options = listOf("sarge" to "Sarge", "sarge_gold" to "Golden Sarge"),
                                selectedKey = look?.coach ?: "sarge",
                                onPick = { key -> scope.launch { store.saveCoach(key) } },
                            )
                        }
                        ScenePreview(theme = themeKey, rider = riderKey, modifier = Modifier.fillMaxWidth().aspectRatio(256f / 136f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Garmin Connect", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Send each ride from the Ride done screen",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { showGarmin = true }) { Text("Sign in") }
                        }
                    }
                }
            }
            next?.let { (date, w) ->
                item { SectionLabel("Next planned session") }
                item {
                    val badge = when (date) {
                        today -> "Today"
                        today.plusDays(1) -> "Tomorrow"
                        else -> null
                    }
                    WorkoutRow(w, badge, selected.id == w.id, { onSelect(w) }, { openDetail(w) })
                }
            }
            item { SectionLabel("Other workouts") }
            item {
                PickerDropdown(
                    options = others.map { it.id to (if (CustomWorkouts.isCustom(it)) "Mine · " else "") + it.name },
                    selectedKey = other.id,
                    onPick = { key -> otherId = key; others.firstOrNull { it.id == key }?.let(onSelect) },
                )
            }
            item { WorkoutRow(other, null, selected.id == other.id, { onSelect(other) }, { openDetail(other) }) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Select", onClick = { onSelect(other) }, enabled = selected.id != other.id)
                    SecondaryButton(if (CustomWorkouts.isCustom(other)) "Edit" else "Edit / Save as", onClick = { openDetail(other) })
                }
            }
            item {
                Text(
                    "Long press a session to see its blocks, change them and save your own version.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }

    if (showProfile) settings?.let { s ->
        var weight by remember { mutableStateOf(kgText(s.weightKg.toDouble())) }
        var ftp by remember { mutableStateOf(s.ftp.toString()) }
        AlertDialog(
            onDismissRequest = { showProfile = false },
            title = { Text("Rider") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(weight, { weight = it }, label = { Text("Weight (kg)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(ftp, { ftp = it }, label = { Text("FTP (W)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Text(
                        "The weight is the one in the Calendar; a change here is saved there for today. " +
                            "Workout targets are set as a share of FTP.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val wv = WeightStore.parseKg(weight)
                    val fv = ftp.toIntOrNull()
                    if (wv != null && fv != null) {
                        scope.launch { store.saveFtp(fv) }
                        if (kgText(wv) != kgText(s.weightKg.toDouble())) WeightStore.set(context, LocalDate.now(), wv)
                        showProfile = false
                    }
                    else Toast.makeText(context, "Enter numbers for weight and FTP", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showProfile = false }) { Text("Cancel") } },
        )
    }
    throwAway?.let { r ->
        AlertDialog(
            onDismissRequest = { throwAway = null },
            title = { Text(if (r.logged) "Leave Strava out?" else "Throw this ride away?") },
            text = {
                Text(
                    if (r.logged) "The ride stays in your training log. It just won't be sent to Strava from here."
                    else "${rideWhen(r)}, ${r.elapsedMs / 60_000} min. This can't be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = { RideStore.remove(r.startMillis); throwAway = null }) {
                    Text(if (r.logged) "Leave it out" else "Throw away", color = Lake.Red)
                }
            },
            dismissButton = { TextButton(onClick = { throwAway = null }) { Text("Keep it") } },
        )
    }
    if (showGarmin) {
        Dialog(onDismissRequest = { showGarmin = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            GarminImportScreen(rideFile = null, onClose = { showGarmin = false })
        }
    }
}

private fun kgText(kg: Double) = "%.1f".format(Locale.ENGLISH, kg)

private fun rideWhen(r: RideSnapshot): String = Instant.ofEpochMilli(r.startMillis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("EEE MMM d, HH:mm", Locale.ENGLISH))

/** A ride that still needs something: carrying on, saving, or another try at Strava. */
@Composable
private fun OpenRideCard(r: RideSnapshot, onCarryOn: () -> Unit, onSave: () -> Unit, onThrowAway: () -> Unit) {
    LakeCard(highlighted = true) {
        Text(
            when {
                r.logged -> "Not on Strava yet"
                r.finished -> "Ride not saved yet"
                else -> "Unfinished ride"
            },
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "${r.workoutName}\n${rideWhen(r)} · ${r.elapsedMs / 60_000} min · ${"%.1f".format(Locale.ENGLISH, r.distance / 1000)} km",
            style = MaterialTheme.typography.bodyMedium, color = Lake.Text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!r.finished) PrimaryButton("Carry on", onClick = onCarryOn)
            if (r.finished) PrimaryButton(if (r.logged) "Try again" else "Save it", onClick = onSave)
            else SecondaryButton("End and save", onClick = onSave)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onThrowAway) { Icon(Icons.Rounded.Delete, if (r.logged) "Leave Strava out" else "Throw away") }
        }
    }
}

@Composable
private fun DeviceRow(label: String, status: String, known: Boolean, onConnect: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SecondaryButton(if (known) "Change" else "Pair", onClick = onConnect)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerDropdown(options: List<Pair<String, String>>, selectedKey: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == selectedKey }?.second ?: options.first().second
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (key, text) ->
                DropdownMenuItem(
                    text = { Text(text, fontWeight = if (key == selectedKey) FontWeight.SemiBold else null) },
                    onClick = { open = false; onPick(key) },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

/** A still frame of the chosen look with the chosen rider and chaser, drawn from the real game ahead of time. */
@Composable
private fun ScenePreview(theme: String, rider: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bmp: ImageBitmap? = remember(theme, rider) {
        runCatching {
            context.assets.open("game/preview/${theme}_${rider}.png").use { BitmapFactory.decodeStream(it).asImageBitmap() }
        }.getOrNull()
    }
    if (bmp != null) Image(
        bitmap = bmp,
        contentDescription = "Preview of the game look with your rider",
        filterQuality = FilterQuality.None,
        contentScale = ContentScale.FillBounds,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkoutRow(w: Workout, badge: String?, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) Lake.RedDeep else Lake.Surface),
        border = BorderStroke(1.dp, if (selected) Lake.Red.copy(alpha = 0.6f) else Lake.Border),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (badge != null) Text(badge, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.Bottom) {
                w.steps.forEach { st ->
                    val h = 0.3f + (st.ftpFraction.toFloat() - 0.4f).coerceIn(0f, 1f) * 0.7f
                    Box(Modifier.weight(st.seconds.toFloat()).height((18 * h).dp).background(zoneColor(st.ftpFraction)))
                }
            }
            Text(
                "${w.totalSeconds / 60} min · ${"●".repeat(w.difficulty)}${"○".repeat((5 - w.difficulty).coerceAtLeast(0))}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

