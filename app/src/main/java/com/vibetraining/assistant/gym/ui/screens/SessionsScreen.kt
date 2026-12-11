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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.Color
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
import com.vibetraining.assistant.gym.data.SessionCategory
import com.vibetraining.assistant.gym.data.SessionTemplate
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
import com.vibetraining.assistant.gym.ui.theme.PurpleAccent
import com.vibetraining.assistant.gym.ui.theme.PurpleContainer
import com.vibetraining.assistant.gym.ui.theme.RoseDanger
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.SlateSurface
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary

@Composable
fun SessionsScreen(
    templates: List<SessionTemplate>,
    accessibleEquipment: Set<Equipment>,
    onlyMyEquipment: Boolean,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onStartSession: (SessionTemplate) -> Unit,
    onCreateSession: () -> Unit,
    onEditSession: (SessionTemplate) -> Unit,
    onDuplicateSession: (SessionTemplate) -> Unit,
    onDeleteSession: (String) -> Unit,
    lastWeightProvider: (String) -> Pair<Double, String>? = { null }
) {
    var pendingDelete by remember { mutableStateOf<SessionTemplate?>(null) }
    var inspectedSession by remember { mutableStateOf<SessionTemplate?>(null) }
    var enabledCategories by remember { mutableStateOf(SessionCategory.entries.toSet()) }
    var showFilterDialog by remember { mutableStateOf(false) }

    val allCategoriesEnabled = enabledCategories.size == SessionCategory.entries.size
    val activeFilterCount = (if (!allCategoriesEnabled) 1 else 0) + (if (onlyMyEquipment) 1 else 0)

    val matchingEquipmentSessions = remember(templates, accessibleEquipment) {
        templates.count { it.missingEquipment(accessibleEquipment).isEmpty() }
    }

    val filteredTemplates = remember(templates, enabledCategories, onlyMyEquipment, accessibleEquipment) {
        templates.filter { tpl ->
            val matchCat = tpl.category in enabledCategories
            val matchEquip = !onlyMyEquipment || tpl.missingEquipment(accessibleEquipment).isEmpty()
            matchCat && matchEquip
        }
    }

    val groupedByCategory = remember(filteredTemplates) {
        SessionCategory.entries.mapNotNull { cat ->
            val list = filteredTemplates.filter { it.category == cat }
            if (list.isEmpty()) null else cat to list
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Training Sessions",
                                style = MaterialTheme.typography.headlineLarge
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${filteredTemplates.size} of ${templates.size} routines • Tap a card to preview",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        val filterBadge = when {
                            !allCategoriesEnabled && onlyMyEquipment -> "My Gear • ${enabledCategories.size}/${SessionCategory.entries.size}"
                            !allCategoriesEnabled -> "${enabledCategories.size}/${SessionCategory.entries.size}"
                            onlyMyEquipment -> "My Gear"
                            else -> null
                        }
                        FilterActionButton(
                            isFiltered = activeFilterCount > 0,
                            badgeText = filterBadge,
                            onClick = { showFilterDialog = true }
                        )
                    }

                    // Prominent New Session button at top
                    Button(
                        onClick = onCreateSession,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralPrimary,
                            contentColor = OnAccent
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "New Session",
                            style = MaterialTheme.typography.labelLarge,
                            color = OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Compact active filter indicator bar when equipment or category filters are active
                    if (activeFilterCount > 0) {
                        val summaryParts = buildList {
                            if (onlyMyEquipment) add("My Equipment Only")
                            if (!allCategoriesEnabled) {
                                if (enabledCategories.isEmpty()) add("No categories")
                                else add(enabledCategories.joinToString(", ") { it.displayName })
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
                                text = "Filtered: ${summaryParts.joinToString(" • ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    enabledCategories = SessionCategory.entries.toSet()
                                    onToggleOnlyMyEquipment(false)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Reset", color = CoralPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (filteredTemplates.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp)),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = CoralPrimary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No Matching Sessions",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Adjust your equipment or category toggles in Filter, or create a new routine.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = {
                                    enabledCategories = SessionCategory.entries.toSet()
                                    onToggleOnlyMyEquipment(false)
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Reset Filters", color = CoralPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                groupedByCategory.forEach { (category, categoryTemplates) ->
                    item(key = "header_${category.name}") {
                        CategorySectionHeader(
                            category = category,
                            count = categoryTemplates.size
                        )
                    }
                    items(categoryTemplates, key = { it.id }) { template ->
                        val missingEquip = template.missingEquipment(accessibleEquipment)
                        SessionTemplateCard(
                            template = template,
                            missingEquipment = missingEquip,
                            onInspect = { inspectedSession = template },
                            onStart = { onStartSession(template) },
                            onEdit = { onEditSession(template) },
                            onDuplicate = { onDuplicateSession(template) },
                            onDelete = { pendingDelete = template }
                        )
                    }
                }
            }
        }
    }

    inspectedSession?.let { session ->
        SessionDetailDialog(
            template = session,
            accessibleEquipment = accessibleEquipment,
            lastWeightProvider = lastWeightProvider,
            onDismiss = { inspectedSession = null },
            onEdit = {
                inspectedSession = null
                onEditSession(session)
            },
            onStart = {
                inspectedSession = null
                onStartSession(session)
            }
        )
    }

    if (showFilterDialog) {
        SessionCategoryFilterDialog(
            templates = templates,
            matchingEquipmentCount = matchingEquipmentSessions,
            enabledCategories = enabledCategories,
            onlyMyEquipment = onlyMyEquipment,
            onToggleCategory = { cat, isOn ->
                enabledCategories = if (isOn) enabledCategories + cat else enabledCategories - cat
            },
            onSelectAll = { enabledCategories = SessionCategory.entries.toSet() },
            onClearAll = { enabledCategories = emptySet() },
            onToggleOnlyMyEquipment = onToggleOnlyMyEquipment,
            onDismiss = { showFilterDialog = false }
        )
    }

    pendingDelete?.let { tpl ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = SlateSurface,
            title = { Text("Delete Session?") },
            text = { Text("Remove \"${tpl.name}\" from your saved training sessions? Past workout logs in the Calendar will be kept.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(tpl.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = RoseDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
fun FilterActionButton(
    isFiltered: Boolean,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isFiltered) CoralPrimary else SlateSurface,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 1.dp,
        modifier = Modifier.border(
            width = 1.dp,
            color = if (isFiltered) CoralPrimary else BorderSubtle,
            shape = RoundedCornerShape(12.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Filter",
                tint = if (isFiltered) OnAccent else TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (badgeText != null) "Filter ($badgeText)" else "Filter",
                style = MaterialTheme.typography.labelLarge,
                color = if (isFiltered) OnAccent else TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SessionCategoryFilterDialog(
    templates: List<SessionTemplate>,
    matchingEquipmentCount: Int,
    enabledCategories: Set<SessionCategory>,
    onlyMyEquipment: Boolean,
    onToggleCategory: (SessionCategory, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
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
                    Text("Filter Sessions", style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }

                // All Sessions vs My Equipment segmented choice inside Filter
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Equipment", style = MaterialTheme.typography.titleMedium)
                    EquipmentFilterToggleBar(
                        allLabel = "All Sessions (${templates.size})",
                        myLabel = "My Equipment ($matchingEquipmentCount)",
                        onlyMyEquipment = onlyMyEquipment,
                        onSelectOnlyMyEquipment = onToggleOnlyMyEquipment
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Categories", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onSelectAll) {
                            Text("All", color = CyanAccent, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onClearAll) {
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
                    SessionCategory.entries.forEach { cat ->
                        val checked = cat in enabledCategories
                        val count = templates.count { it.category == cat }
                        val (_, fg) = categoryAccentColors(cat)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (checked) SlateElevated else SlateSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onToggleCategory(cat, !checked) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(fg, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${cat.displayName} ($count)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (checked) TextPrimary else TextMuted
                                    )
                                    Text(
                                        text = cat.focusDescription,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { onToggleCategory(cat, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OnAccent,
                                    checkedTrackColor = CoralPrimary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPrimary,
                        contentColor = OnAccent
                    )
                ) {
                    Text("Apply Filters", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun categoryAccentColors(category: SessionCategory): Pair<Color, Color> = when (category) {
    SessionCategory.RUNNERS -> CyanContainer to CyanAccent
    SessionCategory.UPPER_BODY -> CoralContainer to CoralPrimary
    SessionCategory.LOWER_BODY -> PurpleContainer to PurpleAccent
    SessionCategory.FULL_BODY -> CoralContainer to CoralPrimary
    SessionCategory.CORE -> EmeraldContainer to EmeraldSuccess
    SessionCategory.CONDITIONING -> AmberContainer to AmberWarning
    SessionCategory.MOBILITY -> EmeraldContainer to EmeraldSuccess
    SessionCategory.CUSTOM -> SlateElevated to TextSecondary
}

@Composable
private fun CategorySectionHeader(
    category: SessionCategory,
    count: Int
) {
    val (bg, fg) = categoryAccentColors(category)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(fg, CircleShape)
                )
                Text(
                    text = category.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
            Text(
                text = category.focusDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
        }
        MetricPill(text = "$count", bg = bg, fg = fg)
    }
}

@Composable
private fun SessionTemplateCard(
    template: SessionTemplate,
    missingEquipment: List<Equipment>,
    onInspect: () -> Unit,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val estDuration = remember(template) { template.estimatedDurationSeconds() }
    val totalSets = remember(template) { template.exercises.sumOf { it.sets } }
    val (catBg, catFg) = categoryAccentColors(template.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = onInspect),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MetricPill(
                            text = template.category.displayName,
                            bg = catBg,
                            fg = catFg
                        )
                        if (missingEquipment.isEmpty()) {
                            MetricPill(
                                text = "Gear Ready",
                                bg = EmeraldContainer,
                                fg = EmeraldSuccess
                            )
                        } else {
                            MetricPill(
                                text = "Needs ${missingEquipment.first().displayName}",
                                bg = AmberContainer,
                                fg = AmberWarning
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (template.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = template.description,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = TextSecondary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = RoseDanger, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill(
                    text = "${template.exercises.size} exercises",
                    bg = SlateElevated,
                    fg = TextPrimary
                )
                MetricPill(
                    text = "$totalSets sets",
                    bg = SlateElevated,
                    fg = TextSecondary
                )
                MetricPill(
                    text = "~${GymFormatters.formatDurationShort(estDuration)}",
                    bg = CyanContainer,
                    fg = CyanAccent
                )
                MetricPill(
                    text = template.weightUnit.label.uppercase(),
                    bg = SlateElevated,
                    fg = TextSecondary
                )
            }

            if (template.exercises.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(template.exercises) { idx, cfg ->
                        val ex = ExerciseCatalog.findById(cfg.exerciseId)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = SlateElevated,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (ex != null) {
                                        Image(
                                            painter = painterResource(id = ex.imageRes),
                                            contentDescription = ex.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Column {
                                        Text(
                                            text = ex?.name ?: cfg.exerciseId,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary,
                                            maxLines = 1
                                        )
                                        val detail = buildString {
                                            append("${cfg.sets}×")
                                            if (cfg.isTimed) append("${cfg.durationSeconds}s") else append("${cfg.reps}")
                                            if (ex?.usesWeight == true && cfg.targetWeight != null && cfg.targetWeight > 0.0) {
                                                append(" • ${GymFormatters.formatWeight(cfg.targetWeight)}${template.weightUnit.label}")
                                            }
                                        }
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }

                            if (idx < template.exercises.lastIndex && cfg.pauseAfterExerciseSeconds > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier
                                        .background(CyanContainer, CircleShape)
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = CyanAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = GymFormatters.formatDurationShort(cfg.pauseAfterExerciseSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyanAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onStart,
                    enabled = template.exercises.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPrimary,
                        contentColor = OnAccent
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Start Session",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MetricPill(text: String, bg: Color, fg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SessionDetailDialog(
    template: SessionTemplate,
    accessibleEquipment: Set<Equipment>,
    lastWeightProvider: (String) -> Pair<Double, String>?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onStart: () -> Unit
) {
    var inspectedExercise by remember { mutableStateOf<Exercise?>(null) }

    val estDuration = remember(template) { template.estimatedDurationSeconds() }
    val totalSets = remember(template) { template.exercises.sumOf { it.sets } }
    val (catBg, catFg) = categoryAccentColors(template.category)
    val requiredEquipment = remember(template) {
        val set = linkedSetOf<Equipment>()
        template.exercises.forEach { cfg ->
            ExerciseCatalog.findById(cfg.exerciseId)?.requiredEquipment?.let { set.addAll(it) }
        }
        set.toList()
    }
    val missingEquipment = remember(template, accessibleEquipment) {
        template.missingEquipment(accessibleEquipment)
    }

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
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricPill(template.category.displayName, catBg, catFg)
                            if (missingEquipment.isEmpty()) {
                                MetricPill("Gear Ready", EmeraldContainer, EmeraldSuccess)
                            } else {
                                MetricPill("Needs ${missingEquipment.size} gear item(s)", AmberContainer, AmberWarning)
                            }
                        }
                        Text(template.name, style = MaterialTheme.typography.headlineMedium)
                        if (template.description.isNotBlank()) {
                            Text(template.description, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                // Scrollable Body
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick overview stats
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SessionPreviewStat("Exercises", "${template.exercises.size}", CoralPrimary, Modifier.weight(1f))
                            SessionPreviewStat("Total Sets", "$totalSets", TextPrimary, Modifier.weight(1f))
                            SessionPreviewStat("Est. Time", "~${GymFormatters.formatDurationShort(estDuration)}", CyanAccent, Modifier.weight(1.1f))
                        }
                    }

                    // Required equipment pills
                    if (requiredEquipment.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Equipment Needed", style = MaterialTheme.typography.titleMedium)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(requiredEquipment) { eq ->
                                        val owned = eq in accessibleEquipment
                                        MetricPill(
                                            text = (if (owned) "✓ " else "! ") + eq.displayName,
                                            bg = if (owned) EmeraldContainer else AmberContainer,
                                            fg = if (owned) EmeraldSuccess else AmberWarning
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            Text("Session Plan & Timed Pauses", style = MaterialTheme.typography.titleLarge)
                            Text("Tap any exercise to view form instructions.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    itemsIndexed(template.exercises, key = { _, cfg -> cfg.id }) { idx, cfg ->
                        val ex = ExerciseCatalog.findById(cfg.exerciseId)
                        val exMissing = ex?.missingEquipment(accessibleEquipment).orEmpty()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                    .clickable(enabled = ex != null) { inspectedExercise = ex },
                                colors = CardDefaults.cardColors(containerColor = SlateElevated),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (ex != null) {
                                        Image(
                                            painter = painterResource(id = ex.imageRes),
                                            contentDescription = ex.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 76.dp, height = 57.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "${idx + 1}. ${ex?.name ?: cfg.exerciseId}",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val details = buildString {
                                            append("${cfg.sets} sets × ")
                                            if (cfg.isTimed) {
                                                append(GymFormatters.formatDurationShort(cfg.durationSeconds))
                                            } else {
                                                append("${cfg.reps} reps")
                                            }
                                            if (ex?.usesWeight == true && cfg.targetWeight != null && cfg.targetWeight > 0.0) {
                                                append(" • ${GymFormatters.formatWeight(cfg.targetWeight)} ${template.weightUnit.label}")
                                            }
                                        }
                                        Text(
                                            text = details,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CoralPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val restText = if (cfg.restBetweenSetsSeconds > 0) {
                                            "Rest between sets: ${GymFormatters.formatDurationShort(cfg.restBetweenSetsSeconds)}"
                                        } else {
                                            "No rest between sets"
                                        }
                                        Text(restText, style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                        if (exMissing.isNotEmpty()) {
                                            Text(
                                                text = "Needs ${exMissing.joinToString { it.displayName }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AmberWarning,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            // Timed pause connector between exercises
                            if (idx < template.exercises.lastIndex) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .background(CyanContainer, RoundedCornerShape(10.dp))
                                        .border(1.dp, CyanAccent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = CyanAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Timed Pause Before Next Exercise",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CyanAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = if (cfg.pauseAfterExerciseSeconds > 0) {
                                            GymFormatters.formatDurationShort(cfg.pauseAfterExerciseSeconds)
                                        } else {
                                            "None"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                // Sticky Bottom Action Row: Edit + Start Session
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onStart,
                        enabled = template.exercises.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralPrimary,
                            contentColor = OnAccent
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Start Session",
                            style = MaterialTheme.typography.titleMedium,
                            color = OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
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
private fun SessionPreviewStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(SlateElevated, RoundedCornerShape(12.dp))
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

