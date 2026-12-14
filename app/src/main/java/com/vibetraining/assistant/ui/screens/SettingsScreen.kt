package com.vibetraining.assistant.ui.screens

import com.vibetraining.assistant.ui.theme.ScreenTitle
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
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.update.AppUpdater
import com.vibetraining.assistant.update.UpdateState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }

    val updateState by AppUpdater.state.collectAsState()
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Strava API",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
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

            Button(
                onClick = {
                    scope.launch {
                        prefsManager.saveStravaCredentials(clientId.trim(), clientSecret.trim())
                        snackbarHost.showSnackbar("Saved")
                    }
                },
                enabled = hasChanges,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save")
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(
                text = "Google Drive",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Drive access uses your Google account sign-in on the Training and Compare screens.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(
                text = "Coach Review",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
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

            Button(
                onClick = {
                    scope.launch {
                        prefsManager.saveCoachTrigger(coachUrl.trim(), coachToken.trim())
                        snackbarHost.showSnackbar("Saved")
                    }
                },
                enabled = coachChanged,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save")
            }

            HorizontalDivider()
            Text("App version", style = MaterialTheme.typography.titleMedium)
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
                OutlinedButton(onClick = { AppUpdater.check(context) }) { Text("Check for updates") }
                if (updateAvailable != null) {
                    Button(onClick = { AppUpdater.update(context) }) { Text("Update") }
                }
            }
        }
    }
}
