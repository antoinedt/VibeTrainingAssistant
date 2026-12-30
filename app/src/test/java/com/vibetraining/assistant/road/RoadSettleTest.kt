package com.vibetraining.assistant.road

import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.ChicagoOverrides
import com.vibetraining.assistant.data.ChicagoPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A grade is permanent, so a week settles only on data from its grade day or later. */
class RoadSettleTest {
    private var id = 1L
    private val start = LocalDate.of(2026, 12, 21)
    private val plan = ChicagoPlan.state.value.copy(start = start)
    private val tuesday = start.plusDays(8)

    private fun act(d: LocalDate, sport: String, km: Double) =
        CActivity(id++, sport, sport, d, "${d}T10:10:00Z", km, 2700, 10.0, null, null)
    private fun week(n: Int): List<CActivity> = start.plusWeeks(n - 1L).let { m ->
        listOf(0 to 5.0, 2 to 5.0, 4 to 8.0).map { (d, km) -> act(m.plusDays(d.toLong()), "Run", km) } +
            listOf(1L, 3L).map { act(m.plusDays(it), "WeightTraining", 0.0) }
    }

    private fun strava(on: LocalDate?) = DataFreshness(needStrava = true, stravaOn = on)
    private fun compute(today: LocalDate, acts: List<CActivity>, fresh: DataFreshness, saved: RoadSave = RoadSave()) =
        RoadGame.compute(today, acts, emptyList(), plan, ChicagoOverrides(), saved, now = 1, fresh = fresh)

    @Test
    fun aRunThatArrivesOnTuesdayCountsInTheGrade() {
        val all = week(1)
        val late = all.first { it.km == 8.0 }
        // Home opens on Tuesday, before the sync has answered.
        val (before, save) = compute(tuesday, all - late, strava(tuesday.minusDays(2)))
        val w = before.weeks.single()
        assertFalse(w.settled)
        assertEquals(listOf(DataFreshness.STRAVA), w.waitingFor)
        assertTrue(w.points.total > 0)
        assertTrue(w.points.parts.none { it.first.startsWith("Sarge") })
        assertTrue(save.verdicts.isEmpty())
        // Then the sync brings the run.
        val (after, saved) = compute(tuesday, all, strava(tuesday), save)
        assertTrue(after.weeks.single().settled)
        assertEquals(18.0, saved.verdicts.single().km, 0.01)
    }

    @Test
    fun aSyncBeforeTheGradeDayOrNoneThatWorkedIsNotEnough() {
        // Sunday, Monday, and connected without any sync that worked. A failed sync leaves the day as it was.
        listOf(tuesday.minusDays(2), tuesday.minusDays(1), null).forEach { on ->
            val (st, save) = compute(tuesday.plusDays(3), week(1), strava(on))
            assertFalse("$on", st.weeks.single().settled)
            assertTrue(save.verdicts.isEmpty())
        }
        // A later one is fine, and Monday is still too early whatever was synced.
        assertTrue(compute(tuesday.plusDays(3), week(1), strava(tuesday.plusDays(2))).first.weeks.single().settled)
        val (monday, _) = compute(tuesday.minusDays(1), week(1), strava(tuesday.minusDays(1)))
        assertFalse(monday.weeks.single().settled)
        assertTrue(monday.weeks.single().waitingFor.isEmpty())
    }

    @Test
    fun aSourceHeDoesNotUseNeverBlocks() {
        assertTrue(compute(tuesday, week(1), DataFreshness()).first.weeks.single().settled)
        // Repas alone.
        val f = DataFreshness(repasReadable = true, repasOn = tuesday)
        assertTrue(compute(tuesday, week(1), f).first.weeks.single().settled)
        assertEquals(listOf(DataFreshness.REPAS), f.copy(repasOn = null).missing(tuesday))
    }

