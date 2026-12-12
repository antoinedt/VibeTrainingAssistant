package com.vibetraining.assistant.bike.data

import android.content.Context
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CHICAGO_LOG_FILE
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoLog
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.Kind
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * Adds a finished indoor ride to the Chicago log (chicago_log.json): the ride
 * itself plus a check-in carrying the workout, score and effort. When the ride
 * went to Strava, its Strava id is used so the next Strava sync merges with it
 * instead of adding a second copy.
 */
object BikeChicagoLog {
    data class Entry(
        val stravaId: Long?,
        val startMillis: Long,
        val name: String,
        val km: Double,
        val movingSec: Int,
        val avgHr: Double?,
        val hard: Boolean,
        val effort: Int,
        val note: String,
    )

    /** Returns a message for the user. */
    suspend fun add(context: Context, e: Entry): String {
        val drive = DriveService(context)
        val cache = File(context.filesDir, CHICAGO_LOG_FILE)
        val fromDrive = if (drive.isSignedIn()) withTimeoutOrNull(30_000) { drive.readFile(CHICAGO_LOG_FILE) }?.getOrNull() else null
        val base = ChicagoLog.parse(fromDrive ?: runCatching { cache.readText() }.getOrNull())

        val id = e.stravaId ?: -e.startMillis
        val start = Instant.ofEpochMilli(e.startMillis).atZone(java.time.ZoneId.systemDefault())
        val activity = CActivity(
            id = id,
            name = e.name,
            sport = "VirtualRide",
            date = start.toLocalDate(),
            start = start.toLocalDateTime().withNano(0).toString(),
            km = e.km,
            movingSec = e.movingSec,
            elevM = 0.0,
            avgHr = e.avgHr,
            effort = null,
        )
        val checkIn = CheckIn(
            id = id,
            date = LocalDate.now().toString(),
            type = if (e.hard) Kind.HARD_BIKE else Kind.BIKE,
            effort = e.effort,
            pain = 0,
            where = emptyList(),
            note = e.note,
            savedAt = Instant.now().toString(),
        )
        val log = base.withActivities(listOf(activity)).withCheckIn(checkIn)
        val json = log.toJson()
        runCatching { cache.writeText(json) }
        if (!drive.isSignedIn()) return "Saved in the Chicago log on this phone. Open Chicago 2027 once to sign in to Drive."
        val res = withTimeoutOrNull(30_000) { drive.writeFile(CHICAGO_LOG_FILE, json) }
        return if (res?.isSuccess == true) "Added to the Chicago log." else "Saved on this phone; Drive didn't take it yet."
    }
}
