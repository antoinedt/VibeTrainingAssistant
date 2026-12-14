package com.vibetraining.assistant.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.vibetraining.assistant.bike.data.BikeSettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Thrown when the Strava keys haven't been entered in Settings yet. */
class StravaNotConfigured : IllegalStateException("Add your Strava keys in Settings first.")

/**
 * The one place the app talks to Strava's sign-in. Every section asks this for a token:
 * the first time it opens Strava's permission page (read and upload together), later it
 * refreshes the token when it's about to expire. Calendar, Chicago, Training Log and the
 * indoor bike used to each carry their own copy of this.
 */
object StravaConnection {

    suspend fun isConfigured(context: Context): Boolean {
        val p = PreferencesManager(context).preferences.first()
        return p.stravaClientId.isNotBlank() && p.stravaClientSecret.isNotBlank()
    }

    /**
     * A valid access token. [needUpload] forces one new permission page for connections
     * made before uploads were part of the request.
     */
    suspend fun accessToken(
        context: Context,
        needUpload: Boolean = false,
        onStatus: (String) -> Unit = {},
    ): String {
        val prefsManager = PreferencesManager(context)
        val p = prefsManager.preferences.first()
        if (p.stravaClientId.isBlank() || p.stravaClientSecret.isBlank()) throw StravaNotConfigured()
        val bike = BikeSettingsStore(context)
        val canUpload = bike.settings.first().stravaCanWrite
        val now = System.currentTimeMillis() / 1000

        if (p.stravaRefreshToken.isBlank() || (needUpload && !canUpload)) {
            onStatus(if (needUpload) "Allow uploads in Strava, then come back here…" else "Connecting to Strava…")
            while (StravaAuthBus.codes.tryReceive().isSuccess) { /* drop stale codes */ }
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(StravaService.authorizeUrl(p.stravaClientId)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            val code = withTimeoutOrNull(180_000) { StravaAuthBus.codes.receive() }
            if (code.isNullOrBlank()) error("Strava permission wasn't given.")
            val t = StravaService.exchangeCode(p.stravaClientId, p.stravaClientSecret, code)
            prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
            // The permission page asks for reading and uploading together.
            bike.saveStravaCanWrite(true)
            return t.accessToken
        }
        if (p.stravaExpiresAt - 60 <= now) {
            onStatus("Refreshing the Strava connection…")
            val t = StravaService.refresh(p.stravaClientId, p.stravaClientSecret, p.stravaRefreshToken)
            prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
            return t.accessToken
        }
        return p.stravaAccessToken
    }
}
