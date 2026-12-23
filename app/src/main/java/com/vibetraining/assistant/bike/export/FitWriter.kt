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
import com.garmin.fit.Intensity
import com.garmin.fit.LapMesg
import com.garmin.fit.LapTrigger
import com.garmin.fit.Manufacturer
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.SessionTrigger
import com.garmin.fit.Sport
import com.garmin.fit.SubSport
import com.garmin.fit.WktStepDuration
import com.garmin.fit.WktStepTarget
import com.garmin.fit.WorkoutMesg
import com.garmin.fit.WorkoutStepMesg
import com.vibetraining.assistant.bike.session.TrackPoint
import java.io.File
import java.util.Date
import java.util.TimeZone

/**
 * Writes a recorded ride as a FIT activity (indoor cycling) with the official
 * Garmin FIT SDK. Garmin Connect's Import page takes FIT more reliably than TCX.
 * Each workout step becomes its own lap, and the workout and its steps are
 * included so Garmin can show the intervals with their power targets.
 * The file says it was made by a development app (not a Garmin device).
 */
object FitWriter {

    /** Kind of workout block, mapped to the FIT lap/step intensity Garmin shows. */
    enum class StepKind { WARMUP, WORK, RECOVERY, COOLDOWN }

    /** One planned block of the workout that was ridden. */
    data class Step(val seconds: Int, val targetWatts: Int, val kind: StepKind)

    /** A slice of the ride: points [from, to) and the workout step it belongs to (or null). */
    private data class LapSlice(val from: Int, val to: Int, val stepIndex: Int?)

