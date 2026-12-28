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
     *
     * Drive is only written after its copy was read and merged in. When Drive can't be read, or
     * its copy can't be understood, the change is kept on the phone and Drive is left as it is,
     * so a week note or check-in that Claude wrote there is never lost. When the Drive copy
     * changes while we merge, it is read and merged again before writing.
     */
    suspend fun update(context: Context, change: (ChicagoLog) -> ChicagoLog): String? = mutex.withLock {
        init(context)
        val start = ChicagoPlan.START.minusDays(7)
        val strava = ActivityStore.activities.value.values.filter { !it.date.isBefore(start) }
        var applied = false
        var unreadable = false
        val result = withTimeoutOrNull(120_000) {
            DriveMirror.sync(context, CHICAGO_LOG_FILE) { remoteText ->
                val remote = remoteText?.let { ChicagoLog.parseOrNull(it) }
                unreadable = remoteText != null && remote == null
                val base = if (remote != null) merge(_log.value, remote) else _log.value
                val json = writePhone(change(base.withActivities(strava)))
                applied = true
                if (unreadable) null else json
            }
        }
        // Drive couldn't be read in time (or at all): keep the change on the phone.
        if (!applied) writePhone(change(_log.value.withActivities(strava)))
        when {
            result == MirrorResult.SAVED -> null
            result == MirrorResult.NOT_SIGNED_IN -> "Saved on this phone. Sign in to Google to copy it to Drive."
            unreadable -> "Saved on this phone. The Drive copy couldn't be read, so it was left as it is."
            else -> "Saved on this phone; Drive didn't take it yet."
        }
    }

    private suspend fun readDrive(context: Context): String? {
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return null
        return withTimeoutOrNull(60_000) { drive.read(CHICAGO_LOG_FILE) }?.getOrNull()?.text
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
