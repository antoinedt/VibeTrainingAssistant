package com.vibetraining.assistant.gym.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.SessionTemplate
import com.vibetraining.assistant.gym.ui.screens.ActiveWorkoutScreen
import com.vibetraining.assistant.gym.ui.screens.CalendarScreen
import com.vibetraining.assistant.gym.ui.screens.ExercisesScreen
import com.vibetraining.assistant.gym.ui.screens.SessionEditorScreen
import com.vibetraining.assistant.gym.ui.screens.SessionsScreen
import com.vibetraining.assistant.gym.ui.screens.SettingsScreen
import com.vibetraining.assistant.gym.ui.theme.AmberContainer
import com.vibetraining.assistant.gym.ui.theme.AmberWarning
import com.vibetraining.assistant.gym.ui.theme.BorderSubtle
import com.vibetraining.assistant.gym.ui.theme.CoralContainer
import com.vibetraining.assistant.gym.ui.theme.CoralPrimary
import com.vibetraining.assistant.gym.ui.theme.ObsidianBg
import com.vibetraining.assistant.gym.ui.theme.OnAccent
import com.vibetraining.assistant.gym.ui.theme.SlateCard
import com.vibetraining.assistant.gym.ui.theme.SlateElevated
import com.vibetraining.assistant.gym.ui.theme.SlateSurface
import com.vibetraining.assistant.gym.ui.theme.TextMuted
import com.vibetraining.assistant.gym.ui.theme.TextPrimary
import com.vibetraining.assistant.gym.ui.theme.TextSecondary

