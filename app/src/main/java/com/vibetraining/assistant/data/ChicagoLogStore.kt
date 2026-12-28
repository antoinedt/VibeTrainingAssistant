package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * The Chicago log (chicago_log.json) on the phone, with its copy in the VibeTrainingAssistant
 * Drive folder that Claude reads to evaluate weeks and plan the next ones.
 *
 * Each save starts from the phone copy merged with the Drive copy (a check-in saved later wins),
 * adds every Strava activity since the plan started, then writes both copies.
 */
object ChicagoLogStore {
    private val _log = MutableStateFlow(ChicagoLog())
    val log: StateFlow<ChicagoLog> = _log.asStateFlow()
    private var file: File? = null
    private val mutex = Mutex()

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, CHICAGO_LOG_FILE)
        file = f
        _log.value = ChicagoLog.parse(runCatching { f.readText() }.getOrNull())
    }

    /** Check-ins by activity id. */
    val checkins: Map<Long, CheckIn> get() = _log.value.checkins

    /** Brings in what another phone or Claude wrote. Quiet when offline or not signed in. */
    suspend fun pull(context: Context) {
        mutex.withLock {
            init(context)
            val remote = readDrive(context)
            if (remote != null) writePhone(merge(_log.value, ChicagoLog.parse(remote)))
        }
    }

    /**
     * Applies [change] and saves the phone copy, then the Drive copy.
     * Returns null when Drive took it, or a short message for the user when it didn't.
     */
    suspend fun update(context: Context, change: (ChicagoLog) -> ChicagoLog): String? = mutex.withLock {
        init(context)
        val remote = readDrive(context)
        val base = if (remote != null) merge(_log.value, ChicagoLog.parse(remote)) else _log.value
        val start = ChicagoPlan.START.minusDays(7)
        val strava = ActivityStore.activities.value.values.filter { !it.date.isBefore(start) }
        val next = change(base.withActivities(strava))
        val json = writePhone(next)
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return@withLock "Saved on this phone. Sign in to Google to copy it to Drive."
        val res = withTimeoutOrNull(30_000) { drive.writeFile(CHICAGO_LOG_FILE, json) }
        if (res?.isSuccess == true) null else "Saved on this phone; Drive didn't take it yet."
    }

    private suspend fun readDrive(context: Context): String? {
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return null
        return withTimeoutOrNull(30_000) { drive.readFile(CHICAGO_LOG_FILE) }?.getOrNull()
    }

    /** After a Strava sync: an indoor ride that reached Strava another way stops showing twice. */
    suspend fun tidy(context: Context) {
        init(context)
        val log = _log.value
        if (log.activities.keys.none { it < 0 }) return
        val start = ChicagoPlan.START.minusDays(7)
        val strava = ActivityStore.activities.value.values.filter { !it.date.isBefore(start) }
        if (log.withActivities(strava).withoutDoubles().activities.keys.count { it < 0 } < log.activities.keys.count { it < 0 }) {
            update(context) { it }
        }
    }

    private suspend fun writePhone(raw: ChicagoLog): String = withContext(Dispatchers.IO) {
        val log = raw.withoutDoubles()
        _log.value = log
        val json = log.toJson()
        file?.let { f -> runCatching { f.writeText(json) } }
        json
    }

    /** Activities: both copies (the newer details win). Check-ins: the one saved last. Week notes: both, Drive first. */
    internal fun merge(phone: ChicagoLog, drive: ChicagoLog): ChicagoLog {
        val checkins = (phone.checkins.keys + drive.checkins.keys).associateWith { id ->
            val a = phone.checkins[id]
            val b = drive.checkins[id]
            when {
                a == null -> b!!
                b == null -> a
                else -> if (stamp(b) > stamp(a)) b else a
            }
        }
        return ChicagoLog(
            activities = drive.activities + phone.activities,
            checkins = checkins,
            notes = phone.notes + drive.notes,
        )
    }

    private fun stamp(c: CheckIn): String = maxOf(c.savedAt, c.answeredAt)
}
