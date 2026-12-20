package com.vibetraining.assistant.bike.export

import com.garmin.fit.Activity
import com.garmin.fit.ActivityMesg
import com.garmin.fit.DateTime
import com.garmin.fit.Event
import com.garmin.fit.EventMesg
import com.garmin.fit.EventType
import com.garmin.fit.FileEncoder
import com.garmin.fit.FileIdMesg
import com.garmin.fit.Fit
import com.garmin.fit.LapMesg
import com.garmin.fit.LapTrigger
import com.garmin.fit.Manufacturer
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.SessionTrigger
import com.garmin.fit.Sport
import com.garmin.fit.SubSport
import com.vibetraining.assistant.bike.session.TrackPoint
import java.io.File
import java.util.Date
import java.util.TimeZone

/**
 * Writes a recorded ride as a FIT activity (indoor cycling) with the official
 * Garmin FIT SDK. Garmin Connect's Import page takes FIT more reliably than TCX.
 * The file says it was made by a development app (not a Garmin device).
 */
object FitWriter {

    fun write(target: File, points: List<TrackPoint>) {
        val start = points.firstOrNull()?.timeMillis ?: System.currentTimeMillis()
        val end = points.lastOrNull()?.timeMillis ?: start
        val totalSec = ((end - start) / 1000.0).toFloat().coerceAtLeast(0f)
        val distance = (points.lastOrNull()?.distanceMeters ?: 0.0).toFloat()
        val hrs = points.map { it.heartRate }.filter { it > 0 }
        val cads = points.map { it.cadenceRpm }.filter { it > 0 }
        val powers = points.map { it.powerWatts }
        val avgPower = if (powers.isEmpty()) 0 else powers.average().toInt()
        val maxPower = powers.maxOrNull() ?: 0
        val maxSpeed = ((points.maxOfOrNull { it.speedKmh } ?: 0.0) / 3.6).toFloat()
        val avgSpeed = if (totalSec > 0f) distance / totalSec else 0f
        val workJoules = powers.sumOf { it.toLong() } // one point per second
        val kcal = (workJoules / 1000.0).toInt() // ~1 kcal per kJ of work on the bike

        val startDt = DateTime(Date(start))
        val endDt = DateTime(Date(end))

        val enc = FileEncoder(target, Fit.ProtocolVersion.V2_0)
        try {
            enc.write(FileIdMesg().apply {
                type = com.garmin.fit.File.ACTIVITY
                manufacturer = Manufacturer.DEVELOPMENT
                product = 1
                serialNumber = 1L
                timeCreated = startDt
                productName = "Vibe Training"
            })
            enc.write(EventMesg().apply {
                timestamp = startDt
                event = Event.TIMER
                eventType = EventType.START
            })
            for (p in points) {
                enc.write(RecordMesg().apply {
                    timestamp = DateTime(Date(p.timeMillis))
                    this.distance = p.distanceMeters.toFloat()
                    speed = (p.speedKmh / 3.6).toFloat()
                    power = p.powerWatts.coerceAtLeast(0)
                    if (p.cadenceRpm > 0) cadence = p.cadenceRpm.coerceAtMost(254).toShort()
                    if (p.heartRate > 0) heartRate = p.heartRate.coerceAtMost(254).toShort()
                })
            }
            enc.write(EventMesg().apply {
                timestamp = endDt
                event = Event.TIMER
                eventType = EventType.STOP_ALL
            })
            enc.write(LapMesg().apply {
                messageIndex = 0
                timestamp = endDt
                startTime = startDt
                event = Event.LAP
                eventType = EventType.STOP
                lapTrigger = LapTrigger.SESSION_END
                sport = Sport.CYCLING
                subSport = SubSport.INDOOR_CYCLING
                totalElapsedTime = totalSec
                totalTimerTime = totalSec
                totalDistance = distance
                this.avgSpeed = avgSpeed
                this.maxSpeed = maxSpeed
                this.avgPower = avgPower
                this.maxPower = maxPower
                totalWork = workJoules
                totalCalories = kcal
                if (hrs.isNotEmpty()) { avgHeartRate = hrs.average().toInt().toShort(); maxHeartRate = hrs.max().toShort() }
                if (cads.isNotEmpty()) { avgCadence = cads.average().toInt().toShort(); maxCadence = cads.max().coerceAtMost(254).toShort() }
            })
            enc.write(SessionMesg().apply {
                messageIndex = 0
                timestamp = endDt
                startTime = startDt
                event = Event.SESSION
                eventType = EventType.STOP
                trigger = SessionTrigger.ACTIVITY_END
                sport = Sport.CYCLING
                subSport = SubSport.INDOOR_CYCLING
                totalElapsedTime = totalSec
                totalTimerTime = totalSec
                totalDistance = distance
                this.avgSpeed = avgSpeed
                this.maxSpeed = maxSpeed
                this.avgPower = avgPower
                this.maxPower = maxPower
                totalWork = workJoules
                totalCalories = kcal
                firstLapIndex = 0
                numLaps = 1
                if (hrs.isNotEmpty()) { avgHeartRate = hrs.average().toInt().toShort(); maxHeartRate = hrs.max().toShort() }
                if (cads.isNotEmpty()) { avgCadence = cads.average().toInt().toShort(); maxCadence = cads.max().coerceAtMost(254).toShort() }
            })
            enc.write(ActivityMesg().apply {
                timestamp = endDt
                totalTimerTime = totalSec
                numSessions = 1
                type = Activity.MANUAL
                event = Event.ACTIVITY
                eventType = EventType.STOP
                localTimestamp = endDt.timestamp + TimeZone.getDefault().getOffset(end) / 1000
            })
        } finally {
            enc.close()
        }
    }
}
