package com.vibetraining.assistant.bike.ui

import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.theme.ScreenTitle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.bike.data.CustomWorkouts
import com.vibetraining.assistant.bike.session.Workout
import com.vibetraining.assistant.bike.session.WorkoutStep
import kotlin.math.roundToInt

private data class EditStep(val key: Long, val min: String, val sec: String, val pct: String) {
    fun seconds(): Int? {
        val m = min.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        val s = sec.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        return (m * 60 + s).takeIf { it in 5..(4 * 3600) && s in 0..59 }
    }
    fun fraction(): Double? = pct.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 20.0..300.0 }?.div(100.0)
    fun toStep(): WorkoutStep? { val s = seconds() ?: return null; val f = fraction() ?: return null; return WorkoutStep(s, f) }
}

private var nextKey = 1L
private fun editOf(s: WorkoutStep) = EditStep(nextKey++, (s.seconds / 60).toString(), (s.seconds % 60).toString(), (s.ftpFraction * 100).roundToInt().toString())

/**
 * Detail view of one session, opened by a long press in the list. Every block can be
 * changed, moved, copied or removed; "Save as" keeps the result as a new workout.
 * A workout made here can also be saved over or deleted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    workout: Workout,
    ftp: Int,
    onClose: () -> Unit,
    onSaved: (Workout) -> Unit,
) {
    val custom = CustomWorkouts.isCustom(workout)
    val rows = remember(workout.id) { mutableStateListOf<EditStep>().apply { addAll(workout.steps.map(::editOf)) } }
    val original = remember(workout.id) { workout.steps }
    var showSaveAs by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val parsed = rows.map { it.toStep() }
    val valid = parsed.isNotEmpty() && parsed.all { it != null }
    val steps = if (valid) parsed.filterNotNull() else emptyList()
    val changed = !valid || steps != original
    val total = parsed.sumOf { it?.seconds ?: 0 }

    fun leave() { if (changed) confirmLeave = true else onClose() }
    BackHandler { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(workout.name) },
                navigationIcon = { IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (custom) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete workout") } },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (custom) OutlinedButton(
                    onClick = {
                        val w = workout.copy(steps = steps, difficulty = CustomWorkouts.difficultyOf(steps))
                        CustomWorkouts.save(w); onSaved(w)
                    },
                    enabled = valid && changed,
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = MaterialTheme.shapes.medium,
                ) { Text("SAVE", fontFamily = com.vibetraining.assistant.ui.theme.Barlow, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                PrimaryButton("Save as…", onClick = { showSaveAs = true }, enabled = valid, modifier = Modifier.weight(1f), tall = true)
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.Bottom) {
                        parsed.forEachIndexed { i, st ->
                            val f = st?.ftpFraction ?: rows[i].fraction() ?: 0.5
                            val sec = (st?.seconds ?: 60).toFloat()
                            val h = 0.3f + (f.toFloat() - 0.4f).coerceIn(0f, 1f) * 0.7f
                            Box(Modifier.weight(sec).height((40 * h).dp).background(zoneColor(f)))
                        }
                    }
                    Text(
                        "${total / 60} min ${total % 60} s · ${rows.size} blocks · FTP $ftp W",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!valid && rows.isNotEmpty()) Text(
                        "Each block needs a time (seconds 0 to 59) and a % of FTP between 20 and 300.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            itemsIndexed(rows, key = { _, r -> r.key }) { i, r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(10.dp).height(28.dp).background(zoneColor(r.fraction() ?: 0.5)))
                            Text("  Block ${i + 1}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            r.fraction()?.let { Text("≈ ${(it * ftp).roundToInt()} W", style = MaterialTheme.typography.bodySmall) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                r.min, { v -> rows[i] = r.copy(min = v.filter(Char::isDigit).take(3)) },
                                label = { Text("min") }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            OutlinedTextField(
                                r.sec, { v -> rows[i] = r.copy(sec = v.filter(Char::isDigit).take(2)) },
                                label = { Text("sec") }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            OutlinedTextField(
                                r.pct, { v -> rows[i] = r.copy(pct = v.filter { it.isDigit() || it == '.' || it == ',' }.take(5)) },
                                label = { Text("% FTP") }, singleLine = true, modifier = Modifier.weight(1.2f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { rows.add(i, rows.removeAt(i - 1)) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                            IconButton(onClick = { rows.add(i + 1, rows.removeAt(i)) }, enabled = i < rows.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                            IconButton(onClick = { rows.add(i + 1, r.copy(key = nextKey++)) }) { Icon(Icons.Filled.ContentCopy, "Copy block") }
                            IconButton(onClick = { rows.removeAt(i) }, enabled = rows.size > 1) { Icon(Icons.Filled.Delete, "Remove block") }
                        }
                    }
                }
            }
            item {
                TextButton(onClick = { rows.add(EditStep(nextKey++, "5", "0", "55")) }) {
                    Icon(Icons.Filled.Add, null); Text(" Add a block")
                }
            }
        }
    }

    if (showSaveAs) {
        var name by remember { mutableStateOf(if (custom) workout.name else "${workout.name} (mine)") }
        AlertDialog(
            onDismissRequest = { showSaveAs = false },
            title = { Text("Save as a new workout") },
            text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && valid, onClick = {
                    val w = Workout(CustomWorkouts.newId(), name.trim(), CustomWorkouts.difficultyOf(steps), steps)
                    CustomWorkouts.save(w); showSaveAs = false; onSaved(w)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveAs = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${workout.name}?") },
        text = { Text("This removes the workout from your list.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; CustomWorkouts.delete(workout.id); onClose() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
    )
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Leave without saving?") },
        text = { Text("Your changes to this session will be lost.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; onClose() }) { Text("Leave") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } },
    )
}
