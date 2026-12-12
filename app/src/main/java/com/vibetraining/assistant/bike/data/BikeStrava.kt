package com.vibetraining.assistant.bike.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.vibetraining.assistant.data.PreferencesManager
import com.vibetraining.assistant.data.StravaAuthBus
import com.vibetraining.assistant.data.StravaService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface StravaUploadResult {
    data class Success(val activityId: Long?) : StravaUploadResult
    object NotConfigured : StravaUploadResult
    data class Error(val message: String) : StravaUploadResult
}

/**
 * Uploads indoor rides to Strava with the app's existing Strava keys. Uploading
 * needs the activity:write permission, which the first Strava connection didn't
 * ask for, so the first upload opens Strava once to allow it.
 */
object BikeStrava {
    private const val UPLOAD_URL = "https://www.strava.com/api/v3/uploads"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** A token that can upload, opening Strava's permission page if needed. */
    private suspend fun writeToken(context: Context, onStatus: (String) -> Unit): String? {
        val prefsManager = PreferencesManager(context)
        val store = BikeSettingsStore(context)
        val p = prefsManager.preferences.first()
        if (p.stravaClientId.isBlank() || p.stravaClientSecret.isBlank()) return null
        val canWrite = store.settings.first().stravaCanWrite
        val now = System.currentTimeMillis() / 1000
        if (!canWrite || p.stravaRefreshToken.isBlank()) {
            onStatus("Allow uploads in Strava, then come back here…")
            while (StravaAuthBus.codes.tryReceive().isSuccess) { /* drain stale codes */ }
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(StravaService.authorizeUrl(p.stravaClientId)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            val code = withTimeoutOrNull(180_000) { StravaAuthBus.codes.receive() }
            if (code.isNullOrBlank()) error("Strava permission wasn't given.")
            val t = StravaService.exchangeCode(p.stravaClientId, p.stravaClientSecret, code)
            prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
            store.saveStravaCanWrite(true)
            return t.accessToken
        }
        if (p.stravaExpiresAt - 60 <= now) {
            val t = StravaService.refresh(p.stravaClientId, p.stravaClientSecret, p.stravaRefreshToken)
            prefsManager.saveStravaTokens(t.accessToken, t.refreshToken, t.expiresAt)
            return t.accessToken
        }
        return p.stravaAccessToken
    }

    suspend fun upload(
        context: Context,
        name: String,
        description: String,
        tcx: ByteArray,
        externalId: String,
        onStatus: (String) -> Unit,
    ): StravaUploadResult {
        val token = try {
            writeToken(context, onStatus) ?: return StravaUploadResult.NotConfigured
        } catch (e: Exception) {
            return StravaUploadResult.Error(e.message ?: "Strava sign-in failed")
        }
        onStatus("Uploading to Strava…")
        return withContext(Dispatchers.IO) {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("name", name)
                .addFormDataPart("description", description)
                .addFormDataPart("data_type", "tcx")
                .addFormDataPart("trainer", "1")
                .addFormDataPart("external_id", externalId)
                .addFormDataPart("file", "$externalId.tcx", tcx.toRequestBody("application/xml".toMediaType()))
                .build()
            val req = Request.Builder().url(UPLOAD_URL)
                .header("Authorization", "Bearer $token").post(body).build()
            val first: Result<JSONObject> = runCatching {
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (resp.code == 401 || resp.code == 403) {
                        BikeSettingsStore(context).saveStravaCanWrite(false)
                        return@use Result.failure<JSONObject>(
                            IllegalStateException("Strava didn't allow the upload. Tap Upload again and tick the upload box.")
                        )
                    }
                    if (!resp.isSuccessful) return@use Result.failure<JSONObject>(IllegalStateException("Upload failed (${resp.code})"))
                    Result.success(JSONObject(text))
                }
            }.getOrElse { Result.failure<JSONObject>(it) }
            val upload = first.getOrElse { return@withContext StravaUploadResult.Error(it.message ?: "Network error") }
            upload.optString("error").takeIf { it.isNotBlank() && it != "null" }?.let {
                return@withContext StravaUploadResult.Error(it)
            }
            val id = upload.optLong("id")
            repeat(15) {
                delay(2000)
                val status = runCatching {
                    client.newCall(
                        Request.Builder().url("$UPLOAD_URL/$id").header("Authorization", "Bearer $token").get().build()
                    ).execute().use { JSONObject(it.body?.string().orEmpty()) }
                }.getOrNull() ?: return@withContext StravaUploadResult.Error("Couldn't check the upload")
                status.optString("error").takeIf { it.isNotBlank() && it != "null" }?.let {
                    return@withContext StravaUploadResult.Error(it)
                }
                if (!status.isNull("activity_id") && status.optLong("activity_id") > 0) {
                    return@withContext StravaUploadResult.Success(status.optLong("activity_id"))
                }
            }
            StravaUploadResult.Success(null)
        }
    }
}
