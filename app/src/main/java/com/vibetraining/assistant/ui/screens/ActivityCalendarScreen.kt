package com.vibetraining.assistant.ui.screens

import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.GymLink
import com.vibetraining.assistant.data.PainArea
import com.vibetraining.assistant.data.painHistory
import com.vibetraining.assistant.ui.components.ScoreBars
import com.vibetraining.assistant.ui.components.painLine
import com.vibetraining.assistant.ui.components.rememberDriveAccess
import com.vibetraining.assistant.ui.viewmodel.CalendarViewModel
import com.vibetraining.assistant.ui.viewmodel.UiEvent
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.components.LakeCard
import com.vibetraining.assistant.data.WeightStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.LakeNumber
import com.vibetraining.assistant.ui.theme.SectionLabel
import com.vibetraining.assistant.ui.theme.ScreenTitle
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.ChicagoLogStore
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.DriveService
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.delay
import com.vibetraining.assistant.data.PlannedItem
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.data.StravaAuthBus
import com.vibetraining.assistant.data.StravaService
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.ui.GymViewModel
import com.vibetraining.assistant.gym.ui.screens.GymSessionViewer
import com.vibetraining.assistant.gym.ui.theme.IronPulseTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * App-wide calendar (Home's first option). Shows, day by day:
 *  - what was done: every Strava activity (all sports) and every gym session from VibeGym's folder;
 *  - what the current plan (Chicago 2027) has for that day, Tuesday indoor bike sessions included.
 *
 * Strava activities come from the app's one shared list ([ActivityStore]), which Chicago's sync
 * fills too. Activities already in the Chicago log (also on the phone) are shown as well.
 */

private val RUN_COLOR = Lake.Run
private val RIDE_COLOR = Lake.Ride
private val GYM_COLOR = Lake.Gym
private val OTHER_COLOR = Lake.Other

private fun colorFor(a: CActivity): Color = when {
    a.isRun -> RUN_COLOR
    a.isRide -> RIDE_COLOR
    a.isStrength -> GYM_COLOR
    else -> OTHER_COLOR
}

private fun plannedColor(p: PlannedItem): Color = when (p.kind) {
    PlannedItem.BIKE -> RIDE_COLOR
    PlannedItem.GYM -> GYM_COLOR
    else -> RUN_COLOR
}

private fun hms(sec: Int): String {
    val h = sec / 3600; val m = (sec % 3600) / 60
    return if (h > 0) "${h}h%02d".format(m) else "${m} min"
}

private fun activityLine(a: CActivity): String = buildList {
    if (a.km >= 0.1) add("%.1f km".format(a.km))
    if (a.movingSec > 0) add(hms(a.movingSec))
    a.paceSec?.let { add("%d:%02d/km".format(it / 60, it % 60)) }
    a.avgHr?.let { add("${Math.round(it)} bpm") }
}.joinToString(" · ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityCalendarScreen(onBack: () -> Unit, viewModel: CalendarViewModel = viewModel()) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val snackbar = remember { SnackbarHostState() }
    val drive = rememberDriveAccess(snackbar, "Google sign-in didn't finish, so the plan request wasn't saved.")

    // Same activity-scoped ViewModel as the Gym section, so the sessions are the gym's own.
    val gymViewModel: GymViewModel = viewModel(viewModelStoreOwner = activity)
    val gymSessions by gymViewModel.completedSessions.collectAsState()
    val gymStatus by gymViewModel.statusMessage.collectAsState()

    val stravaActs by viewModel.activities.collectAsState()
    val chicagoLog by ChicagoLogStore.log.collectAsState()
    // Everything that can count for the plan, each session once: a gym session that is also on Strava is one.
    val matchable = remember(stravaActs, chicagoLog, gymSessions) {
        GymLink.all(stravaActs.values, chicagoLog, gymSessions).associateBy { it.id }
    }
    val gymCopies = remember(stravaActs, gymSessions) { GymLink.stravaCopies(gymSessions, stravaActs.values) }
    val allActs = remember(stravaActs, chicagoLog, matchable) { chicagoLog.activities + stravaActs + matchable }
    // Gym sessions have their own rows and dots, so they and their Strava copies are left out here.
    val actsByDate = remember(allActs, gymCopies) {
        allActs.values.filter { !GymLink.isGym(it.id) && it.id !in gymCopies }.groupBy { it.date }
    }
    val gymByDate = remember(gymSessions) {
        gymSessions.groupBy { runCatching { LocalDate.parse(it.date) }.getOrNull() }
    }

    val today = remember { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val ym = YearMonth.parse(month)
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    val selDate = LocalDate.parse(selected)
    val busy by viewModel.busy.collectAsState()
    val weights by viewModel.weights.collectAsState()
    var editingWeight by remember { mutableStateOf<LocalDate?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var viewingGym by remember { mutableStateOf<CompletedSession?>(null) }
    var pendingExport by remember { mutableStateOf<CompletedSession?>(null) }

    // Chicago plan: Claude's day-by-day changes and the Plan requests sent from here.
    val overrides by ChicagoPlanOverrides.state.collectAsState()
    val chicagoPlan by ChicagoPlan.state.collectAsState()
    val requests by viewModel.requests.collectAsState()
    val planning by viewModel.planning.collectAsState()
    var showPlan by remember { mutableStateOf(false) }

    // Matching synced activities to planned sessions, with his comment on each.
    val checkins by viewModel.checkins.collectAsState()
    val matching by viewModel.matching.collectAsState()
    var matchTotal by remember { mutableIntStateOf(0) }
    LaunchedEffect(matching.isEmpty()) { if (matching.isNotEmpty()) matchTotal = matching.size }
    val waiting = remember(matchable, checkins, chicagoPlan) {
        ActivityMatch.pending(matchable.values, checkins, chicagoPlan, today)
    }
    // Planned session key -> the activities that count for it.
    val doneFor = remember(checkins, allActs) {
        checkins.values.mapNotNull { c -> c.plan?.let { "${it.date}#${it.slot}" to c.id } }
            .groupBy({ it.first }, { allActs[it.second] }).mapValues { (_, l) -> l.filterNotNull() }
    }

    LaunchedEffect(Unit) {
        viewModel.loadPlan()
        viewModel.events.collect { e ->
            when (e) {
                is UiEvent.Message -> snackbar.showSnackbar(e.text)
                is UiEvent.Failure -> drive.handleFailure(e.error, e.what) { drive.ensureSignIn(e.retry) }
            }
        }
    }

    fun submitPlan(monday: LocalDate, directives: String) {
        showPlan = false
        drive.ensureSignIn { viewModel.submitPlan(monday, directives) }
    }

    LaunchedEffect(gymStatus) {
        gymStatus?.let { snackbar.showSnackbar(it); gymViewModel.clearStatusMessage() }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val s = pendingExport
        pendingExport = null
        if (uri != null && s != null) gymViewModel.exportSessionToUri(s, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) gymViewModel.importSessionFromUri(uri)
    }

    fun startSync() = viewModel.sync()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { ScreenTitle("Calendar") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showPlan = true }, enabled = planning == null) { Text("Plan") }
                    IconButton(onClick = { startSync() }, enabled = busy == null) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync with Strava")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Import a gym session (JSON)") },
                                onClick = {
                                    menuOpen = false
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sync gym sessions with Drive") },
                                onClick = { menuOpen = false; gymViewModel.syncWithDrive() }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            planning?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            busy?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (waiting.isNotEmpty() && matching.isEmpty() && busy == null) {
                LakeCard(highlighted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${waiting.size} activit${if (waiting.size == 1) "y waits" else "ies wait"} for a planned session and a comment.",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.width(8.dp))
                        SecondaryButton("Match", onClick = { viewModel.startMatching() })
                    }
                }
            }
            if (stravaActs.isEmpty() && busy == null) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Sync with Strava to fill the calendar with all your activities since ${ActivityStore.SYNC_FROM.year}.",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = { startSync() }) { Text("Sync") }
                    }
                }
            }

            // Month header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = ym.minusMonths(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    (ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.year).uppercase(),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = { month = ym.plusMonths(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
                TextButton(onClick = { month = YearMonth.from(today).toString(); selected = today.toString() }) {
                    Text("Today")
                }
            }

            MonthGrid(
                ym = ym,
                today = today,
                selected = selDate,
                done = { d -> actsByDate[d].orEmpty().map(::colorFor) + gymByDate[d].orEmpty().map { GYM_COLOR } },
                planned = { d -> ChicagoPlanOverrides.dayPlan(d, overrides, chicagoPlan).map(::plannedColor) },
                onSelect = { selected = it.toString() }
            )
            Legend()
            MonthSummary(ym, actsByDate, gymByDate)

            // Selected day
            Text(
                selDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)).uppercase(),
                style = MaterialTheme.typography.titleLarge
            )
            WeightCard(
                date = selDate,
                today = today,
                weights = weights,
                onEdit = { editingWeight = selDate }
            )
            val plan = ChicagoPlanOverrides.dayPlan(selDate, overrides, chicagoPlan)
            val selMonday = selDate.with(DayOfWeek.MONDAY)
            overrides.weekNotes[selMonday]?.takeIf { it.isNotBlank() }?.let { note ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        SectionLabel("Claude's plan for this week")
                        Text(note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            requests[selMonday]?.takeIf { selMonday !in overrides.handled }?.let { d ->
                Text(
                    "Plan requested for this week, waiting for Claude." + if (d.isNotBlank()) " Your notes: $d" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            val dayActs = actsByDate[selDate].orEmpty().sortedBy { it.start }
            val dayGym = gymByDate[selDate].orEmpty().sortedBy { it.startedAt }
            if (plan.isNotEmpty()) {
                SectionLabel("Planned" + ChicagoPlan.weekOf(selDate, chicagoPlan).let { if (it >= 1) " · Chicago 2027 week $it" else "" } +
                    if (ChicagoPlanOverrides.isOverridden(selDate, overrides)) " · planned by Claude" else "")
                plan.forEachIndexed { i, p ->
                    val by = doneFor["$selDate#$i"].orEmpty()
                    val doneText = by.joinToString(", ") { d ->
                        "done" + if (d.date != selDate) " on " + d.date.format(DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH)) else ""
                    }
                    ItemRow(
                        plannedColor(p), outlined = by.isEmpty(), title = p.title,
                        detail = listOf(p.detail, doneText).filter { it.isNotBlank() }.joinToString(" · ")
                    )
                }
            }
            SectionLabel("Done")
            if (dayActs.isEmpty() && dayGym.isEmpty()) {
                Text(
                    if (selDate.isAfter(today)) "Nothing yet." else "No activity recorded.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            dayActs.forEach { a ->
                val onStrava = a.id > 0
                val c = checkins[a.id]
                val canMatch = a.id in matchable && !a.date.isBefore(chicagoPlan.start)
                ItemRow(
                    colorFor(a), outlined = false, title = a.name.ifBlank { a.sport },
                    detail = "${a.sport} · ${activityLine(a)}" + if (onStrava) " · tap to open in Strava" else "",
                    onClick = if (onStrava) ({ openInStrava(context, a.id) }) else null,
                    extra = if (canMatch) matchLine(c) else null,
                    actionLabel = if (!canMatch) null else if (c?.answered == true) "Edit" else "Match",
                    onAction = { viewModel.startMatching(listOf(a)) }
                )
            }
            dayGym.forEach { g ->
                // When its Strava copy was matched before gym sessions could be, that answer is the one shown.
                val copy = gymCopies.entries.firstOrNull { it.value.id == g.id }?.key
                val a = matchable[GymLink.activityId(g.id)] ?: copy?.let { matchable[it] }
                val c = a?.let { checkins[it.id] }
                val canMatch = a != null && !a.date.isBefore(chicagoPlan.start)
                ItemRow(
                    GYM_COLOR, outlined = false, title = g.sessionName,
                    detail = "Gym · ${GymFormatters.formatDurationShort(g.durationSeconds)}" +
                        (if (copy != null) " · also on Strava" else "") + " · tap for details",
                    onClick = { viewingGym = g },
                    extra = if (canMatch) matchLine(c) else null,
                    actionLabel = if (!canMatch) null else if (c?.answered == true) "Edit" else "Match",
                    onAction = { a?.let { viewModel.startMatching(listOf(it)) } }
                )
            }
            PainCard(checkins, allActs, today)
            Spacer(Modifier.height(24.dp))
        }
    }

    editingWeight?.let { d ->
        WeightDialog(
            date = d,
            current = weights[d],
            onSave = { kg -> viewModel.setWeight(d, kg); editingWeight = null },
            onRemove = { viewModel.setWeight(d, null); editingWeight = null },
            onDismiss = { editingWeight = null }
        )
    }

    if (matching.isNotEmpty()) {
        MatchActivityDialog(
            queue = matching,
            total = maxOf(matchTotal, matching.size),
            plan = chicagoPlan,
            overrides = overrides,
            checkins = checkins,
            activityLine = ::activityLine,
            onSave = { a, slot, comment, pain -> viewModel.saveMatch(a, slot, comment, pain) },
            onSkip = { viewModel.skipMatch(it) },
            onClose = { viewModel.closeMatching() },
        )
    }

    if (showPlan) {
        PlanWeekDialog(
            today = today,
            requests = requests,
            onConfirm = { monday, text -> submitPlan(monday, text) },
            onDismiss = { showPlan = false }
        )
    }

    viewingGym?.let { s ->
        IronPulseTheme {
            GymSessionViewer(
                session = s,
                onDismiss = { viewingGym = null },
                onExportSessionJson = { session ->
                    pendingExport = session
                    exportLauncher.launch(
                        session.savedFileName?.substringAfterLast("/") ?: GymFormatters.suggestedJsonFileName(session)
                    )
                },
                onDeleteSession = { session -> gymViewModel.deleteCompletedSession(session) }
            )
        }
    }
}

@Composable
private fun MonthGrid(
    ym: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    done: (LocalDate) -> List<Color>,
    planned: (LocalDate) -> List<Color>,
    onSelect: (LocalDate) -> Unit
) {
    val first = ym.atDay(1)
    val lead = first.dayOfWeek.value - DayOfWeek.MONDAY.value
    val cells = lead + ym.lengthOfMonth()
    val rows = (cells + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until 7) {
                    val idx = r * 7 + c - lead
                    if (idx < 0 || idx >= ym.lengthOfMonth()) {
                        Spacer(Modifier.weight(1f).height(56.dp))
                    } else {
                        val d = first.plusDays(idx.toLong())
                        DayCell(
                            d, d == today, d == selected, done(d), planned(d),
                            Modifier.weight(1f)
                        ) { onSelect(d) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    d: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    done: List<Color>,
    planned: List<Color>,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .height(56.dp)
            .clip(shape)
            .background(bg)
            .then(if (isToday && !isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "${d.dayOfMonth}",
            style = LakeNumber.Small.copy(fontSize = 17.sp),
            color = fg
        )
        Spacer(Modifier.weight(1f))
        // Done: filled dots. Planned: rings (only while nothing is done that day).
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (done.isNotEmpty()) {
                done.take(4).forEach { Box(Modifier.size(7.dp).clip(CircleShape).background(it)) }
            } else {
                planned.take(3).forEach { Box(Modifier.size(7.dp).border(1.5.dp, it, CircleShape)) }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun Legend() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(RUN_COLOR, "Run")
        LegendItem(RIDE_COLOR, "Ride")
        LegendItem(GYM_COLOR, "Gym")
        LegendItem(OTHER_COLOR, "Other")
        LegendItem(MaterialTheme.colorScheme.onSurfaceVariant, "Planned", ring = true)
    }
}

@Composable
private fun LegendItem(c: Color, label: String, ring: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(8.dp).then(
                if (ring) Modifier.border(1.5.dp, c, CircleShape) else Modifier.clip(CircleShape).background(c)
            )
        )
        Spacer(Modifier.width(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MonthSummary(
    ym: YearMonth,
    actsByDate: Map<LocalDate, List<CActivity>>,
    gymByDate: Map<LocalDate?, List<CompletedSession>>
) {
    val acts = actsByDate.filterKeys { YearMonth.from(it) == ym }.values.flatten()
    val runs = acts.filter { it.isRun }
    val rides = acts.filter { it.isRide }
    val gym = gymByDate.filterKeys { it != null && YearMonth.from(it) == ym }.values.sumOf { it.size } +
        acts.count { it.isStrength }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceAround) {
            SummaryStat("Runs", "${runs.size}", "%.0f km".format(runs.sumOf { it.km }))
            SummaryStat("Rides", "${rides.size}", "%.0f km".format(rides.sumOf { it.km }))
            SummaryStat("Gym", "$gym", "sessions")
            SummaryStat("Other", "${acts.size - runs.size - rides.size - acts.count { it.isStrength }}", "")
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, sub: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = LakeNumber.Large)
        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall)
    }
}

/** Opens a Strava activity in the Strava app when it is installed, else on strava.com. */
private fun openInStrava(context: Context, id: Long) {
    val web = Uri.parse("https://www.strava.com/activities/$id")
    val tries = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("strava://activities/$id")).setPackage("com.strava"),
        Intent(Intent.ACTION_VIEW, web).setPackage("com.strava"),
        Intent(Intent.ACTION_VIEW, web),
    )
    for (i in tries) {
        try {
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
}

@Composable
private fun ItemRow(
    color: Color,
    outlined: Boolean,
    title: String,
    detail: String,
    onClick: (() -> Unit)? = null,
    extra: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Card(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(4.dp).height(36.dp).then(
                    if (outlined) Modifier.border(1.5.dp, color, RoundedCornerShape(2.dp))
                    else Modifier.clip(RoundedCornerShape(2.dp)).background(color)
                )
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title.uppercase(), style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!extra.isNullOrBlank()) {
                    Text(extra, style = MaterialTheme.typography.bodySmall, color = Lake.Blue)
                }
            }
            if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** What a synced activity counts for, and his comment, under its row. */
private fun matchLine(c: CheckIn?): String {
    if (c == null || !c.answered) return "Not matched to the plan yet"
    val fmt = DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH)
    val what = c.plan?.let { m -> "Counts for: ${m.title}" + (m.localDate?.let { " (${it.format(fmt)})" } ?: "") }
        ?: "Extra, not in the plan"
    return what + (painLine(c.painByArea)?.let { "\nPain: $it" } ?: "") + if (c.comment.isNotBlank()) "\n\u201C${c.comment}\u201D" else ""
}

/**
 * Same shape as Berlin's End week dialog: pick the week, write directives, send.
 * The request is saved in Drive and Claude rewrites that week of the calendar.
 */
@Composable
private fun PlanWeekDialog(
    today: LocalDate,
    requests: Map<LocalDate, String>,
    onConfirm: (LocalDate, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val thisMonday = today.with(DayOfWeek.MONDAY)
    val options = listOf("This week" to thisMonday, "Next week" to thisMonday.plusWeeks(1))
    var pick by remember { mutableStateOf(if (today.dayOfWeek >= DayOfWeek.SATURDAY) 1 else 0) }
    val monday = options[pick].second
    var text by remember(monday) { mutableStateOf(requests[monday].orEmpty()) }
    var menuOpen by remember { mutableStateOf(false) }
    val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    fun label(i: Int): String {
        val m = options[i].second
        val wk = ChicagoPlan.weekOf(m)
        return "${options[i].first} · ${m.format(fmt)}–${m.plusDays(6).format(fmt)}" + if (wk >= 1) " · week $wk" else ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plan a week") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Which week?", style = MaterialTheme.typography.titleSmall)
                Box {
                    OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(label(pick)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        options.indices.forEach { i ->
                            DropdownMenuItem(text = { Text(label(i)) }, onClick = { pick = i; menuOpen = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Directives for Claude") },
                    placeholder = { Text("e.g. away Thursday to Saturday, long run Sunday instead, legs tired") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                Text(
                    "Saved in your Drive folder. Claude plans the week from these notes and your recent training, " +
                        "then the calendar and the indoor bike section show the new sessions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { PrimaryButton("Save & plan", onClick = { onConfirm(monday, text) }) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


/** Calf, hip and knee over the last sessions he scored, one bar per session. */
@Composable
private fun PainCard(checkins: Map<Long, CheckIn>, acts: Map<Long, CActivity>, today: LocalDate) {
    val scored = remember(checkins, acts, today) { painHistory(checkins, acts, today) }
    if (scored.isEmpty()) return
    var picked by remember(scored) { mutableIntStateOf(scored.lastIndex) }
    val p = scored[picked.coerceIn(scored.indices)]
    LakeCard {
        SectionLabel("Pain, last ${scored.size} session${if (scored.size == 1) "" else "s"}")
        PainArea.entries.forEach { area ->
            ScoreBars(area.label, scored.map { it.scores[area.key] ?: 0 }, PainArea.OK_UP_TO, picked, { picked = it })
        }
        Text(
            "${p.date.format(DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH))} · ${p.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Tap a bar for its session. Above the dashed line (${PainArea.OK_UP_TO}) is worth easing off for.",
            style = MaterialTheme.typography.bodySmall, color = Lake.Muted
        )
    }
}

private fun kgText(kg: Double) = "%.1f".format(Locale.ENGLISH, kg)

/** The selected day's weight, with a small trend of the last 90 days. */
@Composable
private fun WeightCard(
    date: LocalDate,
    today: LocalDate,
    weights: Map<LocalDate, Double>,
    onEdit: () -> Unit
) {
    val kg = weights[date]
    val end = if (date.isAfter(today)) date else today
    val start = end.minusDays(89)
    val points = weights.filterKeys { !it.isBefore(start) && !it.isAfter(end) }.toSortedMap()
    LakeCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("Weight")
                if (kg != null) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(kgText(kg), style = LakeNumber.Medium)
                        Spacer(Modifier.width(4.dp))
                        Text("kg", style = MaterialTheme.typography.bodyMedium, color = Lake.Muted)
                    }
                } else {
                    Text("Not entered for this day.", style = MaterialTheme.typography.bodyMedium, color = Lake.Muted)
                }
            }
            SecondaryButton(if (kg != null) "Edit" else "Add", onClick = onEdit)
        }
        if (points.size >= 2) {
            WeightTrend(points, start, end, date)
            val first = points.entries.first()
            val last = points.entries.last()
            val diff = last.value - first.value
            val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
            Text(
                "Last 90 days · ${first.key.format(fmt)} ${kgText(first.value)} → ${last.key.format(fmt)} ${kgText(last.value)} kg" +
                    " (" + (if (diff >= 0) "+" else "−") + kgText(kotlin.math.abs(diff)) + ")",
                style = MaterialTheme.typography.bodySmall,
                color = Lake.Muted
            )
        } else if (points.size == 1 && kg == null) {
            Text("Add a few days to see the trend.", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
        }
    }
}

@Composable
private fun WeightTrend(
    points: Map<LocalDate, Double>,
    start: LocalDate,
    end: LocalDate,
    selected: LocalDate
) {
    val lo = points.values.min()
    val hi = points.values.max()
    val pad = maxOf(0.5, (hi - lo) * 0.15)
    val yMin = lo - pad
    val yMax = hi + pad
    val days = (end.toEpochDay() - start.toEpochDay()).coerceAtLeast(1).toFloat()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.height(96.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(kgText(hi), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
            Text(kgText(lo), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
        }
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.weight(1f).height(96.dp).padding(horizontal = 6.dp, vertical = 5.dp)) {
            fun at(d: LocalDate, v: Double) = Offset(
                (d.toEpochDay() - start.toEpochDay()) / days * size.width,
                ((yMax - v) / (yMax - yMin)).toFloat() * size.height
            )
            listOf(0f, 0.5f, 1f).forEach { f ->
                drawLine(Lake.Border, Offset(0f, f * size.height), Offset(size.width, f * size.height), strokeWidth = 1f)
            }
            val path = Path()
            points.entries.forEachIndexed { i, (d, v) ->
                val o = at(d, v)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            drawPath(path, Lake.Blue, style = Stroke(width = 2.5.dp.toPx()))
            points.forEach { (d, v) ->
                val isSel = d == selected
                drawCircle(if (isSel) Lake.Red else Lake.Blue, radius = (if (isSel) 5 else 3).dp.toPx(), center = at(d, v))
            }
        }
    }
}

@Composable
private fun WeightDialog(
    date: LocalDate,
    current: Double?,
    onSave: (Double) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(date) { mutableStateOf(current?.let(::kgText) ?: "") }
    val kg = WeightStore.parseKg(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weight · " + date.format(DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                    label = { Text("Weight") },
                    suffix = { Text("kg") },
                    singleLine = true,
                    isError = text.isNotBlank() && kg == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (current != null) {
                    TextButton(onClick = onRemove) { Text("Remove this day's weight", color = Lake.Red) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { kg?.let(onSave) }, enabled = kg != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
