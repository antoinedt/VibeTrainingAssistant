package com.vibetraining.assistant.ui.screens

import com.vibetraining.assistant.ui.components.rememberDriveAccess
import com.vibetraining.assistant.ui.viewmodel.ChicagoViewModel
import com.vibetraining.assistant.ui.viewmodel.UiEvent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.components.LakeChip
import com.vibetraining.assistant.ui.theme.ScreenTitle
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CHICAGO_LOG_FILE
import com.vibetraining.assistant.data.CHICAGO_PLAN_FILE
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoLog
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.Kind
import com.vibetraining.assistant.data.PlanWeek
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.data.StravaAuthBus
import com.vibetraining.assistant.data.StravaService
import com.vibetraining.assistant.data.chicagoAlerts
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_FMT = DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH)
private val SHORT_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

private fun pace(sec: Int?): String = sec?.let { "%d:%02d/km".format(it / 60, it % 60) } ?: ""
private fun km(v: Double): String = if (v >= 10) "%.0f".format(v) else "%.1f".format(v)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChicagoScreen(onBack: () -> Unit, viewModel: ChicagoViewModel = viewModel()) {
    val snackbar = remember { SnackbarHostState() }
    val drive = rememberDriveAccess(snackbar, "Google sign-in didn't finish. Your log stays on the phone until it does.")

    val log by viewModel.log.collectAsState()
    val plan by viewModel.plan.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val today = remember { LocalDate.now() }
    var weekN by remember { mutableIntStateOf(ChicagoPlan.weekOf(today).coerceIn(1, ChicagoPlan.bundled.size)) }
    var tab by remember { mutableIntStateOf(0) }
    var checkInFor by remember { mutableStateOf<CActivity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { e ->
            when (e) {
                is UiEvent.Message -> snackbar.showSnackbar(e.text)
                is UiEvent.Failure -> drive.handleFailure(e.error, e.what) { drive.ensureSignIn(e.retry) }
            }
        }
    }
    fun startSync() = drive.ensureSignIn { viewModel.sync() }
    fun loadFromDrive() = viewModel.loadFromDrive()
    fun ensureSignIn(then: () -> Unit) = drive.ensureSignIn(then)

    LaunchedEffect(Unit) { ensureSignIn { loadFromDrive() } }

    val week = plan.firstOrNull { it.n == weekN } ?: plan.first()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        ScreenTitle("Chicago 2027")
                        Text(
                            "${ChicagoPlan.daysToRace(today)} days to race day",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { ensureSignIn { loadFromDrive() } }, enabled = busy == null) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload from Drive")
                    }
                    TextButton(onClick = { startSync() }, enabled = busy == null) { Text("Sync") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(busy.orEmpty(), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
            }
            TabRow(selectedTabIndex = tab) {
                listOf("This week", "Plan", "Chart").forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }
            when (tab) {
                0 -> WeekTab(
                    week = week,
                    log = log,
                    canPrev = weekN > 1,
                    canNext = weekN < plan.size,
                    onPrev = { weekN-- },
                    onNext = { weekN++ },
                    onCheckIn = { checkInFor = it },
                    onSaveNote = { viewModel.saveNote(week.n, it) }
                )
                1 -> PlanTab(plan, log, currentWeek = ChicagoPlan.weekOf(today)) { weekN = it; tab = 0 }
                else -> ChartTab(plan, log, currentWeek = ChicagoPlan.weekOf(today))
            }
        }
    }

    checkInFor?.let { act ->
        val guess = log.kinds(ChicagoPlan.weekOf(act.date)).firstOrNull { it.first.id == act.id }?.second ?: Kind.EASY
        CheckInDialog(
            activity = act,
            existing = log.checkins[act.id],
            defaultType = guess,
            onDismiss = { checkInFor = null },
            onSave = { c ->
                checkInFor = null
                viewModel.saveCheckIn(c)
            }
        )
    }
}

// ───────────────────────── This week ─────────────────────────

