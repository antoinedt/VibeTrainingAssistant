package com.vibetraining.assistant.road

import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.ChicagoOverrides
import com.vibetraining.assistant.data.ChicagoPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoadGameTest {
    private var id = 1L
    private fun run(d: LocalDate, km: Double, hour: Int = 7, elev: Double = 30.0) =
        CActivity(id++, "Run", "Run", d, "${d}T${"%02d".format(hour)}:10:00Z", km, (km * 330).toInt(), elev, 140.0, null)
    private fun lift(d: LocalDate) = CActivity(id++, "Weights", "WeightTraining", d, "${d}T18:00:00Z", 0.0, 2700, 0.0, null, null)

    private val start = LocalDate.of(2026, 12, 21)
    private val plan = ChicagoPlan.state.value.copy(start = start)

    private fun week(n: Int, runs: List<Pair<Int, Double>>, lifts: List<Int>) =
        start.plusWeeks((n - 1).toLong()).let { m -> runs.map { (d, k) -> run(m.plusDays(d.toLong()), k) } + lifts.map { lift(m.plusDays(it.toLong())) } }

    @Test
    fun aSensibleWinterGetsGoodGradesAndMovesAlong() {
        val acts = (1..6).flatMap { week(it, listOf(0 to 5.0, 2 to 5.0, 4 to 8.0, 6 to 4.0), listOf(1, 3)) }
        val (st, save) = RoadGame.compute(LocalDate.of(2027, 2, 3), acts, emptyList(), plan, ChicagoOverrides(), RoadSave())
        println("weeks=" + st.weeks.map { "${it.n}:${it.grade}:${it.score}:${it.settled}:${it.target.km}/${it.done.km}" })
        println("map=${st.mapKm} xp=${st.xp} level=${st.level} boss=${st.boss?.def?.key} past=${st.pastBosses.map { it.def.key + ":" + it.status }}")
        println("unlocked=${st.unlocked} lines=${st.weeks.map { it.line }}")
        assertTrue(st.started)
        assertEquals(6, st.weeks.count { it.settled })
        assertTrue(st.mapKm > 100)
        assertTrue(st.level >= 3)
        assertTrue("chaser_calico" in st.unlocked)
        assertTrue(save.verdicts.size == 6)
        // Grades stay as given, even if the data changes later.
        val (again, _) = RoadGame.compute(LocalDate.of(2027, 2, 3), acts.filter { it.date.isAfter(start.plusDays(6)) }, emptyList(), plan, ChicagoOverrides(), save)
        assertEquals(st.weeks.last().grade, again.weeks.last().grade)
    }

    @Test
    fun tooMuchTooSoonIsMarkedDown() {
        val acts = week(1, listOf(0 to 5.0, 2 to 5.0, 4 to 5.0), listOf(1, 3)) +
            week(2, listOf(0 to 12.0, 2 to 12.0, 4 to 22.0, 6 to 10.0), listOf(1, 3))
        val (st, _) = RoadGame.compute(LocalDate.of(2027, 1, 6), acts, emptyList(), plan, ChicagoOverrides(), RoadSave())
        val w2 = st.weeks.first { it.n == 2 }
        println("w2 ${w2.grade} ${w2.score} ${w2.line}")
        assertTrue(w2.grade == "C" || w2.grade == "D")
        assertTrue("chaser_oni" in st.unlocked)
    }

    @Test
    fun nothingBeforeTheStart() {
        val (st, save) = RoadGame.compute(LocalDate.of(2026, 12, 15), emptyList(), emptyList(), plan, ChicagoOverrides(), RoadSave())
        assertTrue(!st.started)
        assertEquals(1, st.level)
        assertTrue(save.verdicts.isEmpty())
    }

    @Test
    fun levelsAndBosses() {
        assertEquals(1, RoadGame.levelFor(0))
        assertEquals(2, RoadGame.levelFor(12))
        assertEquals(3, RoadGame.levelFor(48))
        assertEquals("storm", Bosses.forLevel(3).key)
        assertEquals("dragon", Bosses.forLevel(13).key)
        assertEquals("storm", Bosses.forLevel(15).key)
        assertTrue(Bosses.rematch(15))
    }

    @Test
    fun mergeKeepsFirstGradeAndSettledBoss() {
        val a = RoadSave(verdicts = listOf(SavedVerdict(1, "2026-12-21", "A", 90, "x", 20.0, 20.0, 3, 3, 2, savedAt = 1)),
            bosses = listOf(SavedBoss(3, "storm", "2027-01-05", "2027-01-05", "2027-01-11", "active", savedAt = 1)))
        val b = RoadSave(verdicts = listOf(SavedVerdict(1, "2026-12-21", "C", 60, "y", 10.0, 20.0, 1, 3, 0, savedAt = 5)),
            bosses = listOf(SavedBoss(3, "storm", "2027-01-05", "2027-01-05", "2027-01-11", "won", savedAt = 9)),
            unlocks = listOf(SavedUnlock("chaser_oni", "2027-01-03", true, 3)))
        val m = RoadStore.merge(a, b)
        assertEquals("A", m.verdicts.single().grade)
        assertEquals("won", m.bosses.single().status)
        assertEquals(1, m.unlocks.size)
    }
}
