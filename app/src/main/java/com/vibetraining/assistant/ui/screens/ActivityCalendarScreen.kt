package com.vibetraining.assistant.ui.screens

import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.LakeNumber
import com.vibetraining.assistant.ui.theme.SectionLabel
import com.vibetraining.assistant.ui.theme.ScreenTitle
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
import com.vibetraining.assistant.data.CHICAGO_LOG_FILE
import com.vibetraining.assistant.data.ChicagoLog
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
 * Strava activities are kept on the phone in `calendar_activities.json`. The first sync pulls
 * everything since [CAL_SYNC_FROM]; later syncs pull from a few days before the newest one.
 * Activities already in the Chicago log (also on the phone) are shown too, so nothing is missed.
 */

private const val CAL_FILE = "calendar_activities.json"
private val CAL_SYNC_FROM: LocalDate = LocalDate.of(2025, 1, 1)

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

private fun readCache(file: File): Map<Long, CActivity> = runCatching {
    val arr = JSONObject(file.readText()).getJSONArray("activities")
    (0 until arr.length()).map { CActivity.fromJson(arr.getJSONObject(it)) }.associateBy { it.id }
}.getOrDefault(emptyMap())

private fun writeCache(file: File, acts: Map<Long, CActivity>) {
    val arr = JSONArray()
    acts.values.sortedBy { it.start }.forEach { arr.put(it.toJson()) }
    runCatching { file.writeText(JSONObject().put("version", 1).put("activities", arr).toString()) }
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
fun ActivityCalendarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val prefsManager = remember { PreferencesManager(context) }
    val prefs by prefsManager.preferences.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val cacheFile = remember { File(context.filesDir, CAL_FILE) }
    val chicagoFile = remember { File(context.filesDir, CHICAGO_LOG_FILE) }

    // Same activity-scoped ViewModel as the Gym section, so the sessions are the gym's own.
    val gymViewModel: GymViewModel = viewModel(viewModelStoreOwner = activity)
    val gymSessions by gymViewModel.completedSessions.collectAsState()
    val gymStatus by gymViewModel.statusMessage.collectAsState()

    var stravaActs by remember { mutableStateOf(readCache(cacheFile)) }
    val chicagoActs = remember(stravaActs) {
        ChicagoLog.parse(runCatching { chicagoFile.readText() }.getOrNull()).activities
    }
    val allActs = remember(stravaActs, chicagoActs) { chicagoActs + stravaActs }
    val actsByDate = remember(allActs) { allActs.values.groupBy { it.date } }
    val gymByDate = remember(gymSessions) {
        gymSessions.groupBy { runCatching { LocalDate.parse(it.date) }.getOrNull() }
    }

    val today = remember { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val ym = YearMonth.parse(month)
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    val selDate = LocalDate.parse(selected)
    var busy by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var viewingGym by remember { mutableStateOf<CompletedSession?>(null) }
    var pendingExport by remember { mutableStateOf<CompletedSession?>(null) }

    // Chicago plan: Claude's day-by-day changes and the Plan requests sent from here.
    val driveService = remember { DriveService(context) }
    remember { ChicagoPlanOverrides.init(context); true }
    val overrides by ChicagoPlanOverrides.state.collectAsState()
    var requests by remember { mutableStateOf<Map<LocalDate, String>>(emptyMap()) }
    var showPlan by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf<String?>(null) }
    var pendingAuthAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    suspend fun refreshPlan(): Int {
        if (!driveService.isSignedIn()) return overrides.version
        withTimeoutOrNull(45_000) { driveService.readChicagoOverrides() }?.getOrNull()?.let { (v, text) ->
            if (v != ChicagoPlanOverrides.state.value.version) ChicagoPlanOverrides.update(text, v)
        }
        withTimeoutOrNull(45_000) { driveService.readChicagoRequests() }?.getOrNull()?.let { requests = it }
        return ChicagoPlanOverrides.state.value.version
    }

    LaunchedEffect(Unit) { runCatching { refreshPlan() } }

    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val action = pendingAuthAction
        pendingAuthAction = null
        if (GoogleSignIn.getSignedInAccountFromIntent(result.data).isSuccessful) action?.invoke()
        else scope.launch { snackbar.showSnackbar("Google sign-in didn't finish, so the plan request wasn't saved.") }
    }

    fun ensureSignIn(then: () -> Unit) {
        if (driveService.isSignedIn()) then()
        else {
            pendingAuthAction = then
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestScopes(Scope(DriveScopes.DRIVE))
                .build()
            signInLauncher.launch(GoogleSignIn.getClient(context, gso).signInIntent)
        }
    }

    fun submitPlan(monday: LocalDate, directives: String) {
        showPlan = false
        ensureSignIn {
            scope.launch {
                planning = "Saving your plan request…"
                val baseline = driveService.chicagoOverridesVersion()
                val res = withTimeoutOrNull(60_000) {
                    driveService.submitChicagoPlanRequest(monday, ChicagoPlan.weekOf(monday), directives)
                } ?: Result.failure(IllegalStateException("Drive didn't answer in time."))
                res.fold(
                    onSuccess = { fired ->
                        requests = requests + (monday to directives.trim())
                        if (!fired) {
                            planning = null
                            snackbar.showSnackbar("Saved to Drive. Claude will plan the week on its next check.")
                            return@fold
                        }
                        planning = "Claude is planning the week of ${monday.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))}. " +
                            "The calendar updates when it's ready."
                        val deadline = System.currentTimeMillis() + 20 * 60_000L
                        while (System.currentTimeMillis() < deadline) {
                            delay(20_000)
                            if (driveService.chicagoOverridesVersion() > baseline) {
                                refreshPlan()
                                planning = null
                                snackbar.showSnackbar("The week is planned.")
                                return@fold
                            }
                        }
                        planning = null
                        snackbar.showSnackbar("Claude is still working on it. Open the calendar again in a few minutes.")
                    },
                    onFailure = {
                        planning = null
                        snackbar.showSnackbar("Couldn't save the plan request — ${describe(it)}")
                    }
                )
            }
        }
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

    fun runSync() {
        scope.launch {
            var stage = "starting"
            try {
                val p = prefs ?: return@launch
                var accessToken = p.stravaAccessToken
                val nowSec = System.currentTimeMillis() / 1000
                if (p.stravaRefreshToken.isBlank()) {
                    stage = "Strava authorization"
                    busy = "Authorizing with Strava…"
                    while (StravaAuthBus.codes.tryReceive().isSuccess) { /* drain stale codes */ }
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(StravaService.authorizeUrl(p.stravaClientId))))
                    val code = withTimeoutOrNull(180_000) { StravaAuthBus.codes.receive() }
                    if (code.isNullOrBlank()) error("Strava authorization was cancelled or timed out.")
                    val t = StravaService.exchangeCode(p.stravaClientId, p.stravaClientSecret, code)
                    prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
                    accessToken = t.accessToken
                } else if (p.stravaExpiresAt - 60 <= nowSec) {
                    stage = "refreshing Strava session"
                    busy = "Refreshing Strava session…"
                    val t = StravaService.refresh(p.stravaClientId, p.stravaClientSecret, p.stravaRefreshToken)
                    prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
                    accessToken = t.accessToken
                }
                stage = "fetching activities from Strava"
                val from = stravaActs.values.maxOfOrNull { it.date }?.minusDays(3) ?: CAL_SYNC_FROM
                busy = if (stravaActs.isEmpty()) "Fetching all activities since ${CAL_SYNC_FROM.year}…" else "Fetching new activities…"
                val after = from.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
                val fresh = StravaService.listActivitiesAfter(accessToken, after).map { CActivity.fromStrava(it) }
                val added = fresh.count { it.id !in stravaActs }
                val merged = stravaActs + fresh.associateBy { it.id }
                writeCache(cacheFile, merged)
                stravaActs = merged
                busy = null
                snackbar.showSnackbar(
                    if (added == 0) "Up to date. No new activities." else "$added new activit${if (added == 1) "y" else "ies"} from Strava."
                )
            } catch (e: Exception) {
                busy = null
                snackbar.showSnackbar("Sync failed while $stage — ${describe(e)}")
            }
        }
    }

    fun startSync() {
        if (busy != null) return
        if (prefs?.stravaClientId.isNullOrBlank() || prefs?.stravaClientSecret.isNullOrBlank()) {
            scope.launch { snackbar.showSnackbar("Add your Strava keys in Settings first.") }
            return
        }
        runSync()
    }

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
                                text = { Text("Reload gym sessions from folder") },
                                onClick = { menuOpen = false; gymViewModel.reloadFromFolder() }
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
            if (stravaActs.isEmpty() && busy == null) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Sync with Strava to fill the calendar with all your activities since ${CAL_SYNC_FROM.year}.",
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
                planned = { d -> ChicagoPlanOverrides.dayPlan(d, overrides).map(::plannedColor) },
                onSelect = { selected = it.toString() }
            )
            Legend()
            MonthSummary(ym, actsByDate, gymByDate)

            // Selected day
            Text(
                selDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)).uppercase(),
                style = MaterialTheme.typography.titleLarge
            )
            val plan = ChicagoPlanOverrides.dayPlan(selDate, overrides)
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
                SectionLabel("Planned · Chicago 2027 week ${ChicagoPlan.weekOf(selDate)}" +
                    if (ChicagoPlanOverrides.isOverridden(selDate, overrides)) " · planned by Claude" else "")
                plan.forEach { p ->
                    ItemRow(plannedColor(p), outlined = true, title = p.title, detail = p.detail)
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
                ItemRow(colorFor(a), outlined = false, title = a.name.ifBlank { a.sport }, detail = "${a.sport} · ${activityLine(a)}")
            }
            dayGym.forEach { g ->
                ItemRow(
                    GYM_COLOR, outlined = false, title = g.sessionName,
                    detail = "Gym · ${GymFormatters.formatDurationShort(g.durationSeconds)} · tap for details",
                    onClick = { viewingGym = g }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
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

@Composable
private fun ItemRow(color: Color, outlined: Boolean, title: String, detail: String, onClick: (() -> Unit)? = null) {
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
            }
        }
    }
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
