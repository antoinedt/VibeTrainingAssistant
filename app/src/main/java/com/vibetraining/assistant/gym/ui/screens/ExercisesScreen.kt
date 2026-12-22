package com.vibetraining.assistant.gym.ui.screens

import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.theme.SectionLabel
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibetraining.assistant.gym.data.Equipment
import com.vibetraining.assistant.gym.data.Exercise
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.MuscleGroup
import com.vibetraining.assistant.gym.ui.theme.AmberContainer
import com.vibetraining.assistant.gym.ui.theme.AmberWarning
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.CyanAccent
import com.vibetraining.assistant.gym.ui.theme.CyanContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldSuccess
import com.vibetraining.assistant.gym.ui.theme.OnAccent
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.SlateSurface
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary

@Composable
fun ExercisesScreen(
    accessibleEquipment: Set<Equipment>,
    onlyMyEquipment: Boolean,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    lastWeightProvider: (String) -> Pair<Double, String>?
) {
    var searchQuery by remember { mutableStateOf("") }
    var enabledMuscles by remember { mutableStateOf(MuscleGroup.entries.toSet()) }
    var runnerOnly by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var inspectedExercise by remember { mutableStateOf<Exercise?>(null) }

    val allMusclesEnabled = enabledMuscles.size == MuscleGroup.entries.size
    val isFiltered = !allMusclesEnabled || runnerOnly

    val matchingEquipmentTotal = remember(accessibleEquipment) {
        ExerciseCatalog.all.count { it.isAccessibleWith(accessibleEquipment) }
    }

    val filtered = remember(searchQuery, enabledMuscles, runnerOnly, accessibleEquipment, onlyMyEquipment) {
        ExerciseCatalog.all.filter { ex ->
            val matchEquip = !onlyMyEquipment || ex.isAccessibleWith(accessibleEquipment)
            val matchRunner = !runnerOnly || ex.runnerFriendly
            val matchGroup = ex.muscleGroup in enabledMuscles
            val matchQuery = searchQuery.isBlank() ||
                ex.name.contains(searchQuery, ignoreCase = true) ||
                ex.equipment.contains(searchQuery, ignoreCase = true) ||
                ex.muscleGroup.displayName.contains(searchQuery, ignoreCase = true)
            matchEquip && matchRunner && matchGroup && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Exercise library")
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${filtered.size} of ${ExerciseCatalog.all.size}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    FilterActionButton(
                        isFiltered = isFiltered,
                        badgeText = when {
                            !allMusclesEnabled -> "${enabledMuscles.size}/${MuscleGroup.entries.size}"
                            runnerOnly -> "Runners"
                            else -> null
                        },
                        onClick = { showFilterDialog = true }
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    placeholder = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CoralPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedContainerColor = SlateSurface,
                        unfocusedContainerColor = SlateSurface
                    )
                )

                // All vs Only My Equipment Segmented Control
                EquipmentFilterToggleBar(
                    allLabel = "All Exercises (${ExerciseCatalog.all.size})",
                    myLabel = "My Equipment ($matchingEquipmentTotal)",
                    onlyMyEquipment = onlyMyEquipment,
                    onSelectOnlyMyEquipment = onToggleOnlyMyEquipment
                )

                if (isFiltered) {
                    val summaryParts = buildList {
                        if (runnerOnly) add("Runner Focus")
                        if (!allMusclesEnabled) {
                            if (enabledMuscles.isEmpty()) add("No muscle groups")
                            else add(enabledMuscles.joinToString(", ") { it.displayName })
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CyanContainer, RoundedCornerShape(10.dp))
                            .border(1.dp, CyanAccent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = summaryParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                enabledMuscles = MuscleGroup.entries.toSet()
                                runnerOnly = false
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Reset", color = CoralPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("No matching exercises", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (onlyMyEquipment) {
                                "Try switching to \"All Exercises\", adjusting Filter toggles, or checking more gear in Settings."
                            } else {
                                "Try clearing your search or enabling more muscle group toggles in Filter."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (onlyMyEquipment) {
                            SecondaryButton("Edit my equipment", onClick = onOpenSettings, icon = Icons.Rounded.Settings)
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { exercise ->
                val lastWeight = lastWeightProvider(exercise.id)
                val missing = exercise.missingEquipment(accessibleEquipment)
                ExerciseLibraryCard(
                    exercise = exercise,
                    lastWeight = lastWeight,
                    missingEquipment = missing,
                    onClick = { inspectedExercise = exercise }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showFilterDialog) {
        ExerciseFilterDialog(
            enabledMuscles = enabledMuscles,
            runnerOnly = runnerOnly,
            onlyMyEquipment = onlyMyEquipment,
            onToggleMuscle = { group, isOn ->
                enabledMuscles = if (isOn) enabledMuscles + group else enabledMuscles - group
            },
            onSelectAllMuscles = { enabledMuscles = MuscleGroup.entries.toSet() },
            onClearAllMuscles = { enabledMuscles = emptySet() },
            onToggleRunnerOnly = { runnerOnly = it },
            onToggleOnlyMyEquipment = onToggleOnlyMyEquipment,
            onDismiss = { showFilterDialog = false }
        )
    }

    inspectedExercise?.let { ex ->
        ExerciseDetailDialog(
            exercise = ex,
            lastWeight = lastWeightProvider(ex.id),
            missingEquipment = ex.missingEquipment(accessibleEquipment),
            onDismiss = { inspectedExercise = null }
        )
    }
}

@Composable
fun ExerciseFilterDialog(
    enabledMuscles: Set<MuscleGroup>,
    runnerOnly: Boolean,
    onlyMyEquipment: Boolean,
    onToggleMuscle: (MuscleGroup, Boolean) -> Unit,
    onSelectAllMuscles: () -> Unit,
    onClearAllMuscles: () -> Unit,
    onToggleRunnerOnly: (Boolean) -> Unit,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 28.dp),
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Filter", style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }

                // Quick focus toggles
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyanContainer)
                            .clickable { onToggleRunnerOnly(!runnerOnly) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Runner focus", style = MaterialTheme.typography.titleMedium, color = CyanAccent)
                            Text("Strength and prehab for running", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = runnerOnly,
                            onCheckedChange = onToggleRunnerOnly,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAccent,
                                checkedTrackColor = CyanAccent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SlateElevated)
                            .clickable { onToggleOnlyMyEquipment(!onlyMyEquipment) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("My gear only", style = MaterialTheme.typography.titleMedium)
                            Text("Only what you can do with your equipment", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = onlyMyEquipment,
                            onCheckedChange = onToggleOnlyMyEquipment,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAccent,
                                checkedTrackColor = CoralPrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Muscles", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onSelectAllMuscles) {
                            Text("All", color = CyanAccent, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onClearAllMuscles) {
                            Text("None", color = TextSecondary)
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MuscleGroup.entries.forEach { group ->
                        val checked = group in enabledMuscles
                        val count = remember(group) { ExerciseCatalog.all.count { it.muscleGroup == group } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (checked) SlateElevated else SlateSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onToggleMuscle(group, !checked) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (checked) TextPrimary else TextMuted
                                )
                                Text(
                                    text = "$count exercises",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { onToggleMuscle(group, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OnAccent,
                                    checkedTrackColor = CoralPrimary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                PrimaryButton("Done", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
            }
        }
    }
}

@Composable
fun EquipmentFilterToggleBar(
    allLabel: String,
    myLabel: String,
    onlyMyEquipment: Boolean,
    onSelectOnlyMyEquipment: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateSurface, RoundedCornerShape(12.dp))
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(if (!onlyMyEquipment) CoralPrimary else SlateSurface)
                .clickable { onSelectOnlyMyEquipment(false) }
                .padding(vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = allLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (!onlyMyEquipment) OnAccent else TextSecondary,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(if (onlyMyEquipment) CyanAccent else SlateSurface)
                .clickable { onSelectOnlyMyEquipment(true) }
                .padding(vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = myLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (onlyMyEquipment) OnAccent else TextSecondary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ExerciseLibraryCard(
    exercise: Exercise,
    lastWeight: Pair<Double, String>?,
    missingEquipment: List<Equipment>,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
            ) {
                Image(
                    painter = painterResource(id = exercise.imageRes),
                    contentDescription = exercise.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetricPill(
                        text = exercise.muscleGroup.displayName,
                        bg = SlateSurface.copy(alpha = 0.94f),
                        fg = TextPrimary
                    )
                    MetricPill(
                        text = "",
                        bg = if (exercise.usesWeight) CoralContainer.copy(alpha = 0.95f) else CyanContainer.copy(alpha = 0.95f),
                        fg = if (exercise.usesWeight) CoralPrimary else CyanAccent,
                        icon = if (exercise.usesWeight) Icons.Rounded.FitnessCenter else Icons.Rounded.AccessibilityNew,
                        iconLabel = if (exercise.usesWeight) "Weighted" else "Bodyweight"
                    )
                    if (exercise.runnerFriendly) {
                        MetricPill(
                            text = "",
                            bg = EmeraldContainer.copy(alpha = 0.95f),
                            fg = EmeraldSuccess,
                            icon = Icons.Rounded.DirectionsRun,
                            iconLabel = "Good for runners"
                        )
                    }
                }
                if (lastWeight != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        color = SlateSurface.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, contentDescription = "Last time", tint = EmeraldSuccess, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${GymFormatters.formatWeight(lastWeight.first)} ${lastWeight.second}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldSuccess,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (missingEquipment.isNotEmpty()) {
                        MetricPill(
                            text = missingEquipment.first().shortName,
                            bg = AmberContainer,
                            fg = AmberWarning,
                            icon = Icons.Rounded.WarningAmber,
                            iconLabel = "Needs"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = exercise.equipment,
                    style = MaterialTheme.typography.labelMedium,
                    color = CoralPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = exercise.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ExerciseDetailDialog(
    exercise: Exercise,
    lastWeight: Pair<Double, String>?,
    missingEquipment: List<Equipment> = emptyList(),
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exercise.name, style = MaterialTheme.typography.headlineMedium)
                        Text(exercise.equipment, style = MaterialTheme.typography.bodyMedium, color = CoralPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = exercise.imageRes),
                        contentDescription = exercise.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { MetricPill(exercise.muscleGroup.displayName, SlateElevated, TextPrimary) }
                        item {
                            MetricPill(
                                if (exercise.usesWeight) "Tracks Weight" else "Bodyweight",
                                if (exercise.usesWeight) CoralContainer else CyanContainer,
                                if (exercise.usesWeight) CoralPrimary else CyanAccent
                            )
                        }
                        if (exercise.runnerFriendly) {
                            item { MetricPill("Runner Friendly", EmeraldContainer, EmeraldSuccess) }
                        }
                        if (lastWeight != null) {
                            item {
                                MetricPill(
                                    "Last: ${GymFormatters.formatWeight(lastWeight.first)} ${lastWeight.second}",
                                    EmeraldContainer,
                                    EmeraldSuccess
                                )
                            }
                        }
                        if (missingEquipment.isNotEmpty()) {
                            item {
                                MetricPill(
                                    "Unchecked: ${missingEquipment.joinToString { it.displayName }}",
                                    AmberContainer,
                                    AmberWarning
                                )
                            }
                        }
                    }

                    if (exercise.secondaryMuscles.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Also works: ${exercise.secondaryMuscles.joinToString(", ")}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    Text(exercise.summary, style = MaterialTheme.typography.bodyLarge)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateElevated),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("How to Perform", style = MaterialTheme.typography.titleMedium)
                            exercise.instructions.forEachIndexed { idx, step ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(CoralContainer, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CoralPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyanContainer),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyanAccent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coaching Tips", style = MaterialTheme.typography.titleMedium, color = CyanAccent)
                            }
                            exercise.tips.forEach { tip ->
                                Text("• $tip", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
