package com.vibetraining.assistant.data

import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.road.RoadGame
import com.vibetraining.assistant.road.RoadSave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainingLogTest {
    private val monday: LocalDate = LocalDate.of(2026, 12, 21)

    private fun act(id: Long, sport: String, date: LocalDate, time: String = "18:00:00", min: Int = 45, km: Double = 0.0) =
        CActivity(id, "A$id", sport, date, "${date}T${time}Z", km, min * 60, 0.0, null, null)

    private fun gym(id: String, date: LocalDate, start: String = "18:00:00", end: String = "18:50:00") = CompletedSession(
        id = id, sessionName = "Legs", date = date.toString(), startedAt = "${date}T$start", completedAt = "${date}T$end", durationSeconds = 3000,
    )

    private val plan = ChicagoPlanData(
        version = 1, start = monday, raceDay = LocalDate.of(2027, 10, 10), raceTitle = "R", raceDetail = "", noRunDays = emptySet(),
        weeks = emptyList(),
    )
    private val overrides = ChicagoOverrides(
        days = mapOf(
            monday to listOf(PlannedItem(PlannedItem.GYM, "Strength", "")),
            monday.plusDays(1) to listOf(PlannedItem(PlannedItem.BIKE, "Bike", "")),
            monday.plusDays(2) to emptyList(),
            monday.plusDays(3) to listOf(PlannedItem(PlannedItem.RUN, "Run", "5 km")),
        ) + (4L..20L).associate { monday.plusDays(it) to emptyList() },
    )

    // --- one ride, one entry ---

    @Test
    fun `a ride logged without Strava becomes the Strava one once it is there`() {
        val mine = act(-1766360000000, "VirtualRide", monday.plusDays(1), min = 40, km = 20.0)
        val slot = PlanMatch(monday.plusDays(1).toString(), 0, PlannedItem.BIKE, "Bike")
        val log = ChicagoLog().withActivities(listOf(mine))
            .withCheckIn(CheckIn(mine.id, effort = 4, plan = slot, comment = "ok legs").withPain(mapOf("calf" to 0, "hip" to 1, "knee" to 3)))
        val viaGarmin = act(555, "VirtualRide", monday.plusDays(1), time = "18:01:10", min = 41, km = 20.1)
        val tidy = log.withActivities(listOf(viaGarmin)).withoutDoubles()
        assertEquals(setOf(555L), tidy.activities.keys)
        val c = tidy.checkins.getValue(555)
        assertEquals(slot, c.plan)
        assertEquals("ok legs", c.comment)
        assertEquals(3, c.pain)
        assertFalse(mine.id in tidy.checkins)
        assertEquals("a second pass changes nothing", tidy, tidy.withoutDoubles())
    }

    @Test
    fun `two different rides on one day both stay`() {
        val mine = act(-1766360000000, "VirtualRide", monday, time = "07:00:00")
        val other = act(556, "Ride", monday, time = "18:00:00")
        assertEquals(2, ChicagoLog().withActivities(listOf(mine, other)).withoutDoubles().activities.size)
    }

    @Test
    fun `the answer already given on the Strava copy wins`() {
        val a = CheckIn(-5, unplanned = true, comment = "app", effort = 3)
        val b = CheckIn(5, plan = PlanMatch("2026-12-22"), comment = "strava")
        val c = ChicagoLog(checkins = mapOf(-5L to a, 5L to b)).rekeyed(-5, 5).checkins.getValue(5)
        assertEquals("2026-12-22", c.plan?.date)
        assertFalse(c.unplanned)
        assertEquals("strava", c.comment)
        assertEquals(3, c.effort)
    }

    // --- gym sessions ---

    @Test
    fun `gym sessions get fixed ids apart from everything else`() {
        val id = GymLink.activityId("7b0c4a1e-55a2-4f0b-9f58-1c2d3e4f5a6b")
        assertEquals(id, GymLink.activityId("7b0c4a1e-55a2-4f0b-9f58-1c2d3e4f5a6b"))
        assertNotEquals(id, GymLink.activityId("7b0c4a1e-55a2-4f0b-9f58-1c2d3e4f5a6c"))
        assertTrue(GymLink.isGym(id))
        assertTrue("exact as a JSON number", -id < (1L shl 53))
        assertFalse(GymLink.isGym(-System.currentTimeMillis()))
        assertTrue(GymLink.isGym(GymLink.activityId("old-text-id")))
    }

    @Test
    fun `a workout in the app and on Strava is one session`() {
        val s = gym("a", monday)
        val copy = act(1, "WeightTraining", monday, time = "17:58:00", min = 52)
        val later = act(2, "WeightTraining", monday, time = "21:30:00", min = 20)
        assertEquals(mapOf(1L to s), GymLink.stravaCopies(listOf(s), listOf(copy, later)))
        val all = GymLink.all(listOf(copy, later), ChicagoLog(), listOf(s)).map { it.id }.toSet()
        assertEquals(setOf(2L, GymLink.activityId("a")), all)
    }

    @Test
    fun `an answer already given on the Strava copy isn't asked again`() {
        val s = gym("a", monday)
        val copy = act(1, "WeightTraining", monday)
        val log = ChicagoLog().withCheckIn(CheckIn(1, unplanned = true))
        val all = GymLink.all(listOf(copy), log, listOf(s))
        assertEquals(listOf(1L), all.map { it.id })
        assertTrue(ActivityMatch.pending(all, log.checkins, plan, monday).isEmpty())
    }

    @Test
    fun `a gym session can be matched to the planned one`() {
        val a = GymLink.toActivity(gym("a", monday.plusDays(2)))!!
        val options = ActivityMatch.options(a, plan, overrides, emptyMap())
        val slot = ActivityMatch.suggest(a, options, emptyMap())!!
        assertEquals(monday, slot.date)
        val log = ActivityMatch.answer(ChicagoLog(), a, slot, "", "now", mapOf("calf" to 0, "hip" to 0, "knee" to 2))
        assertEquals(monday, ActivityMatch.countedDate(a, log.checkins))
        assertEquals(listOf("knee"), log.checkins.getValue(a.id).where)
    }

    // --- pain ---

    @Test
    fun `pain scores survive the file, and not asked is not zero`() {
        val asked = CheckIn(1, date = "2026-12-21").withPain(mapOf("calf" to 1, "hip" to 0, "knee" to 4))
        val old = AppJson.compact.decodeFromString(CheckIn.serializer(), """{"id": 2, "date": "2026-12-20", "pain": 0, "where": []}""")
        val log = ChicagoLog.parse(ChicagoLog(checkins = mapOf(1L to asked, 2L to old)).toJson())
        assertEquals(asked, log.checkins[1])
        assertNull(log.checkins.getValue(2).painByArea)
        assertEquals(4, asked.pain)
        assertEquals(listOf("calf", "knee"), asked.where)
        val history = painHistory(log.checkins, emptyMap(), monday)
        assertEquals(1, history.size)
        assertTrue(ActivityMatch.hurt(asked))
        assertFalse("scores win over words", ActivityMatch.hurt(old.copy(comment = "no knee pain").withPain(mapOf("knee" to 0))))
        assertTrue(ActivityMatch.hurt(old.copy(comment = "knee hurts")))
    }

    // --- today ---

    @Test
    fun `today shows what is planned, done and next`() {
        val bikeDay = monday.plusDays(1)
        val open = TodayPlan.of(bikeDay, plan, overrides, emptyList(), emptyMap())
        assertNull(open.items.single().doneBy)
        assertNull("something is left to do", open.next)
        val ride = act(9, "VirtualRide", bikeDay)
        val maybe = TodayPlan.of(bikeDay, plan, overrides, listOf(ride), emptyMap())
        assertEquals(9L, maybe.items.single().maybeBy?.id)
        assertEquals("Run", maybe.next?.item?.title)
        // Yesterday's ride matched to today's session: done.
        val early = act(8, "Ride", monday)
        val c = CheckIn(8, plan = PlanMatch(bikeDay.toString(), 0, PlannedItem.BIKE, "Bike"))
        assertEquals(8L, TodayPlan.of(bikeDay, plan, overrides, listOf(early), mapOf(8L to c)).items.single().doneBy?.id)
        // A ride called extra doesn't count for today's session.
        val extra = TodayPlan.of(bikeDay, plan, overrides, listOf(ride), mapOf(9L to CheckIn(9, unplanned = true)))
        assertNull(extra.items.single().maybeBy)
        assertEquals("Run", TodayPlan.of(monday.plusDays(2), plan, overrides, emptyList(), emptyMap()).next?.item?.title)
    }

    // --- weight ---

    @Test
    fun `the newest weight up to today is the one used`() {
        val w = mapOf(monday.minusDays(9) to 80.0, monday to 78.5, monday.plusDays(3) to 70.0)
        assertEquals(78.5, WeightStore.latest(w, monday.plusDays(1))!!, 0.0)
        assertNull(WeightStore.latest(emptyMap(), monday))
    }

    @Test
    fun `a gym session and its Strava copy give one lift`() {
        val s = gym("a", monday)
        val acts = GymLink.all(listOf(act(1, "WeightTraining", monday)), ChicagoLog(), listOf(s))
        val (g, rest) = acts.partition { GymLink.isGym(it.id) }
        val (st, _) = RoadGame.compute(monday.plusDays(1), rest, g.map { it.date }, plan, overrides, RoadSave(), now = 0)
        assertEquals(1, st.current?.done?.gymDays)
    }
}
