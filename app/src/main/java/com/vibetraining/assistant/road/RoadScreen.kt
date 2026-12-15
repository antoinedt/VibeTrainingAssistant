package com.vibetraining.assistant.road

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.ChicagoPlanSync
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.StravaNotConfigured
import com.vibetraining.assistant.ui.components.LakeCard
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.Barlow
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.LakeNumber
import com.vibetraining.assistant.ui.theme.ScreenTitle
import com.vibetraining.assistant.ui.theme.SectionLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class RoadViewModel(app: Application) : AndroidViewModel(app) {
    val state: StateFlow<RoadState> = RoadStore.state
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        RoadStore.init(app)
        viewModelScope.launch {
            runCatching { RoadStore.refresh(app) }
            runCatching {
                val drive = DriveService(app)
                ChicagoPlanSync.refresh(drive)
                RoadStore.syncWithDrive(app)
            }
        }
    }

    /** Gets new runs from Strava, then works the road out again. */
    fun sync() {
        if (_busy.value != null) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                ActivityStore.sync(app) { _busy.value = it }
                _busy.value = "Moving you along the road…"
                RoadStore.refresh(app)
                runCatching { RoadStore.syncWithDrive(app) }
                _message.value = null
            } catch (e: StravaNotConfigured) {
                _message.value = e.message
            } catch (e: Exception) {
                _message.value = "Strava sync failed: ${e.message ?: "no answer"}"
            } finally {
                _busy.value = null
            }
        }
    }

    fun seen(keys: Collection<String>) = RoadStore.markSeen(getApplication(), keys)
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

internal fun fmtKm(v: Double): String = if (v >= 100 || v == v.roundToInt().toDouble()) "${v.roundToInt()}" else String.format(Locale.US, "%.1f", v)

internal fun gradeColor(g: String) = when (g) {
    "A" -> Lake.Green
    "B" -> Lake.Blue
    "C" -> Lake.Yellow
    else -> Lake.Red
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoadScreen(onBack: () -> Unit, vm: RoadViewModel = viewModel()) {
    val st by vm.state.collectAsState()
    val busy by vm.busy.collectAsState()
    val message by vm.message.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle("Road to Chicago") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = vm::sync, enabled = busy == null) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Sync Strava")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Lake.Red, trackColor = Lake.Surface2)
                Text(busy!!, style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lake.Orange) }

            LevelHeader(st)
            LakeCard {
                RoadMap(st.mapKm, Modifier.clip(RoundedCornerShape(8.dp)))
                RouteLine(st)
            }
            if (!st.started) {
                LakeCard {
                    Text("Training starts Monday, ${DAY.format(st.start)}.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Every run km moves you along the road from Montréal to Grant Park. Sarge grades each week on the Tuesday after it, " +
                            "and his grade speeds you up or slows you down for that week.",
                        style = MaterialTheme.typography.bodyMedium, color = Lake.Muted,
                    )
                }
            }
            st.boss?.let { BossCard(it) }
            st.current?.let { ThisWeek(it) }
            if (st.weeks.isNotEmpty()) {
                SectionLabel("Sarge's verdict")
                st.weeks.forEach { VerdictCard(it) }
            }
            if (st.pastBosses.isNotEmpty()) {
                SectionLabel("Bosses")
                st.pastBosses.forEach { PastBoss(it) }
            }
            HowItWorks()
            Spacer(Modifier.height(24.dp))
        }
    }

    st.unseen.firstOrNull()?.let { u -> RevealDialog(u) { vm.seen(listOf(u.key)) } }
}

@Composable
private fun LevelHeader(st: RoadState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(64.dp).background(Lake.RedDeep, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("LVL", fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Lake.RedSoft)
                Text("${st.level}", style = LakeNumber.Large, color = Color.White)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val span = (st.levelNext - st.levelFloor).coerceAtLeast(1)
            val p = ((st.xp - st.levelFloor).toFloat() / span).coerceIn(0f, 1f)
            Text("${st.xp} XP", style = LakeNumber.Small, color = Lake.Text)
            LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Lake.Red, trackColor = Lake.Surface2, drawStopIndicator = {})
            Text("${st.levelNext - st.xp} XP to level ${st.level + 1}", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
        }
    }
}

