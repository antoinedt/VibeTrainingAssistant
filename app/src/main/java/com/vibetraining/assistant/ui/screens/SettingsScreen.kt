package com.vibetraining.assistant.ui.screens

import com.vibetraining.assistant.ui.theme.ScreenTitle
import com.vibetraining.assistant.ui.theme.SectionLabel
import com.vibetraining.assistant.ui.components.PrimaryButton
import com.vibetraining.assistant.ui.components.SecondaryButton
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.gym.ui.GymViewModel
import com.vibetraining.assistant.gym.ui.screens.GymSettingsSection
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.data.DriveDuplicates
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.update.AppUpdater
import com.vibetraining.assistant.update.UpdateState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onClickCheck: () -> Unit) {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }

    val gym: GymViewModel = viewModel(viewModelStoreOwner = context as ComponentActivity)
    val gymSettings by gym.settings.collectAsState()
    val gymFolder by gym.saveFolder.collectAsState()
    val gymStatus by gym.statusMessage.collectAsState()
    val gymFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) gym.onSaveFolderSelected(uri)
    }
    LaunchedEffect(gymStatus) {
        gymStatus?.let { snackbarHost.showSnackbar(it); gym.clearStatusMessage() }
    }

    val updateState by AppUpdater.state.collectAsState()
    val driveDuplicates by DriveDuplicates.names.collectAsState()
    val updateAvailable by AppUpdater.available.collectAsState()

    val prefs by prefsManager.preferences.collectAsState(
        initial = com.vibetraining.assistant.data.AppPreferences()
    )

    var clientId by remember(prefs.stravaClientId) { mutableStateOf(prefs.stravaClientId) }
    var clientSecret by remember(prefs.stravaClientSecret) { mutableStateOf(prefs.stravaClientSecret) }
    var secretVisible by remember { mutableStateOf(false) }

    var coachUrl by remember(prefs.coachFireUrl) { mutableStateOf(prefs.coachFireUrl) }
    var coachToken by remember(prefs.coachFireToken) { mutableStateOf(prefs.coachFireToken) }
    var coachTokenVisible by remember { mutableStateOf(false) }

    // Only enable Save when the fields differ from what's already stored, so an
    // unchanged form leaves the button greyed out and inert.
    val hasChanges = clientId.trim() != prefs.stravaClientId ||
        clientSecret.trim() != prefs.stravaClientSecret
    val coachChanged = coachUrl.trim() != prefs.coachFireUrl ||
        coachToken.trim() != prefs.coachFireToken

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = { ScreenTitle("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionLabel("Strava")
            Text(
                text = "Create an app at strava.com/settings/api to get your Client ID and Secret.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it },
                label = { Text("Client ID") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = clientSecret,
                onValueChange = { clientSecret = it },
                label = { Text("Client Secret") },
                singleLine = true,
                visualTransformation = if (secretVisible) VisualTransformation.None
                                       else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = { secretVisible = !secretVisible }) {
                        Text(if (secretVisible) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            PrimaryButton(
                "Save",
                onClick = {
                    scope.launch {
                        prefsManager.saveStravaCredentials(clientId.trim(), clientSecret.trim())
                        snackbarHost.showSnackbar("Saved")
                    }
                },
                enabled = hasChanges,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SectionLabel("Google Drive")
            Text(
                text = "All your training files live in the VibeTrainingAssistant folder: Chicago, the plan, gym sessions and your own bike workouts. Sign in with Google the first time a section asks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (driveDuplicates.isNotEmpty()) {
                Text(
                    text = "These files have more than one copy in the folder: " +
                        driveDuplicates.sorted().joinToString(", ") +
                        ". Vibe uses the one changed last. Remove the older copy in Google Drive to be sure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SectionLabel("Coach review")
            Text(
                text = "Create a routine at claude.ai/code/routines with an API trigger, then " +
                    "paste its /fire URL and token here. The Coach Review button uses them to " +
                    "start an analysis on demand.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = coachUrl,
                onValueChange = { coachUrl = it },
                label = { Text("Routine /fire URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = coachToken,
                onValueChange = { coachToken = it },
                label = { Text("Routine token") },
                singleLine = true,
                visualTransformation = if (coachTokenVisible) VisualTransformation.None
                                       else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = { coachTokenVisible = !coachTokenVisible }) {
                        Text(if (coachTokenVisible) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            PrimaryButton(
                "Save",
                onClick = {
                    scope.launch {
                        prefsManager.saveCoachTrigger(coachUrl.trim(), coachToken.trim())
                        snackbarHost.showSnackbar("Saved")
                    }
                },
                enabled = coachChanged,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionLabel("Gym")
            GymSettingsSection(
                settings = gymSettings,
                saveFolder = gymFolder,
                onToggleEquipment = { gym.toggleEquipment(it) },
                onApplyEquipmentPreset = { set, label -> gym.setAccessibleEquipment(set, label) },
                onToggleOnlyMyEquipment = { gym.setOnlyShowMyEquipment(it) },
                onChangeDefaultWeightUnit = { gym.setDefaultWeightUnit(it) },
                onImportOldFolder = { if (gymFolder != null) gym.importFromOldFolder() else gymFolderPicker.launch(null) },
                onSyncWithDrive = { gym.syncWithDrive() },
                onRestoreStarterTemplates = { gym.restoreStarterTemplates() }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionLabel("Zwift Click")
            Text(
                text = "Buttons do nothing? See live what the Click sends and where it goes wrong.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SecondaryButton("Troubleshoot the Click", onClick = onClickCheck, modifier = Modifier.fillMaxWidth())

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionLabel("App version")
            Text("You have ${AppUpdater.currentVersion(context)}.")
            val updateLine = when (val u = updateState) {
                UpdateState.Checking -> "Checking for updates…"
                UpdateState.UpToDate -> "You have the newest build."
                is UpdateState.Downloading -> "Downloading ${u.version}… ${(u.progress * 100).toInt()}%"
                is UpdateState.Installing -> "Installing ${u.version}…"
                is UpdateState.Failed -> u.message
                else -> updateAvailable?.let { "Version $it is available." }
            }
            updateLine?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Check for updates", onClick = { AppUpdater.check(context) })
                if (updateAvailable != null) {
                    PrimaryButton("Update", onClick = { AppUpdater.update(context) })
                }
            }
        }
    }
}
