package com.vibetraining.assistant.bike.session

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Everything needed to carry on with a ride, or save it, after the app was closed: the workout,
 * where the ride was, and each recorded second. Written to the phone while riding and removed
 * once the ride is saved or thrown away.
 */
@Serializable
data class RideSnapshot(
    val startMillis: Long,
    val workoutId: String,
    val workoutName: String,
    val difficulty: Int = 3,
    val steps: List<Step> = emptyList(),
    val ftp: Int,
    val mode: String,
    val riderMassKg: Double,
    val demo: Boolean = false,
    val elapsedMs: Long = 0,
    val distance: Double = 0.0,
    val speedMs: Double = 0.0,
    val energyJoules: Double = 0.0,
    val stepEnergy: List<Double> = emptyList(),
    val stepTime: List<Double> = emptyList(),
    val gear: Int = 6,
    val trainerSeen: Boolean = false,
    /** Seconds with no trainer after one had been connected, recorded as 0 W. */
    val lostMs: Long = 0,
    val points: List<Point> = emptyList(),
    /** The ride was ended; what is left is saving it. */
    val finished: Boolean = false,
    /** It is in the training log. */
    val logged: Boolean = false,
    /** Strava has it. */
    val onStrava: Boolean = false,
    val stravaId: Long? = null,
    val effort: Int? = null,
    val pain: Map<String, Int>? = null,
    val savedAt: Long = 0,
) {
    @Serializable
    data class Step(val s: Int, val f: Double)

    /** One recorded second: ms since the start, metres, km/h, watts, rpm, bpm. */
    @Serializable
    data class Point(
        val t: Long,
        val d: Double,
        @SerialName("v") val kmh: Double,
        @SerialName("p") val watts: Int,
        @SerialName("c") val rpm: Int,
        @SerialName("h") val bpm: Int,
    )

    val workout: Workout get() = Workout(workoutId, workoutName, difficulty, steps.map { WorkoutStep(it.s, it.f) })
}
