package com.vibetraining.assistant.bike.session

/** A single recorded sample along the ride, used to build the export file. */
data class TrackPoint(
    val timeMillis: Long,
    val lat: Double,
    val lon: Double,
    val elevation: Double,
    val distanceMeters: Double,
    val speedKmh: Double,
    val powerWatts: Int,
    val cadenceRpm: Int,
    val heartRate: Int,
)

/**
 * Accumulates [TrackPoint]s during a ride so the finished activity can be
 * written to TCX and uploaded to Strava. Sampling is driven by the engine
 * (roughly once per second).
 */
class RideRecorder {
    private val points = ArrayList<TrackPoint>()
    var startTimeMillis: Long = 0L
        private set

    fun start(startMillis: Long, recorded: List<TrackPoint> = emptyList()) {
        points.clear()
        points.addAll(recorded)
        startTimeMillis = startMillis
    }

    /** Takes the power and cadence out of what was recorded so far (they were made up). */
    fun clearPower() {
        points.replaceAll { it.copy(powerWatts = 0, cadenceRpm = 0) }
    }

    fun add(point: TrackPoint) {
        points.add(point)
    }

    fun snapshot(): List<TrackPoint> = points.toList()

    val size: Int get() = points.size
}
