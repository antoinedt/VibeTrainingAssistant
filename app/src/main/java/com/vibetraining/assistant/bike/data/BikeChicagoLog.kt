package com.vibetraining.assistant.bike.data

import android.content.Context
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoLogStore
import com.vibetraining.assistant.data.Kind
import java.time.Instant
import java.time.LocalDate

/**
 * Adds a finished indoor ride to the Chicago log (chicago_log.json): the ride
 * itself plus a check-in carrying the workout, score, effort and pain. When the ride
 * went to Strava, its Strava id is used so the next Strava sync merges with it
 * instead of adding a second copy. Adding the same ride again updates it, and moves
 * it to its Strava id if a retry got it there.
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
        val pain: Map<String, Int>? = null,
    )

    /** Returns a message for the user. */
    suspend fun add(context: Context, e: Entry): String {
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
            note = e.note,
            savedAt = Instant.now().toString(),
        ).withPain(e.pain)
        val msg = ChicagoLogStore.update(context) { log ->
            val moved = if (e.stravaId != null) log.rekeyed(-e.startMillis, e.stravaId) else log
            val kept = moved.checkins[id]
            moved.withActivities(listOf(activity)).withCheckIn(
                kept?.copy(type = checkIn.type, effort = checkIn.effort, note = checkIn.note, savedAt = checkIn.savedAt)
                    ?.withPain(e.pain) ?: checkIn
            )
        }
        return msg ?: "Added to the Chicago log."
    }
}
