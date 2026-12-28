package com.vibetraining.assistant.gym.ui.screens

import com.vibetraining.assistant.gym.data.ExerciseDay
import com.vibetraining.assistant.gym.data.StrengthProgress
import com.vibetraining.assistant.gym.data.Suggestion
import com.vibetraining.assistant.ui.components.PainPicker
import android.app.Activity
import android.view.WindowManager
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.FitText
import com.vibetraining.assistant.ui.components.IconAction
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.SaveFolderInfo
import com.vibetraining.assistant.gym.ui.ActiveWorkoutState
import com.vibetraining.assistant.gym.ui.WorkoutPhase
import com.vibetraining.assistant.gym.ui.theme.AmberWarning
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.CyanAccent
import com.vibetraining.assistant.gym.ui.theme.CyanContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldSuccess
import com.vibetraining.assistant.gym.ui.theme.ObsidianBg
import com.vibetraining.assistant.gym.ui.theme.OnAccent
import com.vibetraining.assistant.gym.ui.theme.OnCyan
import com.vibetraining.assistant.gym.ui.theme.RoseDanger
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.SlateSurface
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary

@Composable
fun ActiveWorkoutScreen(
    state: ActiveWorkoutState,
    saveFolder: SaveFolderInfo?,
    onToggleWorkoutPause: () -> Unit,
    onWeightInputChanged: (String) -> Unit,
    onAdjustWeight: (Double) -> Unit,
    onAdjustReps: (Int) -> Unit,
    onToggleExerciseTimer: () -> Unit,
    onResetExerciseTimer: () -> Unit,
    onCompleteSet: () -> Unit,
    onSkipExercise: () -> Unit,
    onTogglePauseTimer: () -> Unit,
    onAdjustPauseSeconds: (Int) -> Unit,
    onSkipPause: () -> Unit,
    onFinishEarlyAndSave: () -> Unit,
    onDiscardWorkout: () -> Unit,
    onUpdateNotes: (String) -> Unit,
    onUpdatePain: (Map<String, Int>) -> Unit,
    suggestion: Suggestion?,
    lastTime: ExerciseDay?,
    onExportJsonAs: (CompletedSession) -> Unit,
    onCloseToCalendar: () -> Unit,
    onCloseDone: () -> Unit
) {
    // Keep screen awake while training
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var showExitDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            if (state.phase != WorkoutPhase.SUMMARY) {
                ActiveWorkoutTopBar(
                    sessionName = state.template.name,
                    elapsedSeconds = state.elapsedSeconds,
                    isPaused = state.isWorkoutPaused,
                    progress = if (state.totalSetsInSession > 0) {
                        state.completedSetsCount.toFloat() / state.totalSetsInSession.toFloat()
                    } else 0f,
                    onTogglePause = onToggleWorkoutPause,
                    onExitClick = { showExitDialog = true }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.phase) {
                WorkoutPhase.EXERCISE -> ExercisePhaseContent(
                    state = state,
                    onWeightInputChanged = onWeightInputChanged,
                    onAdjustWeight = onAdjustWeight,
                    onAdjustReps = onAdjustReps,
                    onToggleExerciseTimer = onToggleExerciseTimer,
                    onResetExerciseTimer = onResetExerciseTimer,
                    onCompleteSet = onCompleteSet,
                    onSkipExercise = onSkipExercise,
                    suggestion = suggestion,
                    lastTime = lastTime
                )

                WorkoutPhase.REST_BETWEEN_SETS,
                WorkoutPhase.PAUSE_BETWEEN_EXERCISES -> PausePhaseContent(
                    state = state,
                    onTogglePauseTimer = onTogglePauseTimer,
                    onAdjustPauseSeconds = onAdjustPauseSeconds,
                    onSkipPause = onSkipPause
                )

                WorkoutPhase.SUMMARY -> SummaryPhaseContent(
                    state = state,
                    saveFolder = saveFolder,
                    onUpdateNotes = onUpdateNotes,
                    onUpdatePain = onUpdatePain,
                    onExportJsonAs = onExportJsonAs,
                    onCloseToCalendar = onCloseToCalendar,
                    onCloseDone = onCloseDone
                )
            }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = SlateCard,
            title = { Text("End workout?") },
            text = {
                Text(
                    if (state.completedSetsCount > 0) {
                        "${state.completedSetsCount} " + (if (state.completedSetsCount == 1) "set" else "sets") + " done. Save to your calendar or discard?"
                    } else {
                        "No sets done yet. Discard this workout?"
                    }
                )
            },
            confirmButton = {
                if (state.completedSetsCount > 0) {
                    TextButton(
                        onClick = {
                            showExitDialog = false
                            onFinishEarlyAndSave()
                        }
                    ) {
                        Text("Save", color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showExitDialog = false }) {
                        Text("Keep going", color = TextSecondary)
                    }
                    TextButton(
                        onClick = {
                            showExitDialog = false
                            onDiscardWorkout()
                        }
                    ) {
                        Text("Discard", color = RoseDanger, fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }
}

@Composable
private fun ActiveWorkoutTopBar(
    sessionName: String,
    elapsedSeconds: Int,
    isPaused: Boolean,
    progress: Float,
    onTogglePause: () -> Unit,
    onExitClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateSurface)
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onExitClick) {
                Icon(Icons.Rounded.Close, contentDescription = "End workout", tint = TextPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = sessionName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (isPaused) AmberWarning else CyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = GymFormatters.formatDuration(elapsedSeconds) + if (isPaused) " • PAUSED" else "",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        color = if (isPaused) AmberWarning else CyanAccent
                    )
                }
            }
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier
                    .background(SlateElevated, CircleShape)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (isPaused) "Resume" else "Pause",
                    tint = if (isPaused) EmeraldSuccess else TextPrimary
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = CoralPrimary,
            trackColor = SlateElevated
        )
    }
}

