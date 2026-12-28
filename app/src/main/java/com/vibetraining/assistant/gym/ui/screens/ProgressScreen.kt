package com.vibetraining.assistant.gym.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.ExerciseDay
import com.vibetraining.assistant.gym.data.ExerciseProgress
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.StrengthProgress
import com.vibetraining.assistant.gym.data.Suggestion
import com.vibetraining.assistant.ui.components.EmptyState
import com.vibetraining.assistant.ui.components.LakeCard
import com.vibetraining.assistant.ui.components.TrendLine
import com.vibetraining.assistant.ui.components.TrendPoint
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.LakeNumber
import com.vibetraining.assistant.ui.theme.SectionLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val DAY_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** Every exercise done so far: last time, best, and what to lift next. Tap one for its history. */
@Composable
fun ProgressScreen(sessions: List<CompletedSession>, suggest: (ExerciseProgress) -> Suggestion?) {
    val all = remember(sessions) { StrengthProgress.all(sessions) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = all.firstOrNull { it.exerciseId == openId }
    if (open != null) {
        BackHandler { openId = null }
        ExerciseHistory(open, remember(open) { suggest(open) }) { openId = null }
        return
    }
    if (all.isEmpty()) {
        EmptyState(
            "No sets yet", "Finish a session and each exercise shows up here with its history, best sets and next weight.",
            Modifier.padding(16.dp), Icons.Rounded.Insights,
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionLabel("Tap an exercise for its history") }
        items(all, key = { it.exerciseId }) { p ->
            LakeCard(onClick = { openId = p.exerciseId }) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${p.last.date.format(DAY)}: ${StrengthProgress.setsLine(p.last)}",
                    style = MaterialTheme.typography.bodyMedium, color = Lake.Muted,
                )
                suggest(p)?.let { NextLine(it) }
            }
        }
    }
}

@Composable
private fun NextLine(s: Suggestion) {
    Text(
        "Next: ${GymFormatters.formatWeight(s.weight)} ${s.unit.label}. ${s.reason}.",
        style = MaterialTheme.typography.bodyMedium, color = Lake.Blue,
    )
}

@Composable
private fun ExerciseHistory(p: ExerciseProgress, next: Suggestion?, onBack: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "All exercises") }
                Text(p.name, style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            LakeCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (p.usesWeight && p.heaviest != null) {
                        val h = p.heaviest!!
                        Best("Heaviest set", "${StrengthProgress.kgText(h.topKg!!)} kg", listOfNotNull(h.topReps?.let { "$it reps" }, h.date.format(DAY)), Modifier.weight(1f))
                        p.bestE1rm?.let { Best("Est. 1-rep max", "${StrengthProgress.kgText(it.e1rmKg!!)} kg", listOf(it.date.format(DAY)), Modifier.weight(1f)) }
                    } else {
                        p.mostReps?.let { Best("Most reps", "${it.topReps}", listOf(it.date.format(DAY)), Modifier.weight(1f)) }
                        p.longest?.let { Best("Longest", GymFormatters.formatDurationShort(it.longestSec!!), listOf(it.date.format(DAY)), Modifier.weight(1f)) }
                    }
                    Best("Sessions", "${p.days.size}", listOf("since ${p.days.first().date.format(DAY)}"), Modifier.weight(1f))
                }
                next?.let { NextLine(it) }
            }
        }
        val trend = trendOf(p)
        if (trend != null && trend.second.size >= 2) item {
            LakeCard { TrendLine(trend.second, trend.third, trend.first) }
        }
        item { SectionLabel("Every session") }
        items(p.days.asReversed()) { d ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(StrengthProgress.setsLine(d), style = MaterialTheme.typography.bodyMedium)
                Text("${d.date.format(DAY_YEAR)} · ${d.sessionName}", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
            }
        }
    }
}

@Composable
private fun Best(label: String, value: String, under: List<String>, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Lake.Muted)
        Text(value, style = LakeNumber.Medium)
        under.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Lake.Muted) }
    }
}

/** The one line worth drawing: heaviest set for weights, else reps, else time. One point a day. */
private fun trendOf(p: ExerciseProgress): Triple<String, List<TrendPoint>, (Double) -> String>? {
    fun line(value: (ExerciseDay) -> Double?): List<TrendPoint> =
        p.days.mapNotNull { d -> value(d)?.let { d.date to it } }.groupBy({ it.first }, { it.second })
            .map { (d: LocalDate, l) -> TrendPoint(d, l.max()) }.sortedBy { it.date }
    return when {
        p.usesWeight && p.heaviest != null -> Triple("Heaviest set", line { it.topKg }) { v -> "${StrengthProgress.kgText(v)} kg" }
        p.mostReps != null -> Triple("Most reps", line { it.topReps?.toDouble() }) { v -> "${v.toInt()}" }
        p.longest != null -> Triple("Longest", line { it.longestSec?.toDouble() }) { v -> GymFormatters.formatDurationShort(v.toInt()) }
        else -> null
    }
}
