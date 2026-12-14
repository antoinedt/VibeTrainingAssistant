package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The one copy of your Strava activities on the phone (all sports since Jan 1, 2025).
 * Calendar and Chicago both read it, and a sync from either one fills it for both,
 * so their numbers always agree.
 */
object ActivityStore {
    val SYNC_FROM: LocalDate = LocalDate.of(2025, 1, 1)
    private const val FILE = "strava_activities.json"
    /** The Calendar's own cache before this store existed; read once to seed it. */
    private const val OLD_CALENDAR_FILE = "calendar_activities.json"

    private val _activities = MutableStateFlow<Map<Long, CActivity>>(emptyMap())
    val activities: StateFlow<Map<Long, CActivity>> = _activities.asStateFlow()
    private var loaded = false

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val dir = context.applicationContext.filesDir
        val file = File(dir, FILE).takeIf { it.exists() } ?: File(dir, OLD_CALENDAR_FILE)
        _activities.value = read(file)
    }

    /** Fetches what's new from Strava. Returns how many activities were new. */
    suspend fun sync(context: Context, onStatus: (String) -> Unit = {}): Int {
        init(context)
        val token = StravaConnection.accessToken(context, onStatus = onStatus)
        val current = _activities.value
        val from = current.values.maxOfOrNull { it.date }?.minusDays(3) ?: SYNC_FROM
        onStatus(if (current.isEmpty()) "Fetching all activities since ${SYNC_FROM.year}…" else "Fetching new activities…")
        val after = from.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
        val fresh = StravaService.listActivitiesAfter(token, after).map { CActivity.fromStrava(it) }
        val added = fresh.count { it.id !in current }
        val merged = current + fresh.associateBy { it.id }
        write(File(context.applicationContext.filesDir, FILE), merged)
        _activities.value = merged
        return added
    }

    private fun read(file: File): Map<Long, CActivity> = runCatching {
        val arr = JSONObject(file.readText()).getJSONArray("activities")
        (0 until arr.length()).map { CActivity.fromJson(arr.getJSONObject(it)) }.associateBy { it.id }
    }.getOrDefault(emptyMap())

    private fun write(file: File, acts: Map<Long, CActivity>) {
        val arr = JSONArray()
        acts.values.sortedBy { it.start }.forEach { arr.put(it.toJson()) }
        runCatching { file.writeText(JSONObject().put("version", 1).put("activities", arr).toString()) }
    }
}
