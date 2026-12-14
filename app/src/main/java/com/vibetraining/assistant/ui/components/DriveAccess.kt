package com.vibetraining.assistant.ui.components

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.ui.screens.describe
import com.vibetraining.assistant.ui.screens.recoverableConsentIntent
import kotlinx.coroutines.launch

/**
 * Google sign-in and Drive permission, the same way in every section. Before this, Chicago,
 * Calendar, Training Log and Compare each carried their own copy.
 */
class DriveAccess internal constructor(
    private val signIn: (() -> Unit) -> Unit,
    private val failure: (Throwable?, String, () -> Unit) -> Unit,
) {
    /** Runs [then] once the phone is signed in to Google with Drive access. */
    fun ensureSignIn(then: () -> Unit) = signIn(then)

    /** Shows Google's permission screen when that's what failed (then retries), else a message. */
    fun handleFailure(e: Throwable?, what: String, retry: () -> Unit) = failure(e, what, retry)
}

@Composable
fun rememberDriveAccess(
    snackbar: SnackbarHostState,
    signInDeclined: String = "Google sign-in didn't finish.",
    /** Shows a failed sign-in somewhere other than the snackbar, such as a full-screen error. */
    onSignInFailed: ((String) -> Unit)? = null,
    /** Called when Google's permission screen is declined, after the snackbar. */
    onConsentDeclined: (() -> Unit)? = null,
): DriveAccess {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drive = remember { DriveService(context) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingConsent by remember { mutableStateOf<Intent?>(null) }
    var afterConsent by remember { mutableStateOf<(() -> Unit)?>(null) }

    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        val action = pendingAction
        pendingAction = null
        if (task.isSuccessful) action?.invoke()
        else {
            val code = (task.exception as? ApiException)?.statusCode
            val detail = code?.takeIf { it != GoogleSignInStatusCodes.SIGN_IN_CANCELLED }
                ?.let { " (code $it: ${GoogleSignInStatusCodes.getStatusCodeString(it)})" } ?: ""
            val msg = signInDeclined + detail
            if (onSignInFailed != null) onSignInFailed(msg) else scope.launch { snackbar.showSnackbar(msg) }
        }
    }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val retry = afterConsent
        afterConsent = null
        if (result.resultCode == Activity.RESULT_OK) retry?.invoke()
        else {
            onConsentDeclined?.invoke()
            scope.launch { snackbar.showSnackbar("Google Drive access was declined.") }
        }
    }
    LaunchedEffect(pendingConsent) {
        pendingConsent?.let { intent ->
            pendingConsent = null
            consentLauncher.launch(intent)
        }
    }

    return remember {
        DriveAccess(
            signIn = { then ->
                if (drive.isSignedIn()) then()
                else {
                    pendingAction = then
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestEmail()
                        .requestScopes(Scope(DriveScopes.DRIVE))
                        .build()
                    signInLauncher.launch(GoogleSignIn.getClient(context, gso).signInIntent)
                }
            },
            failure = { e, what, retry ->
                val consent = recoverableConsentIntent(e)
                if (consent != null) {
                    afterConsent = retry
                    pendingConsent = consent
                } else scope.launch { snackbar.showSnackbar("$what — ${describe(e)}") }
            },
        )
    }
}
