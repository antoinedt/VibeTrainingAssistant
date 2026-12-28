package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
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
    /** One sync at a time: Home's own and the Calendar's button can meet. */
    private val mutex = Mutex()

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val dir = context.applicationContext.filesDir
        val file = File(dir, FILE).takeIf { it.exists() } ?: File(dir, OLD_CALENDAR_FILE)
        _activities.value = read(file)
    }

    /** Fetches what's new from Strava. Returns how many activities were new. */
    suspend fun sync(context: Context, onStatus: (String) -> Unit = {}): Int = mutex.withLock {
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
        added
    }

    @Serializable
    private data class StoreFile(val version: Int = 1, val activities: List<CActivityFile> = emptyList())

    private fun read(file: File): Map<Long, CActivity> = runCatching {
        AppJson.compact.decodeFromString(StoreFile.serializer(), file.readText()).activities
            .mapNotNull { runCatching { CActivity.fromFile(it) }.getOrNull() }.associateBy { it.id }
    }.getOrDefault(emptyMap())

    private fun write(file: File, acts: Map<Long, CActivity>) {
        val f = StoreFile(activities = acts.values.sortedBy { it.start }.map { it.toFile() })
        runCatching { file.writeText(AppJson.compact.encodeToString(StoreFile.serializer(), f)) }
    }
}
