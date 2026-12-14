package com.vibetraining.assistant.gym.ui.screens

import com.vibetraining.assistant.ui.components.SecondaryButton
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.LakeCard
import com.vibetraining.assistant.ui.components.LakeChip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.os.Build
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.gym.data.AppSettings
import com.vibetraining.assistant.gym.data.Equipment
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.SaveFolderInfo
import com.vibetraining.assistant.gym.data.WeightUnit
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.CyanAccent
import com.vibetraining.assistant.gym.ui.theme.CyanContainer
import com.vibetraining.assistant.gym.ui.theme.EmeraldSuccess
import com.vibetraining.assistant.gym.ui.theme.ObsidianBg
import com.vibetraining.assistant.gym.ui.theme.OnAccent
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary

@Composable
fun GymSettingsSection(
    settings: AppSettings,
    saveFolder: SaveFolderInfo?,
    onToggleEquipment: (Equipment) -> Unit,
    onApplyEquipmentPreset: (Set<Equipment>, String) -> Unit,
    onToggleOnlyMyEquipment: (Boolean) -> Unit,
    onChangeDefaultWeightUnit: (WeightUnit) -> Unit,
    onImportOldFolder: () -> Unit,
    onSyncWithDrive: () -> Unit,
    onRestoreStarterTemplates: () -> Unit
) {
    var equipmentExpanded by remember { mutableStateOf(true) }
    val matchingExerciseCount = remember(settings.accessibleEquipment) {
        ExerciseCatalog.all.count { it.isAccessibleWith(settings.accessibleEquipment) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Collapsible Accessible Equipment Checklist (First section in Settings)
        Column {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CoralPrimary.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Collapsible header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { equipmentExpanded = !equipmentExpanded }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = CoralPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Accessible Equipment",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${settings.accessibleEquipment.size} / ${Equipment.entries.size} selected • $matchingExerciseCount / ${ExerciseCatalog.all.size} exercises ready",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CyanAccent
                                )
                            }
                        }
                        Icon(
                            imageVector = if (equipmentExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (equipmentExpanded) "Collapse equipment list" else "Expand equipment list",
                            tint = TextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    AnimatedVisibility(visible = equipmentExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = BorderSubtle)

                            Text(
                                text = "Check everything you can access. Used when building sessions and proposing exercises.",
                                style = MaterialTheme.typography.bodyMedium
                            )

                            // Quick equipment preset chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            onApplyEquipmentPreset(Equipment.entries.toSet(), "Full Gym")
                                        },
                                        label = { Text("Full Gym") }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            onApplyEquipmentPreset(
                                                setOf(
                                                    Equipment.BODYWEIGHT,
                                                    Equipment.DUMBBELLS,
                                                    Equipment.RESISTANCE_BANDS,
                                                    Equipment.PLYO_BOX
                                                ),
                                                "Runner Pack"
                                            )
                                        },
                                        label = { Text("Runner Pack") }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            onApplyEquipmentPreset(
                                                setOf(
                                                    Equipment.BODYWEIGHT,
                                                    Equipment.DUMBBELLS,
                                                    Equipment.FLAT_BENCH,
                                                    Equipment.ADJUSTABLE_BENCH,
                                                    Equipment.RESISTANCE_BANDS
                                                ),
                                                "Home Gym"
                                            )
                                        },
                                        label = { Text("Home Gym") }
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            onApplyEquipmentPreset(
                                                setOf(Equipment.BODYWEIGHT),
                                                "Bodyweight Only"
                                            )
                                        },
                                        label = { Text("Bodyweight Only") }
                                    )
                                }
                            }

                            // Checkbox list of equipment
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Equipment.entries.forEach { eq ->
                                    val checked = eq in settings.accessibleEquipment
                                    val exerciseCount = remember(eq) { ExerciseCatalog.countExercisesUsing(eq) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (checked) SlateElevated else ObsidianBg.copy(alpha = 0.55f))
                                            .border(
                                                width = 1.dp,
                                                color = if (checked) CoralPrimary.copy(alpha = 0.35f) else BorderSubtle,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable { onToggleEquipment(eq) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { onToggleEquipment(eq) },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = CoralPrimary,
                                                uncheckedColor = TextMuted,
                                                checkmarkColor = OnAccent
                                            )
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = eq.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (checked) TextPrimary else TextSecondary
                                            )
                                            Text(
                                                text = eq.description,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextMuted
                                            )
                                        }
                                        MetricPill(
                                            text = "$exerciseCount ex",
                                            bg = if (checked) CoralContainer else SlateCard,
                                            fg = if (checked) CoralPrimary else TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Exercise Proposal & Display Filter Mode
        Column {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleOnlyMyEquipment(!settings.onlyShowMyEquipment) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Only Propose My Equipment",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (settings.onlyShowMyEquipment) {
                                "Exercises & Session Builder default to showing only exercises matching your checked equipment."
                            } else {
                                "Showing all exercises by default. You can still switch to My Equipment anytime."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = settings.onlyShowMyEquipment,
                        onCheckedChange = onToggleOnlyMyEquipment,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OnAccent,
                            checkedTrackColor = CyanAccent
                        )
                    )
                }
            }
        }

        // 3. Default Weight Unit
        Column {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Default Weight Unit", style = MaterialTheme.typography.titleMedium)
                        Text("Used when creating new training sessions", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeightUnit.entries.forEach { unit ->
                            LakeChip(unit.label.uppercase(), selected = settings.defaultWeightUnit == unit, onClick = { onChangeDefaultWeightUnit(unit) })
                        }
                    }
                }
            }
        }

        // 4. Where the gym data lives
        LakeCard {
            Text("Your gym data", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Sessions, templates and settings are saved on the phone and copied to the " +
                    "VibeTrainingAssistant folder in Google Drive (gym_settings.json, gym_templates.json, gym_trainings.json).",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryButton("Sync with Drive now", onClick = onSyncWithDrive, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh)
            Spacer(modifier = Modifier.height(8.dp))
            SecondaryButton("Restore starter sessions", onClick = onRestoreStarterTemplates, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Restore)
            Spacer(modifier = Modifier.height(8.dp))
            SecondaryButton(
                if (saveFolder == null) "Copy from the old VibeGym folder" else "Copy again from ${saveFolder.displayLabel}",
                onClick = onImportOldFolder,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.FolderOpen
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Copying only reads that folder. Nothing in it is changed or deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}