@Composable
private fun WeekTab(
    week: PlanWeek,
    log: ChicagoLog,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCheckIn: (CActivity) -> Unit,
    onSaveNote: (String) -> Unit
) {
    val kinds = log.kinds(week.n)
    val runs = kinds.filter { it.first.isRun }
    val doneKm = runs.sumOf { it.first.km }
    val longest = runs.maxOfOrNull { it.first.km } ?: 0.0
    val bikes = kinds.count { it.first.isRide }
    val strength = kinds.count { it.second == Kind.STRENGTH }
    val hardDone = kinds.any { Kind.isHard(it.second) }
    val alerts = chicagoAlerts(log, week)
    var note by remember(week.n, log.notes[week.n]) { mutableStateOf(log.notes[week.n].orEmpty()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev, enabled = canPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Week ${week.n} · ${week.phase}${if (week.recovery) " · lighter week" else ""}",
                    fontWeight = FontWeight.SemiBold)
                Text("${week.start.format(SHORT_FMT)} – ${week.end.format(SHORT_FMT)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onNext, enabled = canNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week")
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(km(doneKm), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(" / ${km(week.km)} km", Modifier.padding(bottom = 6.dp))
                }
                val frac = if (week.km > 0) (doneKm / week.km).toFloat() else 0f
                LinearProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (frac > 1.1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat("Runs", "${runs.size} / ${week.runs}")
                    Stat("Long run", "${km(longest)} / ${km(week.longKm)} km")
                    Stat("Bike", "$bikes")
                    Stat("Strength", "$strength")
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hard session", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (hardDone) AssistChip(onClick = {}, label = { Text("Done this week") })
                }
                Text(week.hard)
                Text(
                    "Easy runs Mon, Wed and Sun, long run Fri. No runs Tue or Thu (office days).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (alerts.isNotEmpty()) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    alerts.forEach { Text("• $it", color = MaterialTheme.colorScheme.onErrorContainer) }
                }
            }
        }

        Text("Sessions", fontWeight = FontWeight.SemiBold)
        if (kinds.isEmpty()) {
            Text("Nothing logged yet this week. Tap Sync to pull from Strava.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        kinds.forEach { (a, kind) ->
            val ci = log.checkins[a.id]
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${a.date.format(DAY_FMT)} · ${Kind.label(kind)}", fontWeight = FontWeight.SemiBold)
                        val parts = listOfNotNull(
                            if (a.km > 0.05) "${"%.1f".format(a.km)} km" else null,
                            "${a.movingSec / 60} min",
                            pace(a.paceSec).takeIf { it.isNotEmpty() },
                            a.avgHr?.let { "${it.toInt()} bpm" }
                        )
                        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        Text(a.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (ci != null) {
                            val where = if (ci.pain > 0 && ci.where.isNotEmpty()) " (${ci.where.joinToString()})" else ""
                            Text("Effort ${ci.effort}/10 · pain ${ci.pain}/10$where" +
                                (if (ci.note.isNotBlank()) " · ${ci.note}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ci.pain > 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        }
                    }
                    TextButton(onClick = { onCheckIn(a) }) { Text(if (ci == null) "Check in" else "Edit") }
                }
            }
        }

        Text("Week note", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Sleep, stress, weather, how the week felt") },
            minLines = 2
        )
        SecondaryButton(
            "Save note",
            onClick = { onSaveNote(note.trim()) },
            enabled = note.trim() != log.notes[week.n].orEmpty()
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

// ───────────────────────── Plan ─────────────────────────

@Composable
private fun PlanTab(plan: List<PlanWeek>, log: ChicagoLog, currentWeek: Int, onOpen: (Int) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        var lastPhase = ""
        plan.forEach { w ->
            if (w.phase != lastPhase) {
                lastPhase = w.phase
                item(key = "phase-${w.n}") {
                    Text(w.phase, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item(key = "week-${w.n}") {
                val done = log.runKm(w.n)
                val isNow = w.n == currentWeek
                Card(
                    Modifier.fillMaxWidth().clickable { onOpen(w.n) },
                    colors = if (isNow) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    else CardDefaults.cardColors()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row {
                            Text("Week ${w.n} · ${w.start.format(SHORT_FMT)}", fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f))
                            Text(if (done > 0) "${km(done)} / ${km(w.km)} km" else "${km(w.km)} km")
                        }
                        Text("${w.runs} runs · long ${km(w.longKm)} km${if (w.recovery) " · lighter week" else ""}",
                            style = MaterialTheme.typography.bodySmall)
                        Text(w.hard, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ───────────────────────── Chart ─────────────────────────

@Composable
private fun ChartTab(plan: List<PlanWeek>, log: ChicagoLog, currentWeek: Int) {
    val planned = MaterialTheme.colorScheme.outlineVariant
    val doneColor = MaterialTheme.colorScheme.primary
    val over = MaterialTheme.colorScheme.error
    val nowColor = MaterialTheme.colorScheme.tertiary
    val maxKm = (plan.maxOfOrNull { it.km } ?: 50.0).coerceAtLeast(
        plan.maxOfOrNull { log.runKm(it.n) } ?: 0.0
    ) * 1.1
    val totalDone = plan.sumOf { log.runKm(it.n) }
    val totalPlanned = plan.filter { it.n < currentWeek }.sumOf { it.km }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Weekly km, planned vs done", fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.fillMaxWidth().height(240.dp)) {
            val n = plan.size.coerceAtLeast(1)
            val slot = size.width / n
            val barW = slot * 0.7f
            plan.forEachIndexed { i, w ->
                val x = i * slot + (slot - barW) / 2
                val ph = (w.km / maxKm * size.height).toFloat()
                drawRect(planned, topLeft = Offset(x, size.height - ph), size = Size(barW, ph))
                val done = log.runKm(w.n)
                if (done > 0) {
                    val dh = (done / maxKm * size.height).toFloat()
                    val inner = barW * 0.55f
                    drawRect(
                        if (done > w.km * 1.1) over else doneColor,
                        topLeft = Offset(x + (barW - inner) / 2, size.height - dh),
                        size = Size(inner, dh)
                    )
                }
                if (w.n == currentWeek) {
                    drawRect(nowColor, topLeft = Offset(x, size.height + 4f), size = Size(barW, 6f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(planned, "Planned")
            Legend(doneColor, "Done")
            Legend(over, "Over by 10%+")
        }
        Text("Done so far: ${km(totalDone)} km, against ${km(totalPlanned)} km planned before this week.")
        Text(
            "Weeks run left to right from Dec 14 to May 30. Lighter weeks are 3, 8, 12, 16, 20 and 24.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.dp)) { drawRect(color) }
        Text(" $label", style = MaterialTheme.typography.bodySmall)
    }
}

// ───────────────────────── Check-in ─────────────────────────

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CheckInDialog(
    activity: CActivity,
    existing: CheckIn?,
    defaultType: String,
    onDismiss: () -> Unit,
    onSave: (CheckIn) -> Unit
) {
    var type by remember { mutableStateOf(existing?.type?.takeIf { it.isNotBlank() } ?: defaultType) }
    var effort by remember { mutableFloatStateOf((existing?.effort ?: 4).toFloat()) }
    var pain by remember { mutableFloatStateOf((existing?.pain ?: 0).toFloat()) }
    var where by remember { mutableStateOf(existing?.where?.toSet() ?: emptySet()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${activity.date.format(DAY_FMT)} · ${"%.1f".format(activity.km)} km") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Session", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kind.choices.forEach { k ->
                        LakeChip(Kind.label(k), selected = type == k, onClick = { type = k })
                    }
                }
                Text("Effort ${effort.toInt()}/10", style = MaterialTheme.typography.labelLarge)
                Slider(value = effort, onValueChange = { effort = it }, valueRange = 1f..10f, steps = 8)
                Text("Pain ${pain.toInt()}/10", style = MaterialTheme.typography.labelLarge)
                Slider(value = pain, onValueChange = { pain = it }, valueRange = 0f..10f, steps = 9)
                if (pain >= 1f) {
                    Text("Where", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Hip", "Calf", "Knee", "Foot", "Back", "Other").forEach { spot ->
                            LakeChip(
                                spot,
                                selected = spot in where,
                                onClick = { where = if (spot in where) where - spot else where + spot }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    CheckIn(
                        id = activity.id,
                        date = activity.date.toString(),
                        type = type,
                        effort = effort.toInt(),
                        pain = pain.toInt(),
                        where = if (pain >= 1f) where.toList() else emptyList(),
                        note = note.trim(),
                        savedAt = Instant.now().toString()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