private enum class MainTab(val label: String, val icon: ImageVector) {
    SESSIONS("Sessions", Icons.Rounded.PlayCircle),
    EXERCISES("Exercises", Icons.Rounded.FitnessCenter),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun IronPulseApp(viewModel: GymViewModel) {
    val templates by viewModel.templates.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val completedSessions by viewModel.completedSessions.collectAsState()
    val saveFolder by viewModel.saveFolder.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val displayedMonth by viewModel.displayedMonth.collectAsState()
    val activeWorkout by viewModel.activeWorkout.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    var currentTab by remember { mutableStateOf(MainTab.SESSIONS) }
    var editingTemplate by remember { mutableStateOf<SessionTemplate?>(null) }
    var isCreatingNewTemplate by remember { mutableStateOf(false) }
    var pendingExportSession by remember { mutableStateOf<CompletedSession?>(null) }
    var dismissedFolderGate by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            dismissedFolderGate = false
            viewModel.onSaveFolderSelected(uri)
        }
    }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val session = pendingExportSession
        pendingExportSession = null
        if (uri != null && session != null) {
            viewModel.exportSessionToUri(session, uri)
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSessionFromUri(uri)
        }
    }

    val triggerExportSession: (CompletedSession) -> Unit = { session ->
        pendingExportSession = session
        val suggested = session.savedFileName?.substringAfterLast("/")
            ?: GymFormatters.suggestedJsonFileName(session)
        createJsonLauncher.launch(suggested)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            saveFolder == null && !dismissedFolderGate && activeWorkout == null -> {
                FolderSetupScreen(
                    onSelectFolder = { folderPickerLauncher.launch(null) },
                    onBrowseReadOnly = { dismissedFolderGate = true }
                )
            }

            activeWorkout != null -> {
                val workoutState = activeWorkout!!
                ActiveWorkoutScreen(
                    state = workoutState,
                    saveFolder = saveFolder,
                    onToggleWorkoutPause = { viewModel.toggleWorkoutPause() },
                    onWeightInputChanged = { viewModel.updateCurrentWeightInput(it) },
                    onAdjustWeight = { viewModel.adjustCurrentWeight(it) },
                    onAdjustReps = { viewModel.adjustCurrentReps(it) },
                    onToggleExerciseTimer = { viewModel.toggleExerciseTimer() },
                    onResetExerciseTimer = { viewModel.resetExerciseTimer() },
                    onCompleteSet = { viewModel.completeCurrentSet() },
                    onSkipExercise = { viewModel.skipCurrentExercise() },
                    onTogglePauseTimer = { viewModel.togglePauseTimer() },
                    onAdjustPauseSeconds = { viewModel.adjustPauseSeconds(it) },
                    onSkipPause = { viewModel.skipPause() },
                    onFinishEarlyAndSave = { viewModel.finishWorkoutAndSave() },
                    onDiscardWorkout = { viewModel.discardOrCloseActiveWorkout() },
                    onUpdateNotes = { viewModel.updateFinishedSessionNotes(it) },
                    onSelectSaveFolder = { folderPickerLauncher.launch(null) },
                    onExportJsonAs = triggerExportSession,
                    onCloseToCalendar = {
                        viewModel.discardOrCloseActiveWorkout()
                        currentTab = MainTab.CALENDAR
                    },
                    onCloseDone = {
                        viewModel.discardOrCloseActiveWorkout()
                    }
                )
            }

            isCreatingNewTemplate || editingTemplate != null -> {
                SessionEditorScreen(
                    initialTemplate = editingTemplate,
                    accessibleEquipment = settings.accessibleEquipment,
                    onlyMyEquipment = settings.onlyShowMyEquipment,
                    defaultWeightUnit = settings.defaultWeightUnit,
                    onToggleOnlyMyEquipment = { viewModel.setOnlyShowMyEquipment(it) },
                    onBack = {
                        isCreatingNewTemplate = false
                        editingTemplate = null
                    },
                    onSave = { saved ->
                        viewModel.saveTemplate(saved)
                        isCreatingNewTemplate = false
                        editingTemplate = null
                    },
                    onSaveAsCopy = { copied ->
                        viewModel.saveTemplateAsCopy(copied)
                        isCreatingNewTemplate = false
                        editingTemplate = null
                    }
                )
            }

            else -> {
                Scaffold(
                    containerColor = ObsidianBg,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        NavigationBar(containerColor = SlateSurface) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CoralPrimary,
                                        selectedTextColor = CoralPrimary,
                                        indicatorColor = CoralContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (saveFolder == null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AmberContainer)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "No storage folder selected — changes will not be saved.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarning,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { folderPickerLauncher.launch(null) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Select Folder", color = CoralPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                MainTab.SESSIONS -> SessionsScreen(
                                    templates = templates,
                                    accessibleEquipment = settings.accessibleEquipment,
                                    onlyMyEquipment = settings.onlyShowMyEquipment,
                                    onToggleOnlyMyEquipment = { viewModel.setOnlyShowMyEquipment(it) },
                                    onStartSession = { viewModel.startWorkout(it) },
                                    onCreateSession = {
                                        editingTemplate = null
                                        isCreatingNewTemplate = true
                                    },
                                    onEditSession = { tpl ->
                                        editingTemplate = tpl
                                        isCreatingNewTemplate = false
                                    },
                                    onDuplicateSession = { viewModel.duplicateTemplate(it) },
                                    onDeleteSession = { viewModel.deleteTemplate(it) },
                                    lastWeightProvider = { exId -> viewModel.lastLoggedWeightForExercise(exId) }
                                )

                                MainTab.EXERCISES -> ExercisesScreen(
                                    accessibleEquipment = settings.accessibleEquipment,
                                    onlyMyEquipment = settings.onlyShowMyEquipment,
                                    onToggleOnlyMyEquipment = { viewModel.setOnlyShowMyEquipment(it) },
                                    onOpenSettings = { currentTab = MainTab.SETTINGS },
                                    lastWeightProvider = { exId -> viewModel.lastLoggedWeightForExercise(exId) }
                                )

                                MainTab.CALENDAR -> CalendarScreen(
                                    displayedMonth = displayedMonth,
                                    selectedDate = selectedDate,
                                    completedSessions = completedSessions,
                                    saveFolder = saveFolder,
                                    onSelectDate = { viewModel.selectDate(it) },
                                    onChangeMonth = { viewModel.changeMonth(it) },
                                    onJumpToToday = { viewModel.jumpToToday() },
                                    onSelectSaveFolder = { folderPickerLauncher.launch(null) },
                                    onReloadFromFolder = { viewModel.reloadFromFolder() },
                                    onImportJson = {
                                        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onExportSessionJson = triggerExportSession,
                                    onDeleteSession = { viewModel.deleteCompletedSession(it) }
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    saveFolder = saveFolder,
                                    onToggleEquipment = { viewModel.toggleEquipment(it) },
                                    onApplyEquipmentPreset = { set, label -> viewModel.setAccessibleEquipment(set, label) },
                                    onToggleOnlyMyEquipment = { viewModel.setOnlyShowMyEquipment(it) },
                                    onChangeDefaultWeightUnit = { viewModel.setDefaultWeightUnit(it) },
                                    onSelectSaveFolder = { folderPickerLauncher.launch(null) },
                                    onReloadFromFolder = { viewModel.reloadFromFolder() },
                                    onRestoreStarterTemplates = { viewModel.restoreStarterTemplates() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSetupScreen(
    onSelectFolder: () -> Unit,
    onBrowseReadOnly: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp)),
            colors = CardDefaults.cardColors(containerColor = SlateCard),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(CoralContainer)
                        .border(1.dp, CoralPrimary.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "VibeGym Storage Folder",
                        tint = CoralPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = "Choose Your VibeGym Folder",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "VibeGym saves everything directly in a folder you choose—nothing is stored inside the app.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateElevated, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Files stored in your selected folder:",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• vibegym_templates.json  (edited & custom sessions)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary
                    )
                    Text(
                        text = "• vibegym_settings.json  (your equipment & defaults)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary
                    )
                    Text(
                        text = "• trainings/*.json  (completed calendar logs & weights)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onSelectFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPrimary,
                        contentColor = OnAccent
                    )
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Select Storage Folder", style = MaterialTheme.typography.titleMedium, color = OnAccent, fontWeight = FontWeight.Bold)
                }

                TextButton(onClick = onBrowseReadOnly) {
                    Text("Browse Read-Only for Now", color = TextMuted)
                }
            }
        }
    }
}