@Composable
private fun RouteLine(st: RoadState) {
    val km = st.mapKm
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Column {
            Text("${fmtKm(km.coerceAtMost(Route.TOTAL))} km", style = LakeNumber.Medium, color = Lake.Text)
            Text("of ${Route.TOTAL.roundToInt()} km to Grant Park", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (st.arrived) {
                Text("Grant Park", style = LakeNumber.Small, color = Lake.Red)
                Text("${st.laps} lakefront lap${if (st.laps == 1) "" else "s"} since", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
            } else {
                val next = Route.nextStop(km)
                Text(Route.lastStop(km).name, style = LakeNumber.Small, color = Lake.Text)
                next?.let { Text("${fmtKm(it.km - km)} km to ${it.name}", style = MaterialTheme.typography.bodySmall, color = Lake.Muted) }
            }
        }
    }
    if (st.provisionalKm > 0) {
        Text(
            "${fmtKm(st.provisionalKm)} km of that are this week's, at normal pace until Sarge grades the week.",
            style = MaterialTheme.typography.bodySmall, color = Lake.Faint,
        )
    }
}

@Composable
private fun BossCard(b: BossView) {
    LakeCard(highlighted = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AssetImage("road/${b.def.art}.png", 84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (b.rematch) "BOSS · REMATCH" else "BOSS · LEVEL ${b.level}", fontFamily = Barlow, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, color = Lake.RedSoft, letterSpacing = 1.sp)
                Text(b.def.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(b.task, style = MaterialTheme.typography.bodyMedium, color = Lake.Text)
            }
        }
        val today = LocalDate.now()
        val window = if (today.isBefore(b.from)) "From ${DAY.format(b.from)} to ${DAY.format(b.to)}" else "Until ${DAY.format(b.to)}"
        LinearProgressIndicator(progress = { b.progress.toFloat() }, Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
            color = Lake.Yellow, trackColor = Lake.NavyDeep, drawStopIndicator = {})
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(b.progressText, style = MaterialTheme.typography.bodySmall, color = Lake.Text)
            Text(window, style = MaterialTheme.typography.bodySmall, color = Lake.RedSoft)
        }
        Text("Beat it for 30 XP.", style = MaterialTheme.typography.bodySmall, color = Lake.RedSoft)
    }
}

@Composable
private fun PastBoss(b: BossView) {
    LakeCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AssetImage("road/${b.def.art}.png", 44.dp)
            Column(Modifier.weight(1f)) {
                Text(b.def.name, style = MaterialTheme.typography.titleSmall)
                Text("Level ${b.level} · until ${DAY.format(b.to)}", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
            }
            Text(if (b.status == "won") "BEATEN" else "GOT AWAY", fontFamily = Barlow, fontWeight = FontWeight.Bold,
                color = if (b.status == "won") Lake.Green else Lake.Faint)
        }
    }
}

@Composable
private fun ThisWeek(w: WeekVerdict) {
    LakeCard {
        SectionLabel("This week · from ${DAY.format(w.monday)}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Run km", "${fmtKm(w.done.km)} / ${fmtKm(w.target.km)}")
            Stat("Runs", "${w.done.runs} / ${w.target.runs}")
            Stat("Lifts", "${w.done.gymDays} / 2")
        }
        Text("Sarge grades it on Tuesday ${DAY.format(w.monday.plusDays(8))}.", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = LakeNumber.Small, color = Lake.Text)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
    }
}

