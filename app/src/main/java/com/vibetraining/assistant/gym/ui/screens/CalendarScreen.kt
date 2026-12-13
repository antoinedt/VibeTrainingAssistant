package com.vibetraining.assistant.gym.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.GymJson
import com.vibetraining.assistant.gym.data.SaveFolderInfo
import com.vibetraining.assistant.gym.ui.theme.AmberContainer
import com.vibetraining.assistant.gym.ui.theme.AmberWarning
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.CyanAccent
import com.vibetraining.assistant.gym.ui.theme.CyanContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldSuccess
import com.vibetraining.assistant.gym.ui.theme.ObsidianBg
import com.vibetraining.assistant.gym.ui.theme.OnAccent
import com.vibetraining.assistant.gym.ui.theme.RoseDanger
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.SlateSurface
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private enum class CalendarViewMode {
    CALENDAR,
    ALL_TRAININGS
}

@Composable
fun CalendarScreen(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    completedSessions: List<CompletedSession>,
    saveFolder: SaveFolderInfo?,
    onSelectDate: (LocalDate) -> Unit,
    onChangeMonth: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onSelectSaveFolder: () -> Unit,
    onReloadFromFolder: () -> Unit,
    onImportJson: () -> Unit,
    onExportSessionJson: (CompletedSession) -> Unit,
    onDeleteSession: (CompletedSession) -> Unit
) {
    var viewMode by remember { mutableStateOf(CalendarViewMode.CALENDAR) }
    var viewingSession by remember { mutableStateOf<CompletedSession?>(null) }
    var inspectingJsonSession by remember { mutableStateOf<CompletedSession?>(null) }
    var deletingSession by remember { mutableStateOf<CompletedSession?>(null) }

    val sessionsByDate = remember(completedSessions) {
        completedSessions.groupBy { it.date }
    }
    val selectedDateKey = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }
    val selectedDaySessions = sessionsByDate[selectedDateKey].orEmpty()

    val monthPrefix = remember(displayedMonth) {
        displayedMonth.format(DateTimeFormatter.ofPattern("yyyy-MM", Locale.US))
    }
    val monthSessions = remember(completedSessions, monthPrefix) {
        completedSessions.filter { it.date.startsWith(monthPrefix) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Training Calendar", style = MaterialTheme.typography.headlineLarge)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${completedSessions.size} completed training(s) in your folder",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                IconButton(
                    onClick = onReloadFromFolder,
                    modifier = Modifier
                        .background(SlateSurface, CircleShape)
                        .border(1.dp, BorderSubtle, CircleShape)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload from folder", tint = CyanAccent)
                }
            }
        }

        // Calendar vs All Trainings Done toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                val calSelected = viewMode == CalendarViewMode.CALENDAR
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (calSelected) CoralPrimary else SlateSurface)
                        .clickable { viewMode = CalendarViewMode.CALENDAR }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Calendar View",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (calSelected) OnAccent else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (!calSelected) CyanAccent else SlateSurface)
                        .clickable { viewMode = CalendarViewMode.ALL_TRAININGS }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Trainings Done (${completedSessions.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (!calSelected) OnAccent else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // User-selected JSON Save Folder Bar
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (saveFolder != null) EmeraldSuccess.copy(alpha = 0.4f) else AmberWarning.copy(alpha = 0.55f),
                        RoundedCornerShape(16.dp)
                    ),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text("VibeGym Data Folder (All JSON Files)", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (saveFolder != null) {
                                "${saveFolder.displayLabel} (templates, settings & trainings/)"
                            } else {
                                "No folder selected — choose a folder to store and view your trainings. Nothing is saved inside the app."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (saveFolder != null) EmeraldSuccess else AmberWarning
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSelectSaveFolder,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanContainer,
                                contentColor = CyanAccent
                            )
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (saveFolder == null) "Select Folder" else "Change Folder",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onImportJson,
                            enabled = saveFolder != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (viewMode == CalendarViewMode.CALENDAR) {
            // Monthly Calendar Grid Card
            item {
                MonthlyCalendarCard(
                    displayedMonth = displayedMonth,
                    selectedDate = selectedDate,
                    sessionsByDate = sessionsByDate,
                    onSelectDate = onSelectDate,
                    onChangeMonth = onChangeMonth,
                    onJumpToToday = onJumpToToday
                )
            }

            // Monthly Stats Strip
            item {
                val totalSecs = monthSessions.sumOf { it.durationSeconds }
                val totalVol = monthSessions.sumOf { it.totalVolume }
                val unitLabel = monthSessions.firstOrNull()?.weightUnit ?: "kg"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalendarMonthStat("Workouts", "${monthSessions.size}", CoralPrimary, Modifier.weight(1f))
                    CalendarMonthStat("Time", GymFormatters.formatDurationShort(totalSecs), CyanAccent, Modifier.weight(1f))
                    CalendarMonthStat("Volume", "${GymFormatters.formatWeight(totalVol)} $unitLabel", EmeraldSuccess, Modifier.weight(1.2f))
                }
            }

            // Selected day header
            item {
                val formattedDay = remember(selectedDate) {
                    selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formattedDay, style = MaterialTheme.typography.titleLarge)
                    MetricPill(
                        text = "${selectedDaySessions.size} training(s)",
                        bg = if (selectedDaySessions.isNotEmpty()) CoralContainer else SlateElevated,
                        fg = if (selectedDaySessions.isNotEmpty()) CoralPrimary else TextMuted
                    )
                }
            }

            if (selectedDaySessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No trainings logged on this date", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                            Text(
                                text = if (completedSessions.isNotEmpty()) {
                                    "Tap a highlighted day on the calendar or switch to \"Trainings Done (${completedSessions.size})\" above."
                                } else {
                                    "Complete a training session or import a JSON file to see it here."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(selectedDaySessions, key = { it.id }) { session ->
                    CompletedSessionCard(
                        session = session,
                        showDateBadge = false,
                        onViewDetails = { viewingSession = session },
                        onExportJson = { onExportSessionJson(session) },
                        onViewJson = { inspectingJsonSession = session },
                        onDelete = { deletingSession = session }
                    )
                }
            }
        } else {
            // All Trainings Done Mode
            if (completedSessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No Trainings Done Yet", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Finished workouts saved in your selected folder will appear here for viewing or deleting.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(completedSessions, key = { it.id }) { session ->
                    CompletedSessionCard(
                        session = session,
                        showDateBadge = true,
                        onViewDetails = { viewingSession = session },
                        onExportJson = { onExportSessionJson(session) },
                        onViewJson = { inspectingJsonSession = session },
                        onDelete = { deletingSession = session }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // Full Completed Training Detail Modal
    viewingSession?.let { session ->
        CompletedTrainingDetailDialog(
            session = session,
            onDismiss = { viewingSession = null },
            onViewJson = {
                viewingSession = null
                inspectingJsonSession = session
            },
            onExportJson = { onExportSessionJson(session) },
            onDelete = {
                viewingSession = null
                deletingSession = session
            }
        )
    }

    inspectingJsonSession?.let { session ->
        val jsonContent = remember(session) { GymJson.encodeSession(session) }
        AlertDialog(
            onDismissRequest = { inspectingJsonSession = null },
            containerColor = SlateSurface,
            title = {
                Column {
                    Text("Training JSON Preview", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = session.savedFileName ?: GymFormatters.suggestedJsonFileName(session),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
                    )
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(ObsidianBg, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = jsonContent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        inspectingJsonSession = null
                        onExportSessionJson(session)
                    }
                ) {
                    Text("Save Copy As...", color = CoralPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingJsonSession = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    deletingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            containerColor = SlateSurface,
            title = { Text("Delete Completed Training?") },
            text = {
                Text(
                    "Permanently delete \"${session.sessionName}\" (${session.date}) and remove its JSON file (${session.savedFileName ?: "workout.json"}) from your storage folder?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(session)
                        deletingSession = null
                    }
                ) {
                    Text("Delete", color = RoseDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

/**
 * The gym's own detail view for one finished session (details, JSON preview, delete),
 * opened from the app-wide Calendar. Calls [onDismiss] once every dialog is closed.
 */
@Composable
fun GymSessionViewer(
    session: CompletedSession,
    onDismiss: () -> Unit,
    onExportSessionJson: (CompletedSession) -> Unit,
    onDeleteSession: (CompletedSession) -> Unit
) {
    var viewingSession by remember(session.id) { mutableStateOf<CompletedSession?>(session) }
    var inspectingJsonSession by remember(session.id) { mutableStateOf<CompletedSession?>(null) }
    var deletingSession by remember(session.id) { mutableStateOf<CompletedSession?>(null) }
    LaunchedEffect(viewingSession, inspectingJsonSession, deletingSession) {
        if (viewingSession == null && inspectingJsonSession == null && deletingSession == null) onDismiss()
    }

    // Full Completed Training Detail Modal
    viewingSession?.let { session ->
        CompletedTrainingDetailDialog(
            session = session,
            onDismiss = { viewingSession = null },
            onViewJson = {
                viewingSession = null
                inspectingJsonSession = session
            },
            onExportJson = { onExportSessionJson(session) },
            onDelete = {
                viewingSession = null
                deletingSession = session
            }
        )
    }

    inspectingJsonSession?.let { session ->
        val jsonContent = remember(session) { GymJson.encodeSession(session) }
        AlertDialog(
            onDismissRequest = { inspectingJsonSession = null },
            containerColor = SlateSurface,
            title = {
                Column {
                    Text("Training JSON Preview", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = session.savedFileName ?: GymFormatters.suggestedJsonFileName(session),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
                    )
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(ObsidianBg, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = jsonContent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        inspectingJsonSession = null
                        onExportSessionJson(session)
                    }
                ) {
                    Text("Save Copy As...", color = CoralPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingJsonSession = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    deletingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            containerColor = SlateSurface,
            title = { Text("Delete Completed Training?") },
            text = {
                Text(
                    "Permanently delete \"${session.sessionName}\" (${session.date}) and remove its JSON file (${session.savedFileName ?: "workout.json"}) from your storage folder?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(session)
                        deletingSession = null
                    }
                ) {
                    Text("Delete", color = RoseDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}


@Composable
private fun CompletedTrainingDetailDialog(
    session: CompletedSession,
    onDismiss: () -> Unit,
    onViewJson: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit
) {
    val timeLabel = remember(session.completedAt) {
        session.completedAt.substringAfter("T", "").take(5)
    }
    val totalSets = remember(session) { session.exercises.sumOf { it.sets.size } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MetricPill(
                            text = "${session.date}" + if (timeLabel.isNotBlank()) " • $timeLabel" else "",
                            bg = CyanContainer,
                            fg = CyanAccent
                        )
                        Text(session.sessionName, style = MaterialTheme.typography.headlineMedium)
                        if (!session.savedFileName.isNullOrBlank()) {
                            Text(
                                text = session.savedFileName,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalendarMonthStat("Duration", GymFormatters.formatDuration(session.durationSeconds), CyanAccent, Modifier.weight(1f))
                            CalendarMonthStat("Sets", "$totalSets", CoralPrimary, Modifier.weight(0.85f))
                            CalendarMonthStat("Volume", "${GymFormatters.formatWeight(session.totalVolume)} ${session.weightUnit}", EmeraldSuccess, Modifier.weight(1.2f))
                        }
                    }

                    if (session.notes.isNotBlank()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateElevated),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Notes", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(session.notes, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                }
                            }
                        }
                    }

                    item {
                        Text("Exercises Performed", style = MaterialTheme.typography.titleLarge)
                    }

                    items(session.exercises) { ex ->
                        val catalogEx = ExerciseCatalog.findById(ex.exerciseId)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateElevated),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (catalogEx != null) {
                                        Image(
                                            painter = painterResource(id = catalogEx.imageRes),
                                            contentDescription = ex.exerciseName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 64.dp, height = 46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ex.exerciseName, style = MaterialTheme.typography.titleMedium)
                                        Text(ex.muscleGroup, style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                    }
                                    if (ex.usesWeight) {
                                        val top = ex.sets.mapNotNull { it.weight }.maxOrNull()
                                        if (top != null) {
                                            MetricPill(
                                                text = "Max ${GymFormatters.formatWeight(top)} ${ex.sets.firstOrNull()?.weightUnit ?: session.weightUnit}",
                                                bg = CoralContainer,
                                                fg = CoralPrimary
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = BorderSubtle)
                                ex.sets.forEach { set ->
                                    val detail = buildString {
                                        append("Set ${set.setNumber}: ")
                                        if (ex.usesWeight && set.weight != null) {
                                            append("${GymFormatters.formatWeight(set.weight)} ${set.weightUnit ?: session.weightUnit}  ×  ")
                                        }
                                        if (set.reps != null) append("${set.reps} reps")
                                        if (set.durationSeconds != null) append(GymFormatters.formatDurationShort(set.durationSeconds))
                                    }
                                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onViewJson,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View JSON", color = CyanAccent, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onExportJson,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.SaveAs, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Copy", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = onDelete,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoseDanger,
                            contentColor = OnAccent
                        )
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Training", color = OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    sessionsByDate: Map<String, List<CompletedSession>>,
    onSelectDate: (LocalDate) -> Unit,
    onChangeMonth: (Long) -> Unit,
    onJumpToToday: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val monthTitle = remember(displayedMonth) {
        "${displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.US)} ${displayedMonth.year}"
    }
    val firstOfMonth = displayedMonth.atDay(1)
    val leadingBlanks = (firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
    val rows = totalCells / 7

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onChangeMonth(-1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", tint = TextPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(monthTitle, style = MaterialTheme.typography.titleLarge)
                    Surface(
                        onClick = onJumpToToday,
                        color = SlateElevated,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "Today",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(onClick = { onChangeMonth(1) }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", tint = TextPrimary)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                }
            }

            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val dayNum = cellIndex - leadingBlanks + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayNum)
                            val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            val count = sessionsByDate[key]?.size ?: 0
                            val isSelected = date == selectedDate
                            val isToday = date == today

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isSelected -> CoralPrimary
                                            count > 0 -> CoralContainer
                                            else -> SlateElevated.copy(alpha = 0.55f)
                                        }
                                    )
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(1.5.dp, CyanAccent, RoundedCornerShape(10.dp))
                                        } else Modifier
                                    )
                                    .clickable { onSelectDate(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$dayNum",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) OnAccent else TextPrimary,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (count > 0) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .background(
                                                    if (isSelected) OnAccent else EmeraldSuccess,
                                                    CircleShape
                                                )
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarMonthStat(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.border(1.dp, BorderSubtle, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Spacer(modifier = Modifier.height(3.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CompletedSessionCard(
    session: CompletedSession,
    showDateBadge: Boolean,
    onViewDetails: () -> Unit,
    onExportJson: () -> Unit,
    onViewJson: () -> Unit,
    onDelete: () -> Unit
) {
    val timeLabel = remember(session.completedAt) {
        session.completedAt.substringAfter("T", "").take(5)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onViewDetails),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (showDateBadge) {
                        MetricPill(text = session.date, bg = CyanContainer, fg = CyanAccent)
                    }
                    Text(session.sessionName, style = MaterialTheme.typography.titleLarge)
                    val meta = buildString {
                        if (timeLabel.isNotBlank()) append("$timeLabel • ")
                        append(GymFormatters.formatDuration(session.durationSeconds))
                        append(" • ${session.exercises.size} ex")
                        if (session.totalVolume > 0.0) {
                            append(" • ${GymFormatters.formatWeight(session.totalVolume)} ${session.weightUnit}")
                        }
                    }
                    Text(meta, style = MaterialTheme.typography.bodyMedium, color = CyanAccent, fontWeight = FontWeight.Medium)
                }
                IconButton(onClick = onViewJson, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Code, contentDescription = "View JSON", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }

            if (!session.savedFileName.isNullOrBlank()) {
                Text(
                    text = "File: ${session.savedFileName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact summary of exercises & top weights
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                session.exercises.take(4).forEach { ex ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateElevated, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ex.exerciseName} (${ex.sets.size} sets)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (ex.usesWeight) {
                            val maxW = ex.sets.mapNotNull { it.weight }.maxOrNull()
                            if (maxW != null) {
                                Text(
                                    text = "${GymFormatters.formatWeight(maxW)} ${ex.sets.firstOrNull()?.weightUnit ?: session.weightUnit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CoralPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                if (session.exercises.size > 4) {
                    Text(
                        text = "+ ${session.exercises.size - 4} more exercise(s) — tap View for full log",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                }
            }

            // Explicit View / Export / Delete row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onViewDetails,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralContainer,
                        contentColor = CoralPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("View", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(17.dp), tint = TextPrimary)
                }
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp), tint = RoseDanger)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = RoseDanger, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
