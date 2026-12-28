package com.vibetraining.assistant.gym

import com.vibetraining.assistant.gym.data.CompletedExerciseLog
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.CompletedSetLog
import com.vibetraining.assistant.gym.data.NextStep
import com.vibetraining.assistant.gym.data.StrengthProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrengthProgressTest {
    private fun session(day: Int, weight: Double?, vararg reps: Int, unit: String = "kg", id: String = "squat", usesWeight: Boolean = true) =
        CompletedSession(
            sessionName = "Legs", date = "2026-12-%02d".format(day), startedAt = "2026-12-%02dT18:00:00".format(day),
            completedAt = "2026-12-%02dT19:00:00".format(day), durationSeconds = 3600, weightUnit = unit,
            exercises = listOf(
                CompletedExerciseLog(id, id, "Legs", usesWeight, sets = reps.mapIndexed { i, r ->
                    CompletedSetLog(i + 1, reps = r, weight = weight, weightUnit = unit)
                }),
            ),
        )

    private fun next(vararg s: CompletedSession, pain: Int? = null) =
        StrengthProgress.suggest(StrengthProgress.of(s.toList(), "squat")!!, targetSets = 3, targetReps = 8, legs = true, pain = pain)!!

    @Test
    fun `best sets and history`() {
        val p = StrengthProgress.of(listOf(session(10, 60.0, 5, 5, 5), session(3, 50.0, 8, 8, 8), session(17, 60.0, 6, 5, 5)), "squat")!!
        assertEquals(3, p.days.size)
        assertEquals(17, p.last.date.dayOfMonth)
        assertEquals(60.0, p.heaviest!!.topKg!!, 0.0)
        assertEquals(6, p.heaviest!!.topReps)
        assertEquals(72.0, p.bestE1rm!!.e1rmKg!!, 0.01)
        assertEquals("3 × 8 at 50 kg", StrengthProgress.setsLine(p.days.first()))
        assertEquals("6 at 60 kg, 5 at 60 kg, 5 at 60 kg", StrengthProgress.setsLine(p.last))
    }

    @Test
    fun `pounds are compared in kg`() {
        val p = StrengthProgress.of(listOf(session(3, 100.0, 8, unit = "lb"), session(5, 50.0, 8)), "squat")!!
        assertEquals(50.0, p.heaviest!!.topKg!!, 0.0)
        assertEquals(45.36, p.days.first().topKg!!, 0.01)
    }

    @Test
    fun `all reps done goes up one step`() {
        val s = next(session(3, 50.0, 8, 8, 8))
        assertEquals(NextStep.UP, s.step)
        assertEquals(52.5, s.weight, 0.0)
        assertEquals(105.0, next(session(3, 100.0, 9, 8, 8, unit = "lb")).weight, 0.0)
    }

    @Test
    fun `missed reps, missing sets or pain keep the weight`() {
        assertEquals(50.0, next(session(3, 50.0, 8, 8, 7)).weight, 0.0)
        assertEquals(NextStep.SAME, next(session(3, 50.0, 8, 8)).step)
        assertEquals(NextStep.SAME, next(session(3, 50.0, 8, 8, 8), pain = 4).step)
        assertEquals(NextStep.UP, next(session(3, 50.0, 8, 8, 8), pain = 2).step)
    }

    @Test
    fun `well short twice goes down`() {
        val s = next(session(3, 50.0, 6, 5, 4), session(6, 50.0, 6, 5, 5))
        assertEquals(NextStep.DOWN, s.step)
        assertEquals(45.0, s.weight, 0.0)
    }

    @Test
    fun `bodyweight work has no suggestion`() {
        val p = StrengthProgress.of(listOf(session(3, null, 12, 15, id = "push", usesWeight = false)), "push")!!
        assertNull(StrengthProgress.suggest(p, 3, 10, legs = false, pain = null))
        assertEquals(15, p.mostReps!!.topReps)
        assertNull(p.heaviest)
    }
}