@Composable
private fun ExercisePhaseContent(
    state: ActiveWorkoutState,
    onWeightInputChanged: (String) -> Unit,
    onAdjustWeight: (Double) -> Unit,
    onAdjustReps: (Int) -> Unit,
    onToggleExerciseTimer: () -> Unit,
    onResetExerciseTimer: () -> Unit,
    onCompleteSet: () -> Unit,
    onSkipExercise: () -> Unit,
    suggestion: Suggestion?,
    lastTime: ExerciseDay?
) {
    val cfg = state.currentConfig ?: return
    val ex = state.currentExercise
    var showInstructions by remember(state.currentExerciseIndex) { mutableStateOf(false) }
    val completedForThisEx = state.completedSetsByExercise[state.currentExerciseIndex].orEmpty()

    val infoPane: @Composable ColumnScope.() -> Unit = {
        // Progress badges & Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricPill(
                text = "${state.currentExerciseIndex + 1} / ${state.template.exercises.size}",
                bg = SlateCard,
                fg = TextSecondary,
                icon = Icons.Rounded.FitnessCenter,
                iconLabel = "Exercise"
            )
            MetricPill(
                text = "Set ${state.currentSetNumber} / ${cfg.sets}",
                bg = CoralContainer,
                fg = CoralPrimary
            )
        }

        Column {
            Text(
                text = ex?.name ?: cfg.exerciseId,
                style = MaterialTheme.typography.headlineMedium
            )
            if (ex != null) {
                Text(
                    text = "${ex.muscleGroup.displayName} • ${ex.equipment}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoralPrimary
                )
            }
        }

        // Exercise instructional image
        if (ex != null) {
            Image(
                painter = painterResource(id = ex.imageRes),
                contentDescription = ex.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            )

            // Expandable quick form instructions
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showInstructions = !showInstructions }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Form tips", style = MaterialTheme.typography.labelLarge, color = CyanAccent)
                        Icon(
                            imageVector = if (showInstructions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = CyanAccent
                        )
                    }
                    if (showInstructions) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ex.instructions.forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }

    }

    val controlPane: @Composable ColumnScope.() -> Unit = {
        // Weight input card for weighted exercises
        if (ex?.usesWeight == true) {
            val step = state.template.weightUnit.step
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CoralPrimary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Weight", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustWeight(-step) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("-${GymFormatters.formatWeight(step)}", fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        OutlinedTextField(
                            value = state.currentWeightInput,
                            onValueChange = onWeightInputChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                textAlign = TextAlign.Center,
                                fontFamily = FontFamily.Monospace
                            ),
                            suffix = { Text(state.template.weightUnit.label, color = TextSecondary) },
                            placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CoralPrimary,
                                unfocusedBorderColor = BorderSubtle
                            )
                        )
                        OutlinedButton(
                            onClick = { onAdjustWeight(step) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("+${GymFormatters.formatWeight(step)}", fontWeight = FontWeight.Bold, color = CoralPrimary)
                        }
                    }
                    if (lastTime != null) {
                        Text(
                            "Last time: ${StrengthProgress.setsLine(lastTime)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    if (suggestion != null) {
                        val w = GymFormatters.formatWeight(suggestion.weight)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Suggested: $w ${suggestion.unit.label}. ${suggestion.reason}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.currentWeightInput.toDoubleOrNull() != suggestion.weight) {
                                TextButton(onClick = { onWeightInputChanged(w) }) { Text("Use $w", color = CyanAccent) }
                            }
                        }
                    }
                }
            }
        }

        // Timed exercise countdown OR Reps counter
        if (cfg.isTimed) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularTimerRing(
                        remainingSeconds = state.exerciseTimerRemaining,
                        totalSeconds = state.exerciseTimerTotal.coerceAtLeast(1),
                        accentColor = CoralPrimary,
                        sizeDp = 156
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconAction(Icons.Rounded.Refresh, "Reset timer", onResetExerciseTimer)
                        Button(
                            onClick = onToggleExerciseTimer,
                            shape = CircleShape,
                            modifier = Modifier.size(64.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isExerciseTimerRunning) AmberWarning else CyanAccent,
                                contentColor = OnCyan
                            )
                        ) {
                            Icon(
                                if (state.isExerciseTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isExerciseTimerRunning) "Pause timer" else "Start timer",
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Reps", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconButton(
                            onClick = { onAdjustReps(-1) },
                            modifier = Modifier
                                .size(40.dp)
                                .background(SlateElevated, CircleShape)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease reps", tint = TextPrimary)
                        }
                        Text(
                            text = "${state.currentReps}",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace)
                        )
                        IconButton(
                            onClick = { onAdjustReps(1) },
                            modifier = Modifier
                                .size(40.dp)
                                .background(CoralContainer, CircleShape)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase reps", tint = CoralPrimary)
                        }
                    }
                }
            }
        }

        // Primary CTA: Complete Set
        Button(
            onClick = onCompleteSet,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CoralPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            FitText(
                text = if (state.currentSetNumber < cfg.sets) {
                    "SET DONE"
                } else if (state.currentExerciseIndex < state.template.exercises.lastIndex) {
                    "NEXT EXERCISE"
                } else {
                    "FINISH WORKOUT"
                },
                style = MaterialTheme.typography.titleMedium,
                maxFontSize = 22.sp,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        // Already completed sets for this exercise
        if (completedForThisEx.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Done", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                completedForThisEx.forEach { set ->
                    val label = buildString {
                        append("Set ${set.setNumber}: ")
                        if (set.weight != null) {
                            append("${GymFormatters.formatWeight(set.weight)} ${set.weightUnit ?: state.template.weightUnit.label} × ")
                        }
                        if (set.reps != null) append("${set.reps} reps")
                        if (set.durationSeconds != null) append(GymFormatters.formatDurationShort(set.durationSeconds))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateCard, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }

        TextButton(
            onClick = onSkipExercise,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = TextMuted)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Skip exercise", color = TextMuted)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) {
            // Landscape: picture and form tips on the left, the controls on the right.
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = infoPane
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = controlPane
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                infoPane()
                controlPane()
            }
        }
    }
}