@Composable
private fun VerdictCard(w: WeekVerdict) {
    LakeCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            if (w.settled) {
                Box(Modifier.size(46.dp).background(gradeColor(w.grade), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Text(w.grade, style = LakeNumber.Medium, color = Lake.Navy)
                }
            } else {
                Box(Modifier.size(46.dp).background(Lake.Surface2, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Text("?", style = LakeNumber.Medium, color = Lake.Muted)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Week ${w.n} · ${DAY.format(w.monday)}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${fmtKm(w.done.km)} of ${fmtKm(w.target.km)} km · ${w.done.runs} of ${w.target.runs} runs · ${w.done.gymDays} lift${if (w.done.gymDays == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall, color = Lake.Muted,
                )
                if (w.settled) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetImage("road/sarge.png", 28.dp)
                        Text("“${w.line}”", style = MaterialTheme.typography.bodyMedium, color = Lake.Text)
                    }
                    Text(Grade.paceLabel(w.grade) + " on the map", style = MaterialTheme.typography.bodySmall, color = gradeColor(w.grade))
                } else {
                    Text("Sarge grades it on Tuesday.", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
                }
            }
        }
    }
}

@Composable
private fun HowItWorks() {
    var open by remember { mutableStateOf(false) }
    LakeCard(onClick = { open = !open }) {
        Text("How it works", style = MaterialTheme.typography.titleSmall)
        if (open) {
            Text(
                "Run km move you toward Grant Park. Sarge grades each week on the Tuesday after it: on plan, two lifts, no big jumps " +
                    "and no long run past the plan. An A moves you 1.2 times your km that week, a B 1.0, a C 0.85, a D 0.7.\n\n" +
                    "XP is your map km, plus 5 for each gym day and 30 for each boss beaten. Bosses show up as you level up. " +
                    "Some targets earn you something for the indoor bike. Those stay a surprise.",
                style = MaterialTheme.typography.bodySmall, color = Lake.Muted,
            )
        }
    }
}

@Composable
fun RevealDialog(u: UnlockDef, onDone: () -> Unit) {
    Dialog(onDismissRequest = onDone) {
        LakeCard(highlighted = u.big) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (u.big) "BIG UNLOCK" else "UNLOCKED", fontFamily = Barlow, fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp, letterSpacing = 2.sp, color = if (u.big) Lake.Yellow else Lake.Blue)
                AssetImage(unlockArt(u), if (u.big) 150.dp else 110.dp)
                Text(u.name, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                Text(u.reveal, style = MaterialTheme.typography.bodyMedium, color = Lake.Text, textAlign = TextAlign.Center)
                Text("Find it in the indoor bike setup.", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
                PrimaryButton("Nice", onDone, Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun unlockArt(u: UnlockDef): String = when (u.kind) {
    UnlockKind.CHASER -> "game/chasers/${u.item}.png"
    UnlockKind.RIDER -> "game/preview/chicago_${u.item}.png"
    UnlockKind.COACH -> "game/chasers/sarge_gold.png"
    else -> "game/chasers/neko_gold.png"
}

private val bitmapCache = mutableMapOf<String, ImageBitmap?>()

internal fun loadAsset(context: Context, path: String): ImageBitmap? = synchronized(bitmapCache) {
    bitmapCache.getOrPut(path) {
        runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
}

/** A pixel-art picture from the app's assets, drawn sharp. */
@Composable
fun AssetImage(path: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bmp = remember(path) { loadAsset(context, path) }
    if (bmp == null) {
        Spacer(modifier.size(size)); return
    }
    val ratio = bmp.width.toFloat() / bmp.height
    Image(
        bmp, contentDescription = null,
        modifier = modifier.width(if (ratio >= 1f) size else size * ratio).height(if (ratio >= 1f) size / ratio else size),
        contentScale = ContentScale.Fit, filterQuality = FilterQuality.None,
    )
}

/** The compact card on Home. */
@Composable
fun RoadHomeCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val st by RoadStore.state.collectAsState()
    LaunchedEffect(Unit) {
        RoadStore.init(context)
        runCatching { RoadStore.refresh(context) }
    }
    LakeCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(52.dp).background(Lake.RedDeep, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LVL", fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Lake.RedSoft)
                    Text("${st.level}", style = LakeNumber.Medium, color = Color.White)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ROAD TO CHICAGO", style = MaterialTheme.typography.titleMedium)
                val line = when {
                    !st.started -> "Starts Monday, ${DAY.format(st.start)}"
                    st.arrived -> "At Grant Park · ${st.laps} lakefront laps"
                    else -> {
                        val next = Route.nextStop(st.mapKm)
                        "${fmtKm(st.mapKm)} km · ${next?.let { "${fmtKm(it.km - st.mapKm)} km to ${it.name}" } ?: ""}"
                    }
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
                LinearProgressIndicator(progress = { (st.mapKm / Route.TOTAL).toFloat().coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = Lake.Red, trackColor = Lake.Surface2,
                    drawStopIndicator = {})
            }
            val boss = st.boss
            if (boss != null) AssetImage("road/${boss.def.art}.png", 40.dp)
            else st.weeks.firstOrNull { it.settled }?.let { w ->
                Box(Modifier.size(36.dp).background(gradeColor(w.grade), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Text(w.grade, style = LakeNumber.Small, color = Lake.Navy)
                }
            }
        }
    }
    st.unseen.firstOrNull()?.let { u -> RevealDialog(u) { RoadStore.markSeen(context, listOf(u.key)) } }
}
