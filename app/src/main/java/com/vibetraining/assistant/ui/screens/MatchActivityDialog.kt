package com.vibetraining.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoOverrides
import com.vibetraining.assistant.data.ChicagoPlanData
import com.vibetraining.assistant.data.PlanSlot
import com.vibetraining.assistant.data.PlannedItem
import com.vibetraining.assistant.ui.components.PainPicker
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.SectionLabel
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH)

private fun kindColor(kind: String): Color = when (kind) {
    PlannedItem.BIKE -> Lake.Ride
    PlannedItem.GYM -> Lake.Gym
    else -> Lake.Run
}

/**
 * Asks, one synced activity at a time, which planned session it was (a session can be done on
 * another day) and for a comment. Each answer is saved as it is given. [queue] is what is left;
 * [total] is how many there were when the dialog opened, to number it.
 */
@Composable
fun MatchActivityDialog(
    queue: List<CActivity>,
    total: Int,
    plan: ChicagoPlanData,
    overrides: ChicagoOverrides,
    checkins: Map<Long, CheckIn>,
    activityLine: (CActivity) -> String,
    onSave: (CActivity, PlanSlot?, String, Map<String, Int>?) -> Unit,
    onSkip: (CActivity) -> Unit,
    onClose: () -> Unit,
) {
    val a = queue.firstOrNull() ?: return
    val options = remember(a.id, plan, overrides) { ActivityMatch.options(a, plan, overrides, checkins) }
    val taken = remember(a.id, checkins) { ActivityMatch.taken(checkins, except = a.id) }
    val existing = checkins[a.id]
    // Selection: a slot key, EXTRA for "not in the plan", or null for nothing picked yet.
    var sel by remember(a.id) {
        mutableStateOf(
            when {
                existing?.unplanned == true -> EXTRA
                else -> ActivityMatch.suggest(a, options, checkins)?.key ?: if (ActivityMatch.kindOf(a) == null) EXTRA else null
            }
        )
    }
    var comment by remember(a.id) { mutableStateOf(existing?.comment.orEmpty()) }
    var pain by remember(a.id) { mutableStateOf(existing?.painByArea) }
    val all = options.first + options.second

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Card(
            Modifier.fillMaxWidth(0.94f),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Lake.Surface),
            border = BorderStroke(1.dp, Lake.Border),
        ) {
            Column(Modifier.padding(20.dp).heightIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (total > 1) {
                    Text(
                        "Activity ${total - queue.size + 1} of $total",
                        style = MaterialTheme.typography.labelMedium, color = Lake.Blue,
                    )
                }
                Column {
                    Text(a.name.ifBlank { a.sport }.uppercase(), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${a.date.format(DAY)} · ${a.sport}" + activityLine(a).let { if (it.isBlank()) "" else " · $it" },
                        style = MaterialTheme.typography.bodySmall, color = Lake.Muted,
                    )
                }
                HorizontalDivider(color = Lake.Border)

                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Which planned session was it?", style = MaterialTheme.typography.titleSmall)
                    if (options.first.isEmpty() && options.second.isEmpty()) {
                        Text("Nothing was planned around this day.", style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
                    }
                    if (options.first.isNotEmpty()) SectionLabel("This week")
                    options.first.forEach { s ->
                        SlotRow(s, sel == s.key, takenBy = s.key in taken) { sel = s.key }
                    }
                    if (options.second.isNotEmpty()) SectionLabel("Left over from the week before")
                    options.second.forEach { s ->
                        SlotRow(s, sel == s.key, takenBy = false) { sel = s.key }
                    }
                    ChoiceLine(
                        title = "Extra, not in the plan",
                        detail = "Counts for points, not as a planned session",
                        color = Lake.Other,
                        selected = sel == EXTRA,
                    ) { sel = EXTRA }

                    Spacer(Modifier.height(4.dp))
                    PainPicker(pain, onChange = { pain = it })
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it.take(1000) },
                        label = { Text("Comment") },
                        placeholder = { Text("How did it go? Legs, breathing, anything that hurt") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    Text(
                        "Saved in your Drive log. The weekly evaluation and next week's plan use it.",
                        style = MaterialTheme.typography.bodySmall, color = Lake.Faint,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text("Later", color = Lake.Muted) }
                    if (queue.size > 1) TextButton(onClick = { onSkip(a) }) { Text("Skip", color = Lake.Muted) }
                    Spacer(Modifier.weight(1f))
                    PrimaryButton(
                        "Save",
                        enabled = sel != null,
                        onClick = { onSave(a, all.firstOrNull { it.key == sel }, comment, pain) },
                    )
                }
            }
        }
    }
}

private const val EXTRA = "extra"

@Composable
private fun SlotRow(s: PlanSlot, selected: Boolean, takenBy: Boolean, onClick: () -> Unit) {
    ChoiceLine(
        title = "${s.date.format(DAY)} · ${s.item.title}",
        detail = listOfNotNull(s.item.detail.takeIf { it.isNotBlank() }, if (takenBy) "already matched to another activity" else null)
            .joinToString(" · "),
        color = kindColor(s.item.kind),
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun ChoiceLine(title: String, detail: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Lake.BlueDeep else Lake.Surface2)
            .border(1.dp, if (selected) Lake.Blue.copy(alpha = 0.6f) else Lake.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = Lake.Muted)
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}
