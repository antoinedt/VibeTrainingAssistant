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


/** Read-only view of one finished gym session, opened from the Calendar. */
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

