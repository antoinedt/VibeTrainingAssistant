package com.vibetraining.assistant.bike.session

import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.ble.TrainerLink
import com.vibetraining.assistant.bike.physics.CyclingPhysics
import com.vibetraining.assistant.bike.physics.VirtualGears
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a workout block is, for the game's scenes. */
enum class BlockKind { WARMUP, HARD, EASY, COOLDOWN }

/** How the trainer resists. ERG holds the target for you; GEARS leaves it to you. */
enum class ResistanceMode { ERG, GEARS }

data class IndoorRideState(
    val status: RideStatus = RideStatus.NotStarted,
    val elapsedSeconds: Long = 0L,
    /** Same clock in milliseconds, so the game scrolls smoothly between ticks. */
    val elapsedMillis: Long = 0L,
    val sessionSeconds: Int = 0,
    val distanceMeters: Double = 0.0,
    val speedKmh: Double = 0.0,
    val powerWatts: Int = 0,
    val cadenceRpm: Int = 0,
    val heartRate: Int = 0,
    val gear: Int = 6,
    val gearCount: Int = 12,
    val avgPowerWatts: Int = 0,
    val energyKilojoules: Double = 0.0,
    val blockKind: BlockKind = BlockKind.WARMUP,
    /** 0 = right on the rider's wheel, 1 = far behind. Only falls on hard blocks when under target. */
    val chaserGap: Float = 1f,
    /** True while the 3 s average power is under the target band. */
    val underTarget: Boolean = false,
    /** The trainer isn't sending anything, so 0 W is recorded until it is back. */
    val trainerLost: Boolean = false,
    /** The power is made up because this ride has no trainer. */
    val demo: Boolean = false,
    val workout: WorkoutLive? = null,
)

/**
 * Plays one structured workout on a flat virtual road: no route, no map, no grade.
 * Ticks four times a second like the Bike app's RideEngine, keeps the same per-step
 * average and score, and adds what the game needs: the kind of each block, and a
 * chaser gap that closes while the rider is under target on a hard block.
 *
 * Power only comes from the trainer. When it drops, the ride goes on at 0 W until it is back.
 * A [demo] ride, started with no trainer, makes up power near the target to show the game;
 * if a trainer joins it, the made-up part is cleared.
 */