    /**
     * [rideStartMillis] is the ride clock's zero (points are stamped start + elapsed ride time),
     * so each workout step becomes its own lap. With no [steps] the ride is one lap.
     */
    fun write(
        target: File,
        points: List<TrackPoint>,
        rideStartMillis: Long? = null,
        workoutName: String? = null,
        steps: List<Step> = emptyList(),
    ) {
        val start = points.firstOrNull()?.timeMillis ?: System.currentTimeMillis()
        val end = points.lastOrNull()?.timeMillis ?: start
        val clockZero = rideStartMillis ?: (start - 1000)
        val slices = slices(points, clockZero, steps)

        val enc = FileEncoder(target, Fit.ProtocolVersion.V2_0)
        try {
            val startDt = dt(start)
            val endDt = dt(end)
            enc.write(FileIdMesg().apply {
                type = com.garmin.fit.File.ACTIVITY
                manufacturer = Manufacturer.DEVELOPMENT
                product = 1
                serialNumber = 1L
                timeCreated = startDt
                productName = "Vibe Training"
            })
            if (steps.isNotEmpty()) {
                enc.write(WorkoutMesg().apply {
                    wktName = (workoutName ?: "Vibe workout").take(40)
                    sport = Sport.CYCLING
                    subSport = SubSport.INDOOR_CYCLING
                    numValidSteps = steps.size
                })
                steps.forEachIndexed { i, st ->
                    enc.write(WorkoutStepMesg().apply {
                        messageIndex = i
                        wktStepName = label(st)
                        durationType = WktStepDuration.TIME
                        durationTime = st.seconds.toFloat()
                        targetType = WktStepTarget.POWER
                        targetValue = 0L
                        // FIT power targets above 1000 mean watts + 1000.
                        val w = st.targetWatts.coerceAtLeast(0).toLong()
                        customTargetPowerLow = 1000L + (w * 95 / 100)
                        customTargetPowerHigh = 1000L + (w * 105 / 100)
                        intensity = intensity(st.kind)
                    })
                }
            }
            enc.write(EventMesg().apply {
                timestamp = startDt
                event = Event.TIMER
                eventType = EventType.START
            })
            for (p in points) {
                enc.write(RecordMesg().apply {
                    timestamp = dt(p.timeMillis)
                    distance = p.distanceMeters.toFloat()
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

            // Laps, one per workout step that was ridden (plus any free riding after).
            var prevEnd: Long = start
            slices.forEachIndexed { li, sl ->
                val pts = points.subList(sl.from, sl.to)
                val lapStart = prevEnd
                val lapEnd = pts.last().timeMillis
                prevEnd = lapEnd
                val t = Totals(pts, (lapEnd - lapStart) / 1000f)
                enc.write(LapMesg().apply {
                    messageIndex = li
                    timestamp = dt(lapEnd)
                    startTime = dt(lapStart)
                    event = Event.LAP
                    eventType = EventType.STOP
                    lapTrigger = if (li == slices.lastIndex) LapTrigger.SESSION_END else LapTrigger.TIME
                    sport = Sport.CYCLING
                    subSport = SubSport.INDOOR_CYCLING
                    totalElapsedTime = t.seconds
                    totalTimerTime = t.seconds
                    totalDistance = t.distance
                    avgSpeed = t.avgSpeed
                    maxSpeed = t.maxSpeed
                    avgPower = t.avgPower
                    maxPower = t.maxPower
                    totalWork = t.work
                    totalCalories = t.kcal
                    t.avgHr?.let { avgHeartRate = it }
                    t.maxHr?.let { maxHeartRate = it }
                    t.avgCad?.let { avgCadence = it }
                    t.maxCad?.let { maxCadence = it }
                    if (sl.stepIndex != null) {
                        wktStepIndex = sl.stepIndex
                        intensity = intensity(steps[sl.stepIndex].kind)
                    } else {
                        intensity = Intensity.ACTIVE
                    }
                })
            }

            val total = Totals(points, ((end - start) / 1000f).coerceAtLeast(0f))
            enc.write(SessionMesg().apply {
                messageIndex = 0
                timestamp = endDt
                startTime = startDt
                event = Event.SESSION
                eventType = EventType.STOP
                trigger = SessionTrigger.ACTIVITY_END
                sport = Sport.CYCLING
                subSport = SubSport.INDOOR_CYCLING
                totalElapsedTime = total.seconds
                totalTimerTime = total.seconds
                totalDistance = total.distance
                avgSpeed = total.avgSpeed
                maxSpeed = total.maxSpeed
                avgPower = total.avgPower
                maxPower = total.maxPower
                totalWork = total.work
                totalCalories = total.kcal
                total.avgHr?.let { avgHeartRate = it }
                total.maxHr?.let { maxHeartRate = it }
                total.avgCad?.let { avgCadence = it }
                total.maxCad?.let { maxCadence = it }
                firstLapIndex = 0
                numLaps = slices.size
            })
            enc.write(ActivityMesg().apply {
                timestamp = endDt
                totalTimerTime = total.seconds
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

    /** Splits points by workout step, using each point's elapsed ride time. */
    private fun slices(points: List<TrackPoint>, clockZero: Long, steps: List<Step>): List<LapSlice> {
        if (points.isEmpty()) return emptyList()
        if (steps.isEmpty()) return listOf(LapSlice(0, points.size, null))
        val ends = steps.runningFold(0) { acc, s -> acc + s.seconds }.drop(1)
        fun stepOf(p: TrackPoint): Int? {
            // A point stamped at second n closes the second (n-1, n], so it belongs to the step holding n-1.
            val sec = ((p.timeMillis - clockZero) / 1000L - 1).coerceAtLeast(0)
            val i = ends.indexOfFirst { sec < it }
            return if (i < 0) null else i
        }
        val out = ArrayList<LapSlice>()
        var from = 0
        var cur = stepOf(points[0])
        for (i in 1 until points.size) {
            val s = stepOf(points[i])
            if (s != cur) {
                out.add(LapSlice(from, i, cur))
                from = i
                cur = s
            }
        }
        out.add(LapSlice(from, points.size, cur))
        return out
    }

    private class Totals(pts: List<TrackPoint>, val seconds: Float) {
        val distance: Float = if (pts.isEmpty()) 0f
            else (pts.last().distanceMeters - (pts.first().distanceMeters - pts.first().speedKmh / 3.6)).toFloat().coerceAtLeast(0f)
        val avgSpeed: Float = if (seconds > 0f) distance / seconds else 0f
        val maxSpeed: Float = ((pts.maxOfOrNull { it.speedKmh } ?: 0.0) / 3.6).toFloat()
        private val powers = pts.map { it.powerWatts.coerceAtLeast(0) }
        val avgPower: Int = if (powers.isEmpty()) 0 else powers.average().toInt()
        val maxPower: Int = powers.maxOrNull() ?: 0
        val work: Long = powers.sumOf { it.toLong() } // one point per second
        val kcal: Int = (work / 1000.0).toInt() // ~1 kcal per kJ of work on the bike
        private val hrs = pts.map { it.heartRate }.filter { it > 0 }
        private val cads = pts.map { it.cadenceRpm }.filter { it > 0 }
        val avgHr: Short? = hrs.takeIf { it.isNotEmpty() }?.average()?.toInt()?.coerceAtMost(254)?.toShort()
        val maxHr: Short? = hrs.maxOrNull()?.coerceAtMost(254)?.toShort()
        val avgCad: Short? = cads.takeIf { it.isNotEmpty() }?.average()?.toInt()?.coerceAtMost(254)?.toShort()
        val maxCad: Short? = cads.maxOrNull()?.coerceAtMost(254)?.toShort()
    }

    private fun intensity(k: StepKind): Intensity = when (k) {
        StepKind.WARMUP -> Intensity.WARMUP
        StepKind.WORK -> Intensity.ACTIVE
        StepKind.RECOVERY -> Intensity.RECOVERY
        StepKind.COOLDOWN -> Intensity.COOLDOWN
    }

    private fun label(s: Step): String {
        val dur = if (s.seconds % 60 == 0) "${s.seconds / 60} min" else "${s.seconds} s"
        val what = when (s.kind) {
            StepKind.WARMUP -> "Warm-up"
            StepKind.WORK -> "Interval"
            StepKind.RECOVERY -> "Recovery"
            StepKind.COOLDOWN -> "Cool-down"
        }
        return "$what $dur @ ${s.targetWatts} W"
    }

    private fun dt(ms: Long) = DateTime(Date(ms))
}