@Composable
private fun PausePhaseContent(
    state: ActiveWorkoutState,
    onTogglePauseTimer: () -> Unit,
    onAdjustPauseSeconds: (Int) -> Unit,
    onSkipPause: () -> Unit
) {
    val isBetweenExercises = state.phase == WorkoutPhase.PAUSE_BETWEEN_EXERCISES
    val upNextExercise = if (isBetweenExercises) state.nextExercise else state.currentExercise
    val upNextConfig = if (isBetweenExercises) state.nextConfig else state.currentConfig
    val upNextLabel = if (isBetweenExercises) {
        "${state.currentExerciseIndex + 2} / ${state.template.exercises.size}"
    } else {
        "Set ${state.currentSetNumber + 1} / ${state.currentConfig?.sets ?: 1}"
    }

    val timerPane: @Composable ColumnScope.() -> Unit = {
        MetricPill(
            text = if (isBetweenExercises) "NEXT EXERCISE" else "REST",
            bg = CyanContainer,
            fg = CyanAccent
        )


        CircularTimerRing(
            remainingSeconds = state.pauseRemainingSeconds,
            totalSeconds = state.pauseTotalSeconds.coerceAtLeast(1),
            accentColor = CyanAccent,
            sizeDp = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 170 else 220
        )

        // -15s / Pause-Resume / +15s
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onAdjustPauseSeconds(-15) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("-15s", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            IconAction(
                icon = if (state.isPauseTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (state.isPauseTimerRunning) "Pause rest" else "Resume rest",
                onClick = onTogglePauseTimer
            )
            OutlinedButton(
                onClick = { onAdjustPauseSeconds(15) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("+15s", fontWeight = FontWeight.Bold, color = CyanAccent)
            }
        }

    }

    val nextPane: @Composable ColumnScope.() -> Unit = {
        // Up Next preview card
        if (upNextExercise != null && upNextConfig != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = upNextExercise.imageRes),
                        contentDescription = upNextExercise.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 84.dp, height = 63.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("UP NEXT · $upNextLabel", style = MaterialTheme.typography.labelMedium, color = CyanAccent)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(upNextExercise.name, style = MaterialTheme.typography.titleMedium)
                        val info = buildString {
                            if (upNextConfig.isTimed) {
                                append("${upNextConfig.sets} × ${GymFormatters.formatDurationShort(upNextConfig.durationSeconds)}")
                            } else {
                                append("${upNextConfig.sets} × ${upNextConfig.reps} reps")
                            }
                            if (upNextExercise.usesWeight && upNextConfig.targetWeight != null) {
                                append(" • ${GymFormatters.formatWeight(upNextConfig.targetWeight)} ${state.template.weightUnit.label}")
                            }
                        }
                        Text(info, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        Button(
            onClick = onSkipPause,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CyanAccent,
                contentColor = OnCyan
            )
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("SKIP REST", style = MaterialTheme.typography.titleMedium, color = OnCyan, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) {
            // Landscape: the timer on the left, what's next and Skip on the right.
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    content = timerPane
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    content = nextPane
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                timerPane()
                nextPane()
            }
        }
    }
}

@Composable
private fun CircularTimerRing(
    remainingSeconds: Int,
    totalSeconds: Int,
    accentColor: Color,
    sizeDp: Int
) {
    val progress = (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            drawArc(
                color = SlateElevated,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = GymFormatters.formatDuration(remainingSeconds),
                fontSize = (sizeDp * 0.21f).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = TextPrimary
            )
            Text(
                text = "remaining",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun SummaryPhaseContent(
    state: ActiveWorkoutState,
    saveFolder: SaveFolderInfo?,
    onUpdateNotes: (String) -> Unit,
    onUpdatePain: (Map<String, Int>) -> Unit,
    onExportJsonAs: (CompletedSession) -> Unit,
    onCloseToCalendar: () -> Unit,
    onCloseDone: () -> Unit
) {
    val session = state.finishedSession ?: return
    val saveResult = state.saveResult
    var notesText by remember(session.id) { mutableStateOf(session.notes) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = EmeraldSuccess,
                modifier = Modifier.size(36.dp)
            )
            Column {
                Text("Workout done", style = MaterialTheme.typography.headlineLarge)
                Text("${session.sessionName} • ${session.date}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Stats Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryStatCard("Duration", GymFormatters.formatDuration(session.durationSeconds), CyanAccent, Modifier.weight(1f))
            SummaryStatCard("Sets", "${session.exercises.sumOf { it.sets.size }}", CoralPrimary, Modifier.weight(1f))
            SummaryStatCard(
                "Volume",
                "${GymFormatters.formatWeight(session.totalVolume)} ${session.weightUnit}",
                EmeraldSuccess,
                Modifier.weight(1.2f)
            )
        }

        // JSON File Save Location Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (saveResult?.savedToUserFolder == true) EmeraldSuccess.copy(alpha = 0.5f) else CyanAccent.copy(alpha = 0.45f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val saved = saveResult?.savedToUserFolder == true
                    Icon(
                        if (saved) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (saved) EmeraldSuccess else AmberWarning
                    )
                    Text(
                        text = if (saved) "Saved" else (saveResult?.errorMessage ?: "Not saved yet"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (saved) EmeraldSuccess else AmberWarning,
                        modifier = Modifier.weight(1f)
                    )
                    IconAction(Icons.Rounded.SaveAs, "Save a copy as…", { onExportJsonAs(session) }, tint = CoralPrimary)
                }
            }
        }

        PainPicker(state.pain, onChange = onUpdatePain)

        // Optional notes
        OutlinedTextField(
            value = notesText,
            onValueChange = {
                notesText = it
                onUpdateNotes(it)
            },
            label = { Text("Notes") },
            placeholder = { Text("How did the session feel? Any PRs?") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CoralPrimary,
                unfocusedBorderColor = BorderSubtle
            )
        )

        // Recorded exercises & weights breakdown
        Text("Exercises", style = MaterialTheme.typography.titleLarge)
        session.exercises.forEach { exLog ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(exLog.exerciseName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        MetricPill(
                            text = "",
                            bg = if (exLog.usesWeight) CoralContainer else SlateElevated,
                            fg = if (exLog.usesWeight) CoralPrimary else TextSecondary,
                            icon = if (exLog.usesWeight) Icons.Rounded.FitnessCenter else Icons.Rounded.AccessibilityNew,
                            iconLabel = if (exLog.usesWeight) "Weighted" else "Bodyweight"
                        )
                    }
                    exLog.sets.forEach { set ->
                        val setLine = buildString {
                            append("Set ${set.setNumber}: ")
                            if (exLog.usesWeight && set.weight != null) {
                                append("${GymFormatters.formatWeight(set.weight)} ${set.weightUnit ?: session.weightUnit}  ×  ")
                            }
                            if (set.reps != null) append("${set.reps} reps")
                            if (set.durationSeconds != null) append(GymFormatters.formatDurationShort(set.durationSeconds))
                        }
                        Text(setLine, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconAction(Icons.Rounded.CalendarMonth, "Open calendar", onCloseToCalendar, tint = CyanAccent)
            PrimaryButton("Done", onClick = onCloseDone, modifier = Modifier.weight(1f), icon = Icons.Rounded.Check)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SummaryStatCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.border(1.dp, BorderSubtle, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