class IndoorRideEngine(
    val workout: Workout,
    private val trainer: TrainerLink,
    private val riderMassKg: Double,
    private val ftp: Int,
    val mode: ResistanceMode = ResistanceMode.GEARS,
    /** Fraction of the target that still counts as on target (0.05 = within 5 %). */
    private val tolerance: Double = 0.05,
    private val bikeMassKg: Double = 8.0,
    val gears: VirtualGears = VirtualGears(),
    private val heartRate: StateFlow<Int>? = null,
    demo: Boolean = false,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var demo = demo
    private val stepEnds: IntArray = run {
        var acc = 0
        IntArray(workout.steps.size) { i -> acc += workout.steps[i].seconds; acc }
    }
    private val kinds: List<BlockKind> = classify(workout)
    private val stepEnergy = DoubleArray(workout.steps.size)
    private val stepTime = DoubleArray(workout.steps.size)

    private val _state = MutableStateFlow(
        IndoorRideState(sessionSeconds = workout.totalSeconds, gear = gears.current, gearCount = gears.gearCount,
            blockKind = kinds.firstOrNull() ?: BlockKind.WARMUP, workout = live(0.0)),
    )
    val state: StateFlow<IndoorRideState> = _state.asStateFlow()

    val recorder = RideRecorder()

    private var loop: Job? = null
    private var speedMs = 0.0
    private var distance = 0.0
    private var elapsedMs = 0L
    private var energyJoules = 0.0
    private var lastRecordedSecond = -1L
    private var gap = 1.0
    private val recentPower = ArrayDeque<Int>()
    private var trainerSeen = false
    private var lostMs = 0L

    val recordedWithTrainer: Boolean get() = trainerSeen
    /** Whole seconds recorded at 0 W because the trainer had dropped. */
    val lostSeconds: Long get() = lostMs / 1000

    fun start(scope: CoroutineScope) {
        if (loop?.isActive == true) return
        // A ride picked up again keeps its start and what it recorded, and waits for Resume.
        if (recorder.startTimeMillis == 0L) {
            recorder.start(clock())
            _state.value = _state.value.copy(status = RideStatus.Running, demo = demo)
        }
        loop = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                if (_state.value.status != RideStatus.Running) continue
                tick(TICK_MS / 1000.0)
            }
        }
    }

    private fun activeStep(sec: Double): Int {
        val t = sec.toInt()
        if (stepEnds.isEmpty() || t >= stepEnds.last()) return -1
        return stepEnds.indexOfFirst { t < it }
    }

    private fun score(avg: Int, target: Int): Int {
        if (target <= 0) return 100
        val err = abs(avg - target).toDouble() / target
        return (100.0 * (1.0 - err)).coerceIn(0.0, 100.0).roundToInt()
    }

    private fun live(sec: Double): WorkoutLive {
        val active = activeStep(sec)
        val now = sec.toInt()
        var weighted = 0.0
        var counted = 0.0
        val steps = workout.steps.mapIndexed { i, s ->
            val target = workout.targetWatts(i, ftp)
            val status = when {
                active < 0 || i < active -> StepStatus.DONE
                i == active -> StepStatus.ACTIVE
                else -> StepStatus.PENDING
            }
            val remaining = if (i == active) (stepEnds[i] - now).coerceAtLeast(0) else s.seconds
            val avg = if (stepTime[i] > 0) (stepEnergy[i] / stepTime[i]).roundToInt() else 0
            val sc = if (status == StepStatus.DONE) score(avg, target) else 0
            if (status == StepStatus.DONE) { weighted += sc * s.seconds; counted += s.seconds }
            WorkoutStepLive(s.seconds, target, s.ftpFraction, status, remaining, avg, sc)
        }
        val target = if (active >= 0) workout.targetWatts(active, ftp) else 0
        val overall = if (counted > 0) (weighted / counted).roundToInt() else 0
        return WorkoutLive(workout.name, active, target, steps, overall, completed = active < 0)
    }

    internal fun tick(dt: Double) {
        val data = trainer.trainerData.value
        val connected = trainer.connectionState.value == TrainerConnectionState.Connected
        if (connected && demo) endDemo()
        // Connected but silent counts as gone too: the last reading must not repeat for ever.
        val hearing = connected && (data.updatedAtMillis == 0L || clock() - data.updatedAtMillis < SILENT_MS)
        if (connected) trainerSeen = true
        val lost = !hearing && !demo
        if (lost && trainerSeen) lostMs += (dt * 1000).toLong()
        val hr = heartRate?.value?.takeIf { it > 0 } ?: if (hearing) data.heartRate else 0

        val idx = activeStep(elapsedMs / 1000.0)
        val target = if (idx >= 0) workout.targetWatts(idx, ftp) else 0
        val kind = if (idx >= 0) kinds[idx] else BlockKind.COOLDOWN

        val power: Int
        val cadence: Int
        if (!demo) {
            power = if (hearing) data.powerWatts else 0
            cadence = if (hearing) data.cadenceRpm else 0
        } else {
            // Demo: follow the target in ERG; in GEARS the gear sets the watts,
            // so shifting is how you keep up, as on the real trainer.
            power = if (mode == ResistanceMode.ERG || idx < 0) target.coerceAtLeast(DEMO_WATTS)
                else (target + gears.demoPowerBonusWatts()).roundToInt().coerceAtLeast(0)
            cadence = if (power > 0) 85 else 0
        }
        speedMs = CyclingPhysics.stepSpeed(speed = speedMs, powerWatts = power.toDouble(), gradeFraction = 0.0, totalMassKg = riderMassKg + bikeMassKg, dtSeconds = dt)

        if (idx >= 0) { stepEnergy[idx] += power * dt; stepTime[idx] += dt }
        recentPower.addLast(power)
        while (recentPower.size > SMOOTH_TICKS) recentPower.removeFirst()
        val smooth = recentPower.average()

        val under = idx >= 0 && target > 0 && smooth < target * (1 - tolerance)
        gap = when {
            lost -> gap // not the rider's fault
            kind == BlockKind.HARD && under -> gap - CLOSE_PER_S * dt
            kind == BlockKind.HARD -> gap + OPEN_PER_S * dt
            else -> gap + RECOVER_PER_S * dt
        }.coerceIn(0.0, 1.0)

        // Sent on every tick (the trainer skips repeats), so a trainer that comes back gets it again.
        if (mode == ResistanceMode.GEARS) pushGears()
        else if (idx >= 0) trainer.setTargetPower(target)

        distance += CyclingPhysics.distanceStep(speedMs, dt)
        elapsedMs += (dt * 1000).toLong()
        energyJoules += power * dt
        val sec = elapsedMs / 1000

        _state.value = _state.value.copy(
            status = RideStatus.Running,
            elapsedSeconds = sec,
            elapsedMillis = elapsedMs,
            distanceMeters = distance,
            speedKmh = CyclingPhysics.msToKmh(speedMs),
            powerWatts = power,
            cadenceRpm = cadence,
            heartRate = hr,
            gear = gears.current,
            avgPowerWatts = if (sec > 0) (energyJoules / sec).toInt() else 0,
            energyKilojoules = energyJoules / 1000.0,
            blockKind = kind,
            chaserGap = gap.toFloat(),
            underTarget = under && !lost,
            trainerLost = lost,
            demo = demo,
            workout = live(elapsedMs / 1000.0),
        )

        if (sec != lastRecordedSecond) {
            lastRecordedSecond = sec
            recorder.add(
                TrackPoint(recorder.startTimeMillis + elapsedMs, 0.0, 0.0, 0.0, distance,
                    CyclingPhysics.msToKmh(speedMs), power, cadence, hr),
            )
        }
    }

    /** A trainer joined a demo ride: from here on it's real, and the made-up power goes. */
    private fun endDemo() {
        demo = false
        recorder.clearPower()
        energyJoules = 0.0
        stepEnergy.fill(0.0)
        recentPower.clear()
    }

    /** The ride as it stands, to write to the phone. */
    fun snapshot(): RideSnapshot = RideSnapshot(
        startMillis = recorder.startTimeMillis,
        workoutId = workout.id,
        workoutName = workout.name,
        difficulty = workout.difficulty,
        steps = workout.steps.map { RideSnapshot.Step(it.seconds, it.ftpFraction) },
        ftp = ftp,
        mode = mode.name,
        riderMassKg = riderMassKg,
        demo = demo,
        elapsedMs = elapsedMs,
        distance = distance,
        speedMs = speedMs,
        energyJoules = energyJoules,
        stepEnergy = stepEnergy.toList(),
        stepTime = stepTime.toList(),
        gear = gears.current,
        trainerSeen = trainerSeen,
        lostMs = lostMs,
        points = recorder.snapshot().map {
            RideSnapshot.Point(it.timeMillis - recorder.startTimeMillis, it.distanceMeters, it.speedKmh, it.powerWatts, it.cadenceRpm, it.heartRate)
        },
        finished = _state.value.status == RideStatus.Finished,
        savedAt = clock(),
    )

    /** Puts a stored ride back: ended if it was ended, else paused where it was. */
    private fun restore(r: RideSnapshot) {
        recorder.start(r.startMillis, r.points.map {
            TrackPoint(r.startMillis + it.t, 0.0, 0.0, 0.0, it.d, it.kmh, it.watts, it.rpm, it.bpm)
        })
        elapsedMs = r.elapsedMs
        distance = r.distance
        speedMs = r.speedMs
        energyJoules = r.energyJoules
        r.stepEnergy.take(stepEnergy.size).forEachIndexed { i, v -> stepEnergy[i] = v }
        r.stepTime.take(stepTime.size).forEachIndexed { i, v -> stepTime[i] = v }
        gears.selectGear(r.gear)
        trainerSeen = r.trainerSeen
        lostMs = r.lostMs
        val sec = elapsedMs / 1000
        lastRecordedSecond = sec
        _state.value = _state.value.copy(
            status = if (r.finished) RideStatus.Finished else RideStatus.Paused,
            elapsedSeconds = sec,
            elapsedMillis = elapsedMs,
            distanceMeters = distance,
            gear = gears.current,
            avgPowerWatts = if (sec > 0) (energyJoules / sec).toInt() else 0,
            energyKilojoules = energyJoules / 1000.0,
            blockKind = activeStep(elapsedMs / 1000.0).let { if (it >= 0) kinds[it] else BlockKind.COOLDOWN },
            demo = demo,
            workout = live(elapsedMs / 1000.0),
        )
    }

    private fun pushGears() = trainer.setSimulationGrade(CyclingPhysics.gradeToPercent(gears.gradeOffset()))

    fun shiftUp() { if (gears.shiftUp()) onShift() }
    fun shiftDown() { if (gears.shiftDown()) onShift() }
    private fun onShift() {
        if (mode == ResistanceMode.GEARS) pushGears()
        _state.value = _state.value.copy(gear = gears.current)
    }

    fun pause() { if (_state.value.status == RideStatus.Running) _state.value = _state.value.copy(status = RideStatus.Paused) }
    fun resume() { if (_state.value.status == RideStatus.Paused) _state.value = _state.value.copy(status = RideStatus.Running) }
    fun finish() { loop?.cancel(); loop = null; _state.value = _state.value.copy(status = RideStatus.Finished) }
    fun discard() { loop?.cancel(); loop = null }

    companion object {
        private const val TICK_MS = 250L
        private const val DEMO_WATTS = 120
        /** Trainers report about once a second; this long without a word means the link is dead. */
        private const val SILENT_MS = 5_000L

        /** The ride in [r], ready to carry on or to save. */
        fun from(r: RideSnapshot, trainer: TrainerLink, heartRate: StateFlow<Int>? = null): IndoorRideEngine =
            IndoorRideEngine(
                workout = r.workout,
                trainer = trainer,
                riderMassKg = r.riderMassKg,
                ftp = r.ftp,
                mode = runCatching { ResistanceMode.valueOf(r.mode) }.getOrDefault(ResistanceMode.GEARS),
                heartRate = heartRate,
                demo = r.demo,
            ).also { it.restore(r) }

        /** 3 s of ticks for the under-target check, so one weak pedal stroke doesn't count. */
        private const val SMOOTH_TICKS = 12
        /** Full gap to caught in about 20 s under target; back to safe in about 30 s on target. */
        private const val CLOSE_PER_S = 0.05
        private const val OPEN_PER_S = 0.033
        private const val RECOVER_PER_S = 0.1

        /**
         * Labels each step: steps at 85 % FTP or more are HARD; easier steps before the
         * first hard one are WARMUP, after the last hard one COOLDOWN, the rest EASY.
         * A workout with no hard step is warm-up, steady (EASY) and cool-down by thirds.
         */
        fun classify(w: Workout): List<BlockKind> {
            val hard = w.steps.map { it.ftpFraction >= 0.85 }
            val first = hard.indexOf(true)
            val last = hard.lastIndexOf(true)
            if (first < 0) {
                return w.steps.indices.map { i ->
                    when {
                        i == 0 && w.steps.size > 1 -> BlockKind.WARMUP
                        i == w.steps.lastIndex && w.steps.size > 1 -> BlockKind.COOLDOWN
                        else -> BlockKind.EASY
                    }
                }
            }
            return w.steps.indices.map { i ->
                when {
                    hard[i] -> BlockKind.HARD
                    i < first -> BlockKind.WARMUP
                    i > last -> BlockKind.COOLDOWN
                    else -> BlockKind.EASY
                }
            }
        }
    }
}
