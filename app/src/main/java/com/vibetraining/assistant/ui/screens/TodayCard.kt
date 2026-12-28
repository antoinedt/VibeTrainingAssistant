package com.vibetraining.assistant.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.bike.data.RideStore
import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.AutoSync
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.ChicagoLogStore
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.ChicagoPlanSync
import com.vibetraining.assistant.data.GymLink
import com.vibetraining.assistant.data.PlannedItem
import com.vibetraining.assistant.data.TodayItem
import com.vibetraining.assistant.data.TodayPlan
import com.vibetraining.assistant.gym.data.SessionTemplate
import com.vibetraining.assistant.gym.ui.GymViewModel
import com.vibetraining.assistant.ui.components.LakeCard
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.SectionLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)

private fun kindColor(kind: String) = when (kind) {
    PlannedItem.BIKE -> Lake.Ride
    PlannedItem.GYM -> Lake.Gym
    else -> Lake.Run
}

private fun doneLine(a: CActivity): String =
    "Done" + (if (a.km >= 0.1) ": %.1f km".format(Locale.ENGLISH, a.km) else "") + (if (a.movingSec > 0) " · ${a.movingSec / 60} min" else "")

/** The gym template a planned session names, when there is one. */
internal fun templateFor(item: PlannedItem, templates: List<SessionTemplate>): SessionTemplate? {
    fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    val said = listOf(norm(item.title), norm(item.detail)).filter { it.isNotBlank() }
    return templates.filter { it.exercises.isNotEmpty() }.firstOrNull { norm(it.name) in said }
        ?: templates.filter { it.exercises.isNotEmpty() && norm(it.name).length >= 5 }
            .firstOrNull { t -> said.any { " $it ".contains(" ${norm(t.name)} ") } }
}

/** Today's planned sessions with a start button, and what the background sync found. */
@Composable
fun TodayCard(onBike: () -> Unit, onGym: () -> Unit, onCalendar: () -> Unit) {
    val context = LocalContext.current
    remember {
        ActivityStore.init(context); ChicagoPlanSync.init(context); ChicagoLogStore.init(context); RideStore.init(context); true
    }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        today = LocalDate.now()
        AutoSync.run(context)
    }

    val gymViewModel: GymViewModel = viewModel(viewModelStoreOwner = context as ComponentActivity)
    val gymSessions by gymViewModel.completedSessions.collectAsState()
    val templates by gymViewModel.templates.collectAsState()
    val workout by gymViewModel.activeWorkout.collectAsState()
    val strava by ActivityStore.activities.collectAsState()
    val log by ChicagoLogStore.log.collectAsState()
    val plan by ChicagoPlan.state.collectAsState()
    val overrides by ChicagoPlanOverrides.state.collectAsState()
    val rides by RideStore.rides.collectAsState()
    val sync by AutoSync.status.collectAsState()

    val acts = remember(strava, log, gymSessions) { GymLink.all(strava.values, log, gymSessions) }
    val day = remember(today, plan, overrides, acts, log) { TodayPlan.of(today, plan, overrides, acts, log.checkins) }
    val waiting = remember(acts, log, plan, today) { ActivityMatch.pending(acts, log.checkins, plan, today).size }

    LakeCard {
        SectionLabel("Today · ${today.format(DAY)}")
        if (day.items.isEmpty()) Text("Rest day.", style = MaterialTheme.typography.titleMedium)
        day.items.forEach { item ->
            TodayRow(
                item,
                action = when {
                    item.doneBy != null || item.maybeBy != null -> null
                    item.slot.item.kind == PlannedItem.BIKE -> "Start" to onBike
                    item.slot.item.kind == PlannedItem.GYM -> when {
                        workout != null -> "Continue" to onGym
                        else -> "Start" to {
                            templateFor(item.slot.item, templates)?.let { gymViewModel.startWorkout(it) }
                            onGym()
                        }
                    }
                    else -> null // runs are recorded on the watch
                },
            )
        }
        day.next?.let { n ->
            Text(
                "Next: ${n.date.format(DAY)} · ${n.item.title}" + if (n.item.detail.isNotBlank()) ", ${n.item.detail}" else "",
                style = MaterialTheme.typography.bodyMedium, color = Lake.Muted,
            )
        }
        if (rides.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (rides.any { !it.finished }) "You have an unfinished ride." else if (rides.any { !it.logged }) "A ride isn't saved yet." else "A ride isn't on Strava yet.",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            )
            SecondaryButton("Open", onClick = onBike)
        }
        if (waiting > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$waiting session${if (waiting == 1) "" else "s"} to match to the plan.",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            )
            SecondaryButton("Match", onClick = onCalendar)
        }
        val line = when {
            sync.running -> "Syncing with Strava…"
            sync.error != null -> sync.error
            sync.at != null -> "Strava synced at " + Instant.ofEpochMilli(sync.at!!).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
            else -> null
        }
        if (line != null) Text(
            line, style = MaterialTheme.typography.bodySmall, color = if (sync.error != null) Lake.Orange else Lake.Faint,
            modifier = Modifier.fillMaxWidth().clickable(enabled = !sync.running) { AutoSync.run(context, force = true) }.padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun TodayRow(item: TodayItem, action: Pair<String, () -> Unit>?) {
    val p = item.slot.item
    val done = item.doneBy ?: item.maybeBy
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(4.dp).height(40.dp).background(kindColor(p.kind), RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f)) {
            Text(p.title.uppercase(), style = MaterialTheme.typography.titleMedium)
            if (p.detail.isNotBlank()) Text(p.detail, style = MaterialTheme.typography.bodyMedium, color = Lake.Muted)
            if (done != null) Text(doneLine(done), style = MaterialTheme.typography.bodySmall, color = Lake.Green)
        }
        if (done != null) Icon(Icons.Rounded.CheckCircle, "Done", tint = Lake.Green, modifier = Modifier.size(28.dp))
        else if (action != null) PrimaryButton(action.first, onClick = action.second, icon = Icons.Rounded.PlayArrow)
    }
}
