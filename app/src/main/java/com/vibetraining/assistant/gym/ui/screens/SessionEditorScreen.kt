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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibetraining.assistant.gym.data.Equipment
import com.vibetraining.assistant.gym.data.Exercise
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.MuscleGroup
import com.vibetraining.assistant.gym.data.SessionCategory
import com.vibetraining.assistant.gym.data.SessionExerciseConfig
import com.vibetraining.assistant.gym.data.SessionTemplate
import com.vibetraining.assistant.gym.data.WeightUnit
import com.vibetraining.assistant.gym.ui.theme.AmberWarning
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.CyanAccent
import com.vibetraining.assistant.gym.ui.theme.CyanContainer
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
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionEditorScreen(
    initialTemplate: SessionTemplate?,
    accessibleEquipment: Set<Equipment>,
    onlyMyEquipment: Boolean,
    defaultWeightUnit: WeightUnit,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSave: (SessionTemplate) -> Unit,
    onSaveAsCopy: (SessionTemplate) -> Unit
) {
    var name by remember(initialTemplate) { mutableStateOf(initialTemplate?.name ?: "") }
    var description by remember(initialTemplate) { mutableStateOf(initialTemplate?.description ?: "") }
    var category by remember(initialTemplate) {
        mutableStateOf(initialTemplate?.category ?: SessionCategory.RUNNERS)
    }
    var weightUnit by remember(initialTemplate) {
        mutableStateOf(initialTemplate?.weightUnit ?: defaultWeightUnit)
    }
    val exercises = remember(initialTemplate) {
        mutableStateListOf<SessionExerciseConfig>().apply {
            if (initialTemplate != null) addAll(initialTemplate.exercises)
        }
    }
    var showExercisePicker by remember { mutableStateOf(false) }

    val canSave = name.trim().isNotEmpty() && exercises.isNotEmpty()

    val buildTemplate: () -> SessionTemplate = {
        SessionTemplate(
            id = initialTemplate?.id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            category = category,
            weightUnit = weightUnit,
            exercises = exercises.toList()
        )
    }

    val addExerciseToSession: (Exercise) -> Unit = { exercise ->
        exercises.add(
            SessionExerciseConfig(
                id = UUID.randomUUID().toString(),
                exerciseId = exercise.id,
                sets = exercise.defaultSets,
                isTimed = exercise.isTimedByDefault,
                reps = exercise.defaultReps,
                durationSeconds = exercise.defaultDurationSeconds,
                targetWeight = if (exercise.usesWeight) exercise.defaultWeightKg else null,
                restBetweenSetsSeconds = 60,
                pauseAfterExerciseSeconds = 90
            )
        )
    }

    val proposedExercises = remember(accessibleEquipment, onlyMyEquipment, category, exercises.size) {
        val currentIds = exercises.map { it.exerciseId }.toSet()
        ExerciseCatalog.proposeExercises(
            ownedEquipment = accessibleEquipment,
            onlyMyEquipment = onlyMyEquipment,
            category = category,
            excludeExerciseIds = currentIds,
            limit = 6
        )
    }

    val matchingEquipmentCount = remember(accessibleEquipment) {
        ExerciseCatalog.all.count { it.isAccessibleWith(accessibleEquipment) }
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SlateSurface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                title = {
                    Text(
                        text = if (initialTemplate == null) "New Training Session" else "Edit Training Session",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    Button(
                        onClick = { onSave(buildTemplate()) },
                        enabled = canSave,
                        modifier = Modifier.padding(end = 10.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Session Name *") },
                            placeholder = { Text("e.g., Runner's Leg Power, Push Day") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CoralPrimary,
                                unfocusedBorderColor = BorderSubtle,
                                focusedLabelColor = CoralPrimary
                            )
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Description (optional)") },
                            placeholder = { Text("Focus, notes, or goal") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CoralPrimary,
                                unfocusedBorderColor = BorderSubtle,
                                focusedLabelColor = CoralPrimary
                            )
                        )

                        // Session Type / Category Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Session Type", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SessionCategory.entries) { cat ->
                                    FilterChip(
                                        selected = category == cat,
                                        onClick = { category = cat },
                                        label = { Text(cat.displayName, fontWeight = FontWeight.SemiBold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (cat == SessionCategory.RUNNERS) CyanContainer else CoralContainer,
                                            selectedLabelColor = if (cat == SessionCategory.RUNNERS) CyanAccent else CoralPrimary
                                        )
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Weight Unit", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeightUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = weightUnit == unit,
                                        onClick = { weightUnit = unit },
                                        label = { Text(unit.label.uppercase(), fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CoralContainer,
                                            selectedLabelColor = CoralPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Proposed Exercises based on Equipment & Session Type
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Proposed for ${category.displayName}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            MetricPill(
                                text = if (onlyMyEquipment) "My Gear" else "All Gear",
                                bg = if (onlyMyEquipment) CyanContainer else SlateElevated,
                                fg = if (onlyMyEquipment) CyanAccent else TextSecondary
                            )
                        }

                        EquipmentFilterToggleBar(
                            allLabel = "All Exercises (${ExerciseCatalog.all.size})",
                            myLabel = "My Equipment ($matchingEquipmentCount)",
                            onlyMyEquipment = onlyMyEquipment,
                            onSelectOnlyMyEquipment = onToggleOnlyMyEquipment
                        )

                        if (proposedExercises.isEmpty()) {
                            Text(
                                text = "All matching exercises are already in this session or switch to \"All Exercises\" above.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(proposedExercises, key = { it.id }) { ex ->
                                    Card(
                                        modifier = Modifier
                                            .width(172.dp)
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                            .clickable { addExerciseToSession(ex) },
                                        colors = CardDefaults.cardColors(containerColor = SlateElevated),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Image(
                                                painter = painterResource(id = ex.imageRes),
                                                contentDescription = ex.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(78.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = ex.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = ex.muscleGroup.displayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = TextMuted
                                                )
                                                Text(
                                                    text = "+ Add",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = CyanAccent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Exercises & Timed Pauses", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${exercises.size} exercise(s) configured",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Button(
                        onClick = { showExercisePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanContainer,
                            contentColor = CyanAccent
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Browse All", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (exercises.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                            .clickable { showExercisePicker = true },
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Tap a proposed exercise above or Browse All", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Set sets, reps or duration, weight, and timed pauses between each exercise.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            itemsIndexed(exercises, key = { _, item -> item.id }) { index, cfg ->
                val ex = ExerciseCatalog.findById(cfg.exerciseId)
                val missing = ex?.missingEquipment(accessibleEquipment).orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorExerciseCard(
                        index = index,
                        total = exercises.size,
                        config = cfg,
                        exercise = ex,
                        missingEquipment = missing,
                        weightUnit = weightUnit,
                        onUpdate = { updated -> exercises[index] = updated },
                        onMoveUp = {
                            if (index > 0) {
                                val moved = exercises.removeAt(index)
                                exercises.add(index - 1, moved)
                            }
                        },
                        onMoveDown = {
                            if (index < exercises.lastIndex) {
                                val moved = exercises.removeAt(index)
                                exercises.add(index + 1, moved)
                            }
                        },
                        onRemove = { exercises.removeAt(index) }
                    )

                    if (index < exercises.lastIndex) {
                        PauseBetweenExercisesCard(
                            pauseSeconds = cfg.pauseAfterExerciseSeconds,
                            onChange = { newSec ->
                                exercises[index] = cfg.copy(pauseAfterExerciseSeconds = newSec.coerceIn(0, 600))
                            }
                        )
                    }
                }
            }

            if (exercises.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showExercisePicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = CyanAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Another Exercise", color = CyanAccent, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { onSave(buildTemplate()) },
                            enabled = canSave,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (initialTemplate == null) "Save New Session" else "Save Changes",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (initialTemplate != null) {
                            OutlinedButton(
                                onClick = { onSaveAsCopy(buildTemplate()) },
                                enabled = canSave,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save as New Copy", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }

    if (showExercisePicker) {
        ExercisePickerDialog(
            accessibleEquipment = accessibleEquipment,
            onlyMyEquipment = onlyMyEquipment,
            defaultRunnerFilter = category == SessionCategory.RUNNERS,
            onToggleOnlyMyEquipment = onToggleOnlyMyEquipment,
            onDismiss = { showExercisePicker = false },
            onSelect = { exercise ->
                addExerciseToSession(exercise)
                showExercisePicker = false
            }
        )
    }
}

@Composable
private fun EditorExerciseCard(
    index: Int,
    total: Int,
    config: SessionExerciseConfig,
    exercise: Exercise?,
    missingEquipment: List<Equipment>,
    weightUnit: WeightUnit,
    onUpdate: (SessionExerciseConfig) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    var weightText by remember(config.id, config.targetWeight) {
        mutableStateOf(config.targetWeight?.let { GymFormatters.formatWeight(it) } ?: "")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (exercise != null) {
                    Image(
                        painter = painterResource(id = exercise.imageRes),
                        contentDescription = exercise.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${index + 1}. ${exercise?.name ?: config.exerciseId}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricPill(
                            text = exercise?.muscleGroup?.displayName ?: "General",
                            bg = SlateElevated,
                            fg = TextSecondary
                        )
                        if (exercise?.usesWeight == true) {
                            MetricPill(text = "Weighted", bg = CoralContainer, fg = CoralPrimary)
                        }
                        if (missingEquipment.isNotEmpty()) {
                            MetricPill(
                                text = "Needs ${missingEquipment.first().displayName}",
                                bg = SlateElevated,
                                fg = AmberWarning
                            )
                        }
                    }
                }
                Row {
                    IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = if (index > 0) TextPrimary else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = index < total - 1, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = if (index < total - 1) TextPrimary else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove",
                            tint = RoseDanger,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactStepper(
                    label = "Sets",
                    valueText = "${config.sets}",
                    modifier = Modifier.weight(1f),
                    onMinus = { onUpdate(config.copy(sets = (config.sets - 1).coerceAtLeast(1))) },
                    onPlus = { onUpdate(config.copy(sets = (config.sets + 1).coerceAtMost(20))) }
                )
                if (config.isTimed) {
                    CompactStepper(
                        label = "Duration",
                        valueText = GymFormatters.formatDurationShort(config.durationSeconds),
                        modifier = Modifier.weight(1.25f),
                        onMinus = { onUpdate(config.copy(durationSeconds = (config.durationSeconds - 5).coerceAtLeast(5))) },
                        onPlus = { onUpdate(config.copy(durationSeconds = (config.durationSeconds + 5).coerceAtMost(600))) }
                    )
                } else {
                    CompactStepper(
                        label = "Reps",
                        valueText = "${config.reps}",
                        modifier = Modifier.weight(1.25f),
                        onMinus = { onUpdate(config.copy(reps = (config.reps - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdate(config.copy(reps = (config.reps + 1).coerceAtMost(100))) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .background(SlateElevated, RoundedCornerShape(10.dp))
                        .padding(3.dp)
                ) {
                    val repSelected = !config.isTimed
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (repSelected) CoralPrimary else SlateElevated)
                            .clickable { onUpdate(config.copy(isTimed = false)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Reps",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (repSelected) OnAccent else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!repSelected) CyanAccent else SlateElevated)
                            .clickable { onUpdate(config.copy(isTimed = true)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Timed",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!repSelected) OnAccent else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                CompactStepper(
                    label = "Set Rest",
                    valueText = GymFormatters.formatDurationShort(config.restBetweenSetsSeconds),
                    modifier = Modifier.weight(1.25f),
                    onMinus = {
                        onUpdate(config.copy(restBetweenSetsSeconds = (config.restBetweenSetsSeconds - 15).coerceAtLeast(0)))
                    },
                    onPlus = {
                        onUpdate(config.copy(restBetweenSetsSeconds = (config.restBetweenSetsSeconds + 15).coerceAtMost(300)))
                    }
                )
            }

            if (exercise?.usesWeight == true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateElevated, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Target Weight", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text("Editable live during workout", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = {
                                val cur = config.targetWeight ?: 0.0
                                val next = (cur - weightUnit.step).coerceAtLeast(0.0)
                                weightText = GymFormatters.formatWeight(next)
                                onUpdate(config.copy(targetWeight = next))
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .background(SlateCard, CircleShape)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease weight", tint = TextPrimary, modifier = Modifier.size(16.dp))
                        }
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    weightText = filtered
                                    onUpdate(config.copy(targetWeight = filtered.toDoubleOrNull()))
                                }
                            },
                            singleLine = true,
                            suffix = { Text(weightUnit.label, style = MaterialTheme.typography.labelMedium) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(102.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CoralPrimary,
                                unfocusedBorderColor = BorderSubtle
                            )
                        )
                        IconButton(
                            onClick = {
                                val cur = config.targetWeight ?: 0.0
                                val next = cur + weightUnit.step
                                weightText = GymFormatters.formatWeight(next)
                                onUpdate(config.copy(targetWeight = next))
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .background(SlateCard, CircleShape)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase weight", tint = TextPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseBetweenExercisesCard(
    pauseSeconds: Int,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .background(CyanContainer.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .border(1.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "Timed Pause Before Next Exercise",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanAccent,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (pauseSeconds > 0) GymFormatters.formatDurationShort(pauseSeconds) else "No pause (immediate)",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = { onChange((pauseSeconds - 15).coerceAtLeast(0)) },
                color = SlateCard,
                shape = CircleShape
            ) {
                Text(
                    "-15s",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Surface(
                onClick = { onChange((pauseSeconds + 15).coerceAtMost(600)) },
                color = SlateCard,
                shape = CircleShape
            ) {
                Text(
                    "+15s",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactStepper(
    label: String,
    valueText: String,
    modifier: Modifier = Modifier,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = modifier
            .background(SlateElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onMinus, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Text(valueText, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        IconButton(onClick = onPlus, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = CoralPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ExercisePickerDialog(
    accessibleEquipment: Set<Equipment>,
    onlyMyEquipment: Boolean,
    defaultRunnerFilter: Boolean,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (Exercise) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var enabledMuscles by remember { mutableStateOf(MuscleGroup.entries.toSet()) }
    var runnerOnly by remember { mutableStateOf(defaultRunnerFilter) }
    var showFilterDialog by remember { mutableStateOf(false) }

    val allMusclesEnabled = enabledMuscles.size == MuscleGroup.entries.size
    val isFiltered = !allMusclesEnabled || runnerOnly

    val matchingEquipmentCount = remember(accessibleEquipment) {
        ExerciseCatalog.all.count { it.isAccessibleWith(accessibleEquipment) }
    }

    val filtered = remember(query, enabledMuscles, runnerOnly, accessibleEquipment, onlyMyEquipment) {
        ExerciseCatalog.all.filter { ex ->
            val matchEquip = !onlyMyEquipment || ex.isAccessibleWith(accessibleEquipment)
            val matchRunner = !runnerOnly || ex.runnerFriendly
            val matchesGroup = ex.muscleGroup in enabledMuscles
            val matchesQuery = query.isBlank() ||
                ex.name.contains(query, ignoreCase = true) ||
                ex.muscleGroup.displayName.contains(query, ignoreCase = true) ||
                ex.equipment.contains(query, ignoreCase = true)
            matchEquip && matchRunner && matchesGroup && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Add Exercise", style = MaterialTheme.typography.headlineMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterActionButton(
                            isFiltered = isFiltered,
                            badgeText = when {
                                !allMusclesEnabled -> "${enabledMuscles.size}/${MuscleGroup.entries.size}"
                                runnerOnly -> "Runners"
                                else -> null
                            },
                            onClick = { showFilterDialog = true }
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                EquipmentFilterToggleBar(
                    allLabel = "All (${ExerciseCatalog.all.size})",
                    myLabel = "My Gear ($matchingEquipmentCount)",
                    onlyMyEquipment = onlyMyEquipment,
                    onSelectOnlyMyEquipment = onToggleOnlyMyEquipment
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search exercises or equipment...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CoralPrimary,
                        unfocusedBorderColor = BorderSubtle
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { ex ->
                        val missing = ex.missingEquipment(accessibleEquipment)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                .clickable { onSelect(ex) },
                            colors = CardDefaults.cardColors(containerColor = SlateCard),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(id = ex.imageRes),
                                    contentDescription = ex.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 76.dp, height = 57.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ex.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${ex.muscleGroup.displayName} • ${ex.equipment}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (ex.runnerFriendly) {
                                            Text("Runner Focus", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                                        }
                                        if (missing.isNotEmpty()) {
                                            Text(
                                                "Needs ${missing.first().displayName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AmberWarning
                                            )
                                        }
                                    }
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Add", tint = CoralPrimary)
                            }
                        }
                    }
                }
            }
        }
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
}
