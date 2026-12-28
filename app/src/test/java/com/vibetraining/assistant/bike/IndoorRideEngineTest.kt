package com.vibetraining.assistant.bike

import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.ble.TrainerData
import com.vibetraining.assistant.bike.ble.TrainerLink
import com.vibetraining.assistant.bike.data.BikeStrava
import com.vibetraining.assistant.bike.session.IndoorRideEngine
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.bike.session.RideSnapshot
import com.vibetraining.assistant.bike.session.RideStatus
import com.vibetraining.assistant.bike.session.Workout
import com.vibetraining.assistant.bike.session.WorkoutStep
import com.vibetraining.assistant.data.AppJson
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndoorRideEngineTest {
    private class FakeTrainer : TrainerLink {
        override val connectionState = MutableStateFlow(TrainerConnectionState.Idle)
        override val trainerData = MutableStateFlow(TrainerData())
        val grades = mutableListOf<Double>()
        val targets = mutableListOf<Int>()
        override fun setSimulationGrade(gradePercent: Double) { if (connectionState.value == TrainerConnectionState.Connected) grades += gradePercent }
        override fun setTargetPower(watts: Int) { if (connectionState.value == TrainerConnectionState.Connected) targets += watts }
    }

    private val workout = Workout("t", "Test", 3, listOf(WorkoutStep(60, 0.5), WorkoutStep(60, 1.1), WorkoutStep(60, 0.5)))
    private val trainer = FakeTrainer()
    private val hr = MutableStateFlow(0)
    private var now = 1_000_000L

    private fun engine(demo: Boolean, mode: ResistanceMode = ResistanceMode.ERG) =
        IndoorRideEngine(workout, trainer, 75.0, 200, mode, heartRate = hr, demo = demo, clock = { now })

    private fun IndoorRideEngine.ride(seconds: Int, watts: Int? = null) = repeat(seconds * 4) {
        now += 250
        if (watts != null) trainer.trainerData.value = TrainerData(watts, 90, hasPower = true, updatedAtMillis = now)
        tick(0.25)
    }

    private fun connect() { trainer.connectionState.value = TrainerConnectionState.Connected }
    private fun drop() { trainer.connectionState.value = TrainerConnectionState.Disconnected; trainer.trainerData.value = TrainerData() }

    @Test
    fun `a trainer that drops records zero, and real power again once it is back`() {
        connect()
        val e = engine(demo = false)
        e.ride(10, watts = 150)
        assertEquals(150, e.state.value.powerWatts)
        drop()
        e.ride(10)
        assertEquals(0, e.state.value.powerWatts)
        assertEquals(0, e.state.value.cadenceRpm)
        assertTrue(e.state.value.trainerLost)
        assertEquals(10, e.lostSeconds)
        connect()
        val sentBefore = trainer.targets.size
        e.ride(10, watts = 140)
        assertEquals(140, e.state.value.powerWatts)
        assertFalse(e.state.value.trainerLost)
        assertTrue("the target is sent again", trainer.targets.size > sentBefore)
        val watts = e.recorder.snapshot().map { it.powerWatts }.toSet()
        assertEquals(setOf(150, 0, 140), watts)
    }

    @Test
    fun `gears are sent again after a reconnect`() {
        connect()
        val e = engine(demo = false, mode = ResistanceMode.GEARS)
        e.ride(2, watts = 100)
        drop(); e.ride(2)
        trainer.grades.clear()
        connect(); e.ride(1, watts = 100)
        assertTrue(trainer.grades.isNotEmpty())
    }

    @Test
    fun `a trainer that goes silent without dropping stops counting`() {
        connect()
        val e = engine(demo = false)
        e.ride(5, watts = 200)
        e.ride(10)
        assertEquals(0, e.state.value.powerWatts)
        assertTrue(e.state.value.trainerLost)
    }

    @Test
    fun `a ride waiting for its trainer has no power, a demo ride does`() {
        val waiting = engine(demo = false).also { it.ride(5) }
        assertEquals(0, waiting.state.value.powerWatts)
        assertTrue(waiting.state.value.trainerLost)
        val demo = engine(demo = true).also { it.ride(5) }
        assertTrue(demo.state.value.powerWatts > 0)
        assertFalse(demo.recordedWithTrainer)
    }

    @Test
    fun `a trainer joining a demo ride clears the made-up power`() {
        val e = engine(demo = true)
        e.ride(20)
        connect()
        e.ride(5, watts = 180)
        assertTrue(e.recordedWithTrainer)
        assertEquals(setOf(0, 180), e.recorder.snapshot().map { it.powerWatts }.toSet())
        assertFalse(e.state.value.demo)
    }

    @Test
    fun `a stored ride comes back as it was`() {
        connect()
        val e = engine(demo = false, mode = ResistanceMode.GEARS)
        e.shiftUp()
        e.ride(70, watts = 160)
        val text = AppJson.compact.encodeToString(RideSnapshot.serializer(), e.snapshot())
        val back = IndoorRideEngine.from(AppJson.compact.decodeFromString(RideSnapshot.serializer(), text), trainer)
        val a = e.state.value; val b = back.state.value
        assertEquals(RideStatus.Paused, b.status)
        assertEquals(a.elapsedMillis, b.elapsedMillis)
        assertEquals(a.distanceMeters, b.distanceMeters, 1e-6)
        assertEquals(a.gear, b.gear)
        assertEquals(a.avgPowerWatts, b.avgPowerWatts)
        assertEquals(a.workout?.activeIndex, b.workout?.activeIndex)
        assertEquals(a.workout?.steps?.first()?.avgWatts, b.workout?.steps?.first()?.avgWatts)
        assertEquals(e.recorder.snapshot(), back.recorder.snapshot())
        assertTrue(back.recordedWithTrainer)
        assertEquals(RideStatus.Finished, IndoorRideEngine.from(e.snapshot().copy(finished = true), trainer).state.value.status)
    }

    @Test
    fun `Strava saying duplicate means it has the ride`() {
        assertEquals(12345678901L, BikeStrava.duplicateOf("vibe.tcx duplicate of <a href='/activities/12345678901' target='_blank'>Ride</a>"))
        assertEquals(987654321L, BikeStrava.duplicateOf("vibe.tcx duplicate of activity 987654321"))
        assertNull(BikeStrava.duplicateOf("The file is empty"))
    }
}
