package com.vibetraining.assistant.road

import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.PlanMatch
import com.vibetraining.assistant.data.PlannedItem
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
    fun theRunnerFollowsTheCalendarAndCitiesAreMilestones() {
        val race = plan.raceDay
        assertEquals(0.0, Route.kmOn(start, start, race), 0.001)
        assertEquals(Route.TOTAL, Route.kmOn(race, start, race), 0.001)
        assertEquals(Route.TOTAL, Route.kmOn(race.plusDays(5), start, race), 0.001)
        // Same date, no runs or lots of runs: same place on the road.
        val day = LocalDate.of(2027, 3, 1)
        val (idle, _) = RoadGame.compute(day, emptyList(), emptyList(), plan, ChicagoOverrides(), RoadSave())
        val busy = (1..10).flatMap { week(it, listOf(0 to 10.0, 2 to 10.0, 4 to 15.0), listOf(1, 3)) }
        val (keen, save) = RoadGame.compute(day, busy, emptyList(), plan, ChicagoOverrides(), RoadSave())
        assertEquals(idle.mapKm, keen.mapKm, 0.001)
        assertEquals(Route.kmOn(day, start, race), keen.mapKm, 0.001)
        // Montréal and Kingston are reached by Mar 1, Toronto not yet; each on its own date.
        val reached = keen.milestones.filter { it.reached }.map { it.def.key }
        assertEquals(listOf("montreal", "kingston"), reached)
        assertEquals(start, keen.milestones.first().on)
        assertEquals(Route.dateAt(290.0, start, race), keen.milestones[1].on)
        assertEquals(listOf("montreal", "kingston"), keen.unseenMilestones.map { it.key })
        assertEquals(2, save.milestones.size)
        // The end of the road is Chicago, reached on race day.
        assertEquals("Chicago", Route.stops.last().name)
        assertEquals(race, keen.milestones.last().on)
        val (raceDay, _) = RoadGame.compute(race, emptyList(), emptyList(), plan, ChicagoOverrides(), save)
        assertTrue(raceDay.arrived)
        assertTrue(raceDay.milestones.all { it.reached })
        // Shown ones stay shown.
        val seen = save.copy(milestones = save.milestones.map { it.copy(seen = true) })
        val (after, _) = RoadGame.compute(day, busy, emptyList(), plan, ChicagoOverrides(), seen)
        assertTrue(after.unseenMilestones.isEmpty())
        // Merge keeps a milestone seen on either copy.
        val merged = RoadStore.merge(save, seen)
        assertTrue(merged.milestones.all { it.seen })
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
        val r = RoadRules()
        assertEquals(1, r.levelFor(0))
        assertEquals(1, r.levelFor(99))
        assertEquals(2, r.levelFor(100))
        assertEquals(3, r.levelFor(r.pointsFor(3)))
        // Each level takes more points than the one before.
        assertTrue((2..30).all { r.pointsFor(it + 1) - r.pointsFor(it) > r.pointsFor(it) - r.pointsFor(it - 1) })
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

    private fun ride(d: LocalDate, min: Int) = CActivity(id++, "Bike", "VirtualRide", d, "${d}T18:00:00Z", 20.0, min * 60, 0.0, 130.0, null)
    private fun walk(d: LocalDate, min: Int) = CActivity(id++, "Walk", "Walk", d, "${d}T12:00:00Z", 4.0, min * 60, 0.0, null, null)

    @Test
    fun pointsComeFromEverythingNotOnlyKm() {
        val r = RoadRules()
        val t = WeekTarget(15.0, 3, 6.0, true, bikes = 1, lifts = 2)
        val m = start
        val acts = listOf(run(m, 5.0), run(m.plusDays(2), 5.0), run(m.plusDays(4), 5.5), ride(m.plusDays(1), 60), walk(m.plusDays(5), 90))
        val p = RoadGame.weekPoints(r, t, acts, gymDays = 2, grade = "A", streaks = mapOf("plan" to 3, "lifts" to 1))
        val parts = p.parts.toMap()
        println("points ${p.total} $parts")
        assertEquals(47, parts["Running"]) // 15.5 km x 3, rounded
        assertEquals(24, parts["Bike"])
        assertEquals(40, parts["Weights"])
        assertEquals(23, parts["Other activities"])
        assertEquals(60, parts["Planned sessions done"])
        assertEquals(30, parts["Every session done"])
        assertEquals(20, parts["Run km on plan"])
        assertEquals(10, parts["A bit more than planned"])
        assertEquals(40, parts["Sarge's A"])
        assertEquals(30, parts[RoadGame.streakLabel("plan", 3)])
        assertTrue(RoadGame.streakLabel("lifts", 1) !in parts) // a streak counts from its second week
    }

    @Test
    fun matchedSessionsCountInTheirPlannedWeekAndExtraOnesDont() {
        val r = RoadRules()
        val t = WeekTarget(15.0, 3, 6.0, true, bikes = 1, lifts = 2)
        val m = start
        val a = run(m, 5.0); val b = run(m.plusDays(2), 5.0); val c = run(m.plusDays(4), 5.0); val bike = ride(m.plusDays(1), 60)
        val checkins = mapOf(
            a.id to CheckIn(a.id, plan = PlanMatch(m.toString(), 0, PlannedItem.RUN, "Easy run")),
            b.id to CheckIn(b.id, unplanned = true),
            bike.id to CheckIn(bike.id, plan = PlanMatch(m.plusDays(1).toString(), 0, PlannedItem.BIKE, "Indoor bike")),
        )
        assertEquals(2 to 1, RoadGame.sessionsDone(listOf(a, b, c, bike), checkins))
        val p = RoadGame.weekPoints(r, t, listOf(a, b, c, bike), gymDays = 2, checkins = checkins)
        assertEquals(50, p.parts.toMap()["Planned sessions done"])

        // Sunday's long run done on Monday of week 2 counts in week 1.
        val late = run(start.plusDays(7), 8.0)
        val ck = mapOf(late.id to CheckIn(late.id, plan = PlanMatch(start.plusDays(6).toString(), 0, PlannedItem.RUN, "Long run")))
        val (st, _) = RoadGame.compute(start.plusDays(12), listOf(late), emptyList(), plan, ChicagoOverrides(), RoadSave(), checkins = ck)
        assertEquals(8.0, st.weeks.first { it.n == 1 }.done.km, 0.01)
    }

    @Test
    fun painInCommentsIsNoticed() {
        assertTrue(ActivityMatch.mentionsPain("Douleur au genou gauche"))
        assertTrue(ActivityMatch.mentionsPain("mal au mollet"))
        assertTrue(ActivityMatch.mentionsPain("Left knee pain after 4 km"))
        assertTrue(!ActivityMatch.mentionsPain("Pas mal du tout, jambes fraîches"))
        assertTrue(!ActivityMatch.mentionsPain("Felt normal, easy breathing"))
    }

    @Test
    fun runningFarPastThePlanEarnsNothingMore() {
        val r = RoadRules()
        val t = WeekTarget(15.0, 3, 6.0, true)
        val m = start
        val onPlan = RoadGame.weekPoints(r, t, listOf(run(m, 5.0), run(m.plusDays(2), 5.0), run(m.plusDays(4), 5.0)), 0)
        val double = RoadGame.weekPoints(r, t, listOf(run(m, 10.0), run(m.plusDays(2), 10.0), run(m.plusDays(4), 10.0)), 0)
        println("on plan ${onPlan.total} double ${double.total}")
        assertEquals(54, double.parts.toMap()["Running"]) // capped at 18 km
        assertTrue(double.total < onPlan.total + 10) // no plan bonus for doubling it
    }

    @Test
    fun aGradedWeekKeepsItsPointsWhenRulesChange() {
        val acts = (1..3).flatMap { week(it, listOf(0 to 5.0, 2 to 5.0, 4 to 8.0), listOf(1, 3)) } + week(4, listOf(0 to 5.0), emptyList())
        val today = LocalDate.of(2027, 1, 13)
        val (st, save) = RoadGame.compute(today, acts, emptyList(), plan, ChicagoOverrides(), RoadSave(), rules = RoadRules(version = 1))
        assertTrue(save.verdicts.all { it.points > 0 && it.rules == 1 })
        val richer = RoadRules(version = 2, run = Rate(perKm = 10.0))
        val (st2, _) = RoadGame.compute(today, acts, emptyList(), plan, ChicagoOverrides(), save, rules = richer)
        val graded = st.weeks.filter { it.settled }.sumOf { it.points.total }
        assertEquals(graded, st2.weeks.filter { it.settled }.sumOf { it.points.total })
        // Only the week not yet graded uses the new rules.
        assertTrue(st2.xp > st.xp)
    }

    @Test
    fun rulesFileWithOnlySomeFieldsStillLoads() {
        val r = RoadRulesStore.parse("""{"run":{"perKm":4},"streaks":{"perWeek":15},"unknown":1}""")
        assertEquals(4.0, r.run.perKm, 0.0)
        assertEquals(15, r.streaks.perWeek)
        assertEquals(60, r.streaks.cap)
        assertEquals(20.0, r.weights.perSession, 0.0)
    }

    private val repas = """
        {"format":"repas","version":2,"exportedOn":"2027-01-20",
         "recipes":[{"name":"Saumon au four","labels":["Poisson"]},{"name":"Chili","labels":["Viande"]},{"name":"Dal","labels":["Végétarien"]}],
         "dinners":[{"date":"2026-12-21","recipe":"Saumon au four"},{"date":"2026-12-22","recipe":"Chili"},
                    {"date":"2026-12-23","recipe":"Restaurant"},{"date":"2026-12-24","recipe":"Dal"},{"date":"2026-12-25","recipe":"Chili"},
                    {"date":"2026-12-28","recipe":"Restaurant"},{"date":"2026-12-29","recipe":"Restaurant"},{"date":"2026-12-30","recipe":"Buffet"},
                    {"date":"2026-12-31","recipe":"Restaurant"},{"date":"2027-01-01","recipe":"Chili"}],
         "drinks":[{"date":"2026-12-21","count":0},{"date":"2026-12-22","count":1},{"date":"2026-12-23","count":2},
                   {"date":"2026-12-24","count":0},{"date":"2026-12-25","count":1},{"date":"2026-12-26","count":0},
                   {"date":"2026-12-28","count":3},{"date":"2026-12-29","count":2},{"date":"2026-12-31","count":6},
                   {"date":"2027-01-01","count":4},{"date":"2027-01-02","count":5},{"date":"bad","count":2},{"date":"2027-01-03","count":-1}],
         "extra":"ignored"}
    """.trimIndent()

    @Test
    fun repasFileReadsDinnersLabelsAndDrinks() {
        val m = RepasData.parse(repas)
        assertEquals("Saumon au four", m[start]?.dinner)
        assertEquals(listOf("Poisson"), m[start]?.labels)
        assertEquals(0, m[start]?.drinks)
        assertEquals(null, m[LocalDate.of(2026, 12, 30)]?.drinks) // not logged, not zero
        assertEquals(null, m[LocalDate.of(2027, 1, 3)]) // negative count skipped
    }

    @Test
    fun goodHabitsEarnPointsAndHeavyWeeksCostSome() {
        val r = RoadRules()
        val meals = RepasData.parse(repas)
        val good = RoadGame.habits(start, meals, r)
        assertEquals(5, good.dinners); assertEquals(1, good.out); assertEquals(6, good.drinkDays); assertEquals(4, good.drinks); assertEquals(3, good.dryDays)
        assertEquals(6, good.labelPoints) // fish + veg
        val bad = RoadGame.habits(start.plusWeeks(1), meals, r)
        assertEquals(4, bad.out); assertEquals(20, bad.drinks); assertEquals(2, bad.heavyDays)

        val t = WeekTarget(18.0, 3, 8.0, true, 0, 2)
        val acts = listOf(run(start, 5.0), run(start.plusDays(2), 5.0), run(start.plusDays(4), 8.0))
        val none = RoadGame.weekPoints(r, t, acts, 2)
        val withGood = RoadGame.weekPoints(r, t, acts, 2, h = good)
        val withBad = RoadGame.weekPoints(r, t, acts, 2, h = bad)
        println("none ${none.total} good ${withGood.total} ${withGood.parts} bad ${withBad.total} ${withBad.parts}")
        assertEquals(4 * 5 + 6 + 15 + 3 * 5 + 20, withGood.total - none.total)
        assertTrue(withBad.total < none.total)

        val d = WeekDone(18.0, 3, 8.0, 2)
        val base = RoadGame.score(t, d, 17.0)
        assertTrue(RoadGame.score(t, d, 17.0, bad, r) <= base - 8 - 8 - 4)
        assertTrue(RoadGame.score(t, d, 17.0, good, r) >= base)
        assertEquals(base, RoadGame.score(t, d, 17.0, WeekHabits(), r)) // nothing logged changes nothing
    }

    @Test
    fun mealsAndDrinksCountInTheWeekAndAreSaved() {
        val acts = (1..2).flatMap { week(it, listOf(0 to 5.0, 2 to 5.0, 4 to 8.0), listOf(1, 3)) }
        val today = LocalDate.of(2027, 1, 6)
        val meals = RepasData.parse(repas)
        val (plain, _) = RoadGame.compute(today, acts, emptyList(), plan, ChicagoOverrides(), RoadSave(), rules = RoadRules(version = 2))
        val (st, save) = RoadGame.compute(today, acts, emptyList(), plan, ChicagoOverrides(), RoadSave(), rules = RoadRules(version = 2), meals = meals)
        println("plain ${plain.weeks.map { it.points.total to it.grade }} with ${st.weeks.map { it.points.total to it.grade }} lines ${st.weeks.map { it.line }}")
        fun pts(s: RoadState, n: Int) = s.weeks.first { it.n == n }.points.total
        assertTrue(pts(st, 1) > pts(plain, 1))
        assertTrue(pts(st, 2) < pts(plain, 2))
        assertEquals(20, save.verdicts.first { it.n == 2 }.drinks)
        assertEquals(4, save.verdicts.first { it.n == 2 }.mealsOut)
        assertEquals("1 dinners at home, 4 out · 20 drinks (5 days logged)".replace("1 dinners", "1 dinner"), RoadGame.habitsLine(st.weeks.first { it.n == 2 }.habits))
    }
}