    @Test
    fun mealsThatCouldNotBeReadWaitAndNoRepasFileDoesNot() {
        val f = strava(tuesday).copy(repasReadable = true, repasOn = tuesday.minusDays(1))
        // Unreadable: the last read stays Monday's.
        val (st, save) = compute(tuesday, week(1), f)
        assertEquals(listOf(DataFreshness.REPAS), st.weeks.single().waitingFor)
        assertTrue(save.verdicts.isEmpty())
        // Read, or Drive answered that there is no file: both are recorded as that day's read.
        assertTrue(compute(tuesday, week(1), f.copy(repasOn = tuesday)).first.weeks.single().settled)
        // Not signed in to Google.
        assertTrue(compute(tuesday, week(1), f.copy(repasReadable = false, repasOn = null)).first.weeks.single().settled)
    }

    @Test
    fun aSavedGradeStaysWhateverTheSync() {
        val (_, save) = compute(tuesday, week(1), strava(tuesday))
        val more = week(1) + act(start.plusDays(5), "Run", 9.0)
        listOf(strava(null), strava(tuesday.plusDays(1))).forEach { f ->
            val (st, again) = compute(tuesday.plusDays(1), more, f, save)
            assertTrue(st.weeks.single().settled)
            assertEquals(save.verdicts, again.verdicts)
        }
    }

    @Test
    fun twoWaitingWeeksSettleTogetherWithTheirStreak() {
        val acts = week(1) + week(2)
        val today = tuesday.plusWeeks(1)
        val (st, save) = compute(today, acts, strava(start.plusDays(6)))
        assertEquals(2, st.weeks.count { !it.settled })
        assertTrue(st.streaks.isEmpty())
        assertTrue(save.verdicts.isEmpty())
        // A sync made between the two grade days settles only the first.
        assertEquals(listOf(1), compute(today, acts, strava(tuesday)).second.verdicts.map { it.n })
        // Both at once give the same as one after the other.
        val (_, one) = compute(tuesday, acts, strava(tuesday))
        val (_, stepped) = compute(today, acts, strava(today), one)
        val (both, together) = compute(today, acts, strava(today), save)
        assertEquals(stepped.verdicts, together.verdicts)
        assertEquals(2, both.streaks["lifts"])
    }

    @Test
    fun aBossDoesNotGetAwayBeforeASyncMadeAfterItsWindow() {
        val sunday = start.plusDays(6)
        val boss = RoadSave(bosses = listOf(SavedBoss(3, "storm", "$start", "$start", "$sunday")))
        val runs = week(1).filter { it.isRun }
        fun status(acts: List<CActivity>, f: DataFreshness) = compute(tuesday, acts, f, boss).second.bosses.first { it.level == 3 }.status
        assertEquals("active", status(runs.take(2), strava(sunday)))
        assertEquals("won", status(runs, strava(tuesday)))
        assertEquals("escaped", status(runs.take(2), strava(tuesday)))
        assertEquals("escaped", status(runs.take(2), DataFreshness()))
    }

    @Test
    fun theTextSaysWhatTheGradeWaitsFor() {
        val f = DataFreshness(needStrava = true, repasReadable = true)
        fun text(today: LocalDate) = RoadGame.gradeWhen(compute(today, week(1), f).first.weeks.single())
        assertEquals("Sarge grades it on Tuesday Dec 29, or at the first sync after.", text(tuesday.minusDays(1)))
        assertEquals("Sarge grades it once Strava has synced and Repas has been read.", text(tuesday))
    }

    @Test
    fun theSyncTimeIsKeptWithTheActivitiesAndOldFilesStillLoad() {
        val old = ActivityStore.decode("""{"version":1,"activities":[{"id":7,"name":"Run","sport":"Run","date":"2026-12-22","km":5.0}]}""")
        assertNull(old.syncedAt)
        assertEquals(5.0, old.toMap().getValue(7L).km, 0.0)
        val again = ActivityStore.decode(ActivityStore.encode(old.copy(syncedAt = 123L)))
        assertEquals(123L, again.syncedAt)
        assertEquals(old.toMap(), again.toMap())
    }
}
