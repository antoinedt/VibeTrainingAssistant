package com.vibetraining.assistant.bike.session

import com.vibetraining.assistant.bike.ble.HeartRateManager
import com.vibetraining.assistant.bike.ble.TrainerConnectionManager
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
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
    val workout: WorkoutLive? = null,
)

/**
 * Plays one structured workout on a flat virtual road: no route, no map, no grade.
 * Ticks four times a second like the Bike app's RideEngine, keeps the same per-step
 * average and score, and adds what the game needs: the kind of each block, and a
 * chaser gap that closes while the rider is under target on a hard block.
 */
class IndoorRideEngine(
    val workout: Workout,
    private val trainer: TrainerConnectionManager,
    private val riderMassKg: Double,
    private val ftp: Int,
    val mode: ResistanceMode = ResistanceMode.GEARS,
    /** Fraction of the target that still counts as on target (0.05 = within 5 %). */
    private val tolerance: Double = 0.05,
    private val bikeMassKg: Double = 8.0,
    val gears: VirtualGears = VirtualGears(),
    private val heartRateManager: HeartRateManager? = null,
) {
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
    private var trainerEverConnected = false

    val recordedWithTrainer: Boolean get() = trainerEverConnected

    fun start(scope: CoroutineScope) {
        if (loop?.isActive == true) return
        recorder.start(System.currentTimeMillis())
        _state.value = _state.value.copy(status = RideStatus.Running)
        if (mode == ResistanceMode.GEARS) pushGears()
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

    private fun tick(dt: Double) {
        val data = trainer.trainerData.value
        val connected = trainer.connectionState.value == TrainerConnectionState.Connected
        if (connected) trainerEverConnected = true
        val hr = heartRateManager?.heartRate?.value?.takeIf { it > 0 } ?: data.heartRate

        val idx = activeStep(elapsedMs / 1000.0)
        val target = if (idx >= 0) workout.targetWatts(idx, ftp) else 0
        val kind = if (idx >= 0) kinds[idx] else BlockKind.COOLDOWN

        val power: Int
        val cadence: Int
        if (connected) {
            power = data.powerWatts
            cadence = data.cadenceRpm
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
            kind == BlockKind.HARD && under -> gap - CLOSE_PER_S * dt
            kind == BlockKind.HARD -> gap + OPEN_PER_S * dt
            else -> gap + RECOVER_PER_S * dt
        }.coerceIn(0.0, 1.0)

        if (idx >= 0 && mode == ResistanceMode.ERG) trainer.setTargetPower(target)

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
            underTarget = under,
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
