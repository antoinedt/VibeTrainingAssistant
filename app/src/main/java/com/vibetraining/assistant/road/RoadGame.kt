package com.vibetraining.assistant.road

import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanData
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.ChicagoOverrides
import com.vibetraining.assistant.data.PlannedItem
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Road to Chicago: the game layer over the Chicago plan.
 *
 *  - Map: the runner moves along the road from Montréal to Chicago (1,380 km) with the
 *    calendar, from the plan's start (Dec 21) to race day (Oct 10), so he arrives on race
 *    day. Each big city on the way is a milestone, reached on its date.
 *  - Sarge's verdict: every plan week gets a grade once it is over (settled on the
 *    Tuesday, or later: once Strava and Repas were read that day or after, see DataFreshness). It rewards what Antoine asked for: no
 *    injury (no big jumps, long run not past the plan), running the planned km, and
 *    two weight sessions.
 *  - Points: every run, ride, lift and other activity earns points, plus points for
 *    doing the plan's sessions (a bit more counts, too much doesn't), Sarge's grade and
 *    streaks. The point rules come from Drive (road_rules_<n>.json, see RoadRules.kt),
 *    so they can change every month; a graded week keeps its points.
 *  - Levels: each level takes more points than the last. A boss shows up at levels
 *    3, 5, 7, ... one at a time, and beating it adds points.
 *  - Unlocks for the indoor bike, earned by run and gym targets, never listed in the
 *    app before they are earned.
 *
 * Everything is worked out again from the activities, the gym sessions and the plan;
 * only what must not change later (settled grades, boss start dates and results,
 * unlocks earned) is kept, in road_to_chicago.json.
 */

data class RouteStop(val name: String, val km: Double, val lat: Double, val lon: Double, val major: Boolean = false)

object Route {
    /** Road distances along the 401 and I-94, rounded. */
    val stops = listOf(
        RouteStop("Montréal", 0.0, 45.50, -73.57, true),
        RouteStop("Cornwall", 110.0, 45.02, -74.73),
        RouteStop("Kingston", 290.0, 44.23, -76.49, true),
        RouteStop("Belleville", 370.0, 44.16, -77.38),
        RouteStop("Toronto", 550.0, 43.65, -79.38, true),
        RouteStop("London", 740.0, 42.98, -81.25),
        RouteStop("Detroit", 935.0, 42.33, -83.05, true),
        RouteStop("Ann Arbor", 1005.0, 42.28, -83.74),
        RouteStop("Kalamazoo", 1155.0, 42.29, -85.59),
        RouteStop("Michigan City", 1290.0, 41.71, -86.90),
        RouteStop("Gary", 1335.0, 41.59, -87.35),
        RouteStop("Chicago", 1380.0, 41.876, -87.62, true),
    )
    val TOTAL: Double = stops.last().km

    /** Latitude and longitude of the runner after [km]. */
    fun pointAt(km: Double): Pair<Double, Double> {
        val k = km.coerceIn(0.0, TOTAL)
        val i = stops.indexOfLast { it.km <= k }.coerceAtMost(stops.size - 2)
        val a = stops[i]; val b = stops[i + 1]
        val f = if (b.km > a.km) (k - a.km) / (b.km - a.km) else 0.0
        return (a.lat + (b.lat - a.lat) * f) to (a.lon + (b.lon - a.lon) * f)
    }

    fun nextStop(km: Double): RouteStop? = stops.firstOrNull { it.km > km + 0.01 }
    fun lastStop(km: Double): RouteStop = stops.last { it.km <= km + 0.01 }

    /** Where the runner is on [date]: the share of the days from [start] to [raceDay], along the road. */
    fun kmOn(date: LocalDate, start: LocalDate, raceDay: LocalDate): Double {
        val all = ChronoUnit.DAYS.between(start, raceDay)
        if (all <= 0) return if (date.isBefore(start)) 0.0 else TOTAL
        val d = ChronoUnit.DAYS.between(start, date).coerceIn(0, all)
        return TOTAL * d / all
    }

    /** The first day the runner is at or past [km]. */
    fun dateAt(km: Double, start: LocalDate, raceDay: LocalDate): LocalDate {
        val all = ChronoUnit.DAYS.between(start, raceDay)
        if (all <= 0) return raceDay
        val d = kotlin.math.ceil(km / TOTAL * all - 1e-9).toLong().coerceIn(0, all)
        return start.plusDays(d)
    }
}

/* ---------------------------------------------------------------- milestones */

/** A big city on the road: reached on its date, for the trip itself, not for training. */
data class MilestoneDef(val key: String, val city: String, val km: Double, val title: String, val text: String)

object Milestones {
    val all = listOf(
        MilestoneDef("montreal", "Montréal", 0.0, "On the road",
            "Day one. You leave Montréal on the 401, 1,380 km and one race day from Chicago."),
        MilestoneDef("kingston", "Kingston", 290.0, "Kingston",
            "290 km in. The old stone city where Lake Ontario starts, and the Thousand Islands just behind you."),
        MilestoneDef("toronto", "Toronto", 550.0, "Toronto",
            "550 km in, the biggest city on the road. The CN Tower waves you past the lake shore."),
        MilestoneDef("detroit", "Detroit", 935.0, "Detroit",
            "Over the Ambassador Bridge and into Michigan. Two thirds of the road done, and one more time zone to go."),
        MilestoneDef("chicago", "Chicago", 1380.0, "Chicago",
            "1,380 km from home. It's race day: the start line is in Grant Park."),
    )

    fun byKey(key: String) = all.firstOrNull { it.key == key }
}

@Serializable
data class SavedMilestone(val key: String, val on: String, val seen: Boolean = false, val savedAt: Long = 0)

/** A milestone as the screen shows it: reached on [on], or due on [due]. */
data class MilestoneView(val def: MilestoneDef, val reached: Boolean, val on: LocalDate)

/* ---------------------------------------------------------------- grades */

object Grade {
    fun of(score: Int) = when {
        score >= 88 -> "A"
        score >= 72 -> "B"
        score >= 55 -> "C"
        else -> "D"
    }
}

/** What the plan asked for in one Monday-to-Sunday week. */
data class WeekTarget(
    val km: Double,
    val runs: Int,
    val longKm: Double,
    val fromPlan: Boolean,
    val bikes: Int = 0,
    val lifts: Int = 0,
)

/** A week's points, by where they came from (in order). */
data class WeekPoints(val total: Int, val parts: List<Pair<String, Int>>)

/** What was done in one week. */
data class WeekDone(val km: Double, val runs: Int, val longest: Double, val gymDays: Int)

/** Meals and drinks logged in the Repas app for one week (only logged days count). */
data class WeekHabits(
    val dinners: Int = 0,
    val home: Int = 0,
    val out: Int = 0,
    /** Points from Repas labels on home dinners. */
    val labelPoints: Int = 0,
    val drinkDays: Int = 0,
    val drinks: Int = 0,
    val dryDays: Int = 0,
    val heavyDays: Int = 0,
) {
    val anyDrinks: Boolean get() = drinkDays > 0
    val anyMeals: Boolean get() = dinners > 0
}

data class WeekVerdict(
    val n: Int,
    val monday: LocalDate,
    val target: WeekTarget,
    val done: WeekDone,
    val grade: String,
    val score: Int,
    val line: String,
    /** False for the week in progress and for a week not yet graded (see [RoadGame.compute]). */
    val settled: Boolean,
    /** Points so far; grade and streak points are added when Sarge grades the week. */
    val points: WeekPoints = WeekPoints(0, emptyList()),
    val habits: WeekHabits = WeekHabits(),
    /** Past its grade day but not graded: the sources ([DataFreshness]) with no data that recent yet. */
    val waitingFor: List<String> = emptyList(),
)

@Serializable
data class SavedVerdict(
    val n: Int,
    val monday: String,
    val grade: String,
    val score: Int,
    val line: String,
    val km: Double,
    val plannedKm: Double,
    val runs: Int,
    val plannedRuns: Int,
    val gym: Int,
    val longest: Double = 0.0,
    val savedAt: Long = 0,
    /** Points the week got when it was graded (-1 in files from before points). */
    val points: Int = -1,
    val parts: Map<String, Int> = emptyMap(),
    /** The point rules version used. */
    val rules: Int = -1,
    val plannedLifts: Int = 2,
    /** Repas: dinners logged, meals out, days with drinks logged and the week's drinks. */
    val dinners: Int = 0,
    val mealsOut: Int = 0,
    val drinkDays: Int = 0,
    val drinks: Int = 0,
)

/* ---------------------------------------------------------------- bosses */

/** How a boss is beaten. A window either runs [days] from the day it shows up, or covers whole plan weeks. */
data class BossDef(
    val key: String,
    val name: String,
    val art: String,
    val task: String,
    val days: Int = 0,
    val planWeeks: Int = 0,
)

object Bosses {
    val all = listOf(
        BossDef("storm", "The Thundercloud", "boss_storm", "Run 3 times in 7 days, whatever the weather.", days = 7),
        BossDef("spider", "Spider mech", "boss_spider", "Lift 3 times in 10 days.", days = 10),
        BossDef("sarge", "Sarge's ladder", "boss_sarge", "Run every planned run of one plan week, within 10% of its planned km.", planWeeks = 1),
        BossDef("cruiser", "Hover cruiser", "boss_cruiser", "One steady run as long as the longest run the plan has in the next 10 days.", days = 10),
        BossDef("oni", "Oni rider", "boss_oni", "Two plan weeks in a row: at least 90% of the planned km and two lifts each.", planWeeks = 2),
        BossDef("dragon", "Neon dragon", "boss_dragon", "Earn an A from Sarge for one plan week.", planWeeks = 1),
    )
    fun levelsFrom(level: Int): List<Int> = (3..level step 2).toList()
    fun forLevel(level: Int): BossDef = all[((level - 3) / 2) % all.size]
    fun rematch(level: Int) = (level - 3) / 2 >= all.size
}

@Serializable
data class SavedBoss(
    val level: Int,
    val key: String,
    /** The day it showed up. */
    val start: String,
    /** First and last day that count. */
    val from: String,
    val to: String,
    /** "active", "won" or "escaped". */
    val status: String = "active",
    val doneOn: String? = null,
    /** Target km for the cruiser, fixed when it shows up. */
    val target: Double = 0.0,
    val savedAt: Long = 0,
)

data class BossView(
    val def: BossDef,
    val level: Int,
    val rematch: Boolean,
    val from: LocalDate,
    val to: LocalDate,
    val status: String,
    val progress: Double,
    val progressText: String,
    val task: String,
)

/* ---------------------------------------------------------------- unlocks */

object UnlockKind {
    const val CHASER = "chaser"
    const val RIDER = "rider"
    const val COACH = "coach"
    const val FEATURE = "feature"
}

/** An indoor bike reward. Never shown before it is earned. */
data class UnlockDef(
    val key: String,
    val kind: String,
    /** The game's key for it (chaser, rider or coach key). */
    val item: String,
    val name: String,
    val big: Boolean,
    /** Shown when it is earned: what it is and what earned it. */
    val reveal: String,
    val earned: (RoadStats) -> Boolean,
)

data class RoadStats(
    val runKm: Double,
    val runCount: Int,
    val gymDays: Int,
    val twoLiftWeeks: Int,
    val gradeA: Int,
    val bPlusStreak: Int,
    val longestRun: Double,
    val hillyRun: Boolean,
    val nightRun: Boolean,
    val bossesWon: Int,
)

object Unlocks {
    const val CHASE_ALL = "chase_all"

    val all = listOf(
        UnlockDef("chaser_calico", UnlockKind.CHASER, "neko_calico", "Calico lucky cat", false,
            "Your first week with two lifts. A calico lucky cat can now chase you in Neon city.") { it.twoLiftWeeks >= 1 },
        UnlockDef("chaser_lantern", UnlockKind.CHASER, "neko_lantern", "Lantern cat", false,
            "25 runs logged. The lantern cat lights up Neon city behind you.") { it.runCount >= 25 },
        UnlockDef("chaser_chrome", UnlockKind.CHASER, "neko_chrome", "Chrome cat bot", false,
            "10 gym sessions. The chrome cat bot is on your tail in Neon city.") { it.gymDays >= 10 },
        UnlockDef("chaser_neonsign", UnlockKind.CHASER, "neko_neon", "Neon sign cat", false,
            "A run in the dark. The neon sign cat came to life for it.") { it.nightRun },
        UnlockDef("chaser_cruiser", UnlockKind.CHASER, "cruiser", "Hover cruiser", false,
            "150 km run. The hover cruiser now patrols Neon city.") { it.runKm >= 150 },
        UnlockDef("chaser_spider", UnlockKind.CHASER, "spider", "Spider mech", false,
            "20 gym sessions. The spider mech is yours to outrun.") { it.gymDays >= 20 },
        UnlockDef("chaser_mech", UnlockKind.CHASER, "neko", "Lucky cat mech", false,
            "Your first A from Sarge. The lucky cat mech rolls out.") { it.gradeA >= 1 },
        UnlockDef("chaser_oni", UnlockKind.CHASER, "oni", "Oni rider", false,
            "A 16 km run. The oni rider wants a race.") { it.longestRun >= 16.0 },
        UnlockDef("rider_lakefront", UnlockKind.RIDER, "lakefront", "Lakefront kit", false,
            "550 km run since training started. A Lakefront kit in Chicago flag colours is waiting.") { it.runKm >= 550.0 },
        UnlockDef("rider_climber", UnlockKind.RIDER, "climber", "Polka dot climber", false,
            "A run with 150 m of climbing. The polka dot jersey is yours.") { it.hillyRun },
        UnlockDef("rider_bleu", UnlockKind.RIDER, "bleu", "Montréal bleu", false,
            "Four weeks in a row graded B or better. Montréal bleu kit unlocked.") { it.bPlusStreak >= 4 },
        UnlockDef(CHASE_ALL, UnlockKind.FEATURE, "", "A chaser in every look", true,
            "First boss beaten. Pick your chaser in the bike setup and it now hunts you in every look, not only Neon city.") { it.bossesWon >= 1 },
        UnlockDef("coach_gold", UnlockKind.COACH, "sarge_gold", "Golden Sarge", true,
            "Eight weeks with two lifts. Sarge got a gold tracksuit, in every city.") { it.twoLiftWeeks >= 8 },
        UnlockDef("chaser_dragon", UnlockKind.CHASER, "dragon", "Neon dragon", true,
            "935 km run. The neon dragon now flies after you.") { it.runKm >= 935.0 },
        UnlockDef("rider_champion", UnlockKind.RIDER, "champion", "Chicago gold", true,
            "1,380 km run, the whole road from Montréal to Chicago on your own feet. The all-gold finisher kit, cape included.") { it.runKm >= Route.TOTAL },
    )

    fun byKey(key: String) = all.firstOrNull { it.key == key }

    /** Game keys of the riders that have to be earned. */
    val lockedRiders: Set<String> = all.filter { it.kind == UnlockKind.RIDER }.map { it.item }.toSet()
}

@Serializable
data class SavedUnlock(val key: String, val on: String, val seen: Boolean = false, val savedAt: Long = 0)

/* ---------------------------------------------------------------- the whole state */

@Serializable
data class RoadSave(
    val version: Int = 1,
    val verdicts: List<SavedVerdict> = emptyList(),
    val bosses: List<SavedBoss> = emptyList(),
    val unlocks: List<SavedUnlock> = emptyList(),
    val milestones: List<SavedMilestone> = emptyList(),
)

data class RoadState(
    val start: LocalDate,
    val started: Boolean,
    /** Where the runner is on the road today, from the date. */
    val mapKm: Double,
    val raceDay: LocalDate,
    val xp: Int,
    val level: Int,
    val levelFloor: Int,
    val levelNext: Int,
    val current: WeekVerdict?,
    /** Weeks graded or waiting for their grade, newest first. */
    val weeks: List<WeekVerdict>,
    val boss: BossView?,
    val pastBosses: List<BossView>,
    val unlocked: Set<String>,
    val unseen: List<UnlockDef>,
    val rules: RoadRules = RoadRules(version = -1),
    /** Weeks in a row, as of the last graded week: "plan", "lifts", "runs". */
    val streaks: Map<String, Int> = emptyMap(),
    /** Every milestone on the road, in order, reached or not. */
    val milestones: List<MilestoneView> = emptyList(),
    /** Milestones reached and not shown yet, oldest first. */
    val unseenMilestones: List<MilestoneDef> = emptyList(),
) {
    val arrived: Boolean get() = mapKm >= Route.TOTAL

    companion object {
        fun empty(start: LocalDate, raceDay: LocalDate = ChicagoPlan.builtIn.raceDay) = RoadState(
            start, false, 0.0, raceDay, 0, 1, 0, RoadRules().pointsFor(2), null, emptyList(), null, emptyList(), emptySet(), emptyList(),
            milestones = Milestones.all.map { MilestoneView(it, false, Route.dateAt(it.km, start, raceDay)) },
        )
    }
}

object RoadGame {
    private val KM = Regex("""(\d+(?:[.,]\d+)?)\s*km""", RegexOption.IGNORE_CASE)


    private fun kmIn(item: PlannedItem): Double? =
        KM.find(item.title + " " + item.detail)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

    /** What the plan has for the week starting [monday], or a fallback from the last weeks done after the plan ends. */
    fun target(
        monday: LocalDate,
        plan: ChicagoPlanData,
        overrides: ChicagoOverrides,
        recentKm: List<Double>,
        recentLongest: Double,
    ): WeekTarget {
        val items = (0..6).flatMap { ChicagoPlanOverrides.dayPlan(monday.plusDays(it.toLong()), overrides, plan) }
        val runs = items.filter { it.kind == PlannedItem.RUN }
        val bikes = items.count { it.kind == PlannedItem.BIKE }
        val lifts = items.count { it.kind == PlannedItem.GYM }
        val week = plan.weeks.firstOrNull { !monday.isBefore(it.start) && !monday.isAfter(it.end) }
        if (runs.isEmpty() && week == null) {
            val avg = if (recentKm.isEmpty()) 20.0 else recentKm.average()
            return WeekTarget(max(15.0, avg), 4, max(10.0, recentLongest), false)
        }
        val parsed = runs.map { kmIn(it) }
        val km = if (runs.isNotEmpty() && parsed.all { it != null }) parsed.sumOf { it!! } else week?.km ?: parsed.sumOf { it ?: 0.0 }
        val long = parsed.filterNotNull().maxOrNull() ?: week?.longKm ?: 0.0
        return WeekTarget(km, runs.size, max(long, week?.longKm ?: 0.0).takeIf { it > 0 } ?: long, true, bikes, lifts)
    }

    /**
     * What was done in the week starting [monday]. Km count every run; the run count is the planned
     * runs done: runs he matched to a planned run (or to nothing yet), and any activity he matched to
     * a planned run. Runs he called extra add km but don't stand in for a planned one.
     */
    fun done(
        monday: LocalDate,
        runs: List<CActivity>,
        gymDays: Set<LocalDate>,
        upTo: LocalDate? = null,
        checkins: Map<Long, CheckIn> = emptyMap(),
        all: Collection<CActivity> = runs,
    ): WeekDone {
        val end = monday.plusDays(6).let { if (upTo != null && upTo.isBefore(it)) upTo else it }
        fun inWeek(a: CActivity) = !a.date.isBefore(monday) && !a.date.isAfter(end)
        val r = runs.filter(::inWeek)
        val g = gymDays.count { !it.isBefore(monday) && !it.isAfter(end) }
        val planRuns = sessionsDone(all.filter(::inWeek), checkins).first
        return WeekDone(r.sumOf { it.km }, planRuns, r.maxOfOrNull { it.km } ?: 0.0, g)
    }

    /**
     * Planned (runs, bike sessions) done in a week's activities: each planned session matched to an
     * activity counts once, and activities not matched yet count by their sport. Extra ones don't count.
     */
    fun sessionsDone(week: Collection<CActivity>, checkins: Map<Long, CheckIn>): Pair<Int, Int> {
        val slots = mutableMapOf<String, String>()
        var runs = 0
        var bikes = 0
        week.forEach { a ->
            val c = checkins[a.id]
            when {
                c?.plan != null -> slots["${c.plan.date}#${c.plan.slot}"] = c.plan.kind
                c?.unplanned == true -> Unit
                a.isRun && a.km >= 1.0 -> runs++
                a.isRide -> bikes++
            }
        }
        return (runs + slots.values.count { it == PlannedItem.RUN }) to (bikes + slots.values.count { it == PlannedItem.BIKE })
    }

    /** Meals and drinks of the week starting [monday], up to [upTo]. */
    fun habits(monday: LocalDate, meals: Map<LocalDate, MealDay>, rules: RoadRules, upTo: LocalDate? = null): WeekHabits {
        val end = monday.plusDays(6).let { if (upTo != null && upTo.isBefore(it)) upTo else it }
        val days = (0..6).map { monday.plusDays(it.toLong()) }.filter { !it.isAfter(end) }.mapNotNull { meals[it] }
        val outNames = rules.food.outNames.map { it.lowercase() }
        val dinners = days.mapNotNull { m -> m.dinner?.let { it to m.labels } }
        val out = dinners.count { (n, _) -> n.lowercase() in outNames }
        val labelPts = dinners.filter { (n, _) -> n.lowercase() !in outNames }
            .sumOf { (_, l) -> l.maxOfOrNull { rules.food.labels[it] ?: 0 } ?: 0 }
        val drinks = days.mapNotNull { it.drinks }
        return WeekHabits(
            dinners = dinners.size, home = dinners.size - out, out = out, labelPoints = labelPts,
            drinkDays = drinks.size, drinks = drinks.sum(), dryDays = drinks.count { it == 0 },
            heavyDays = drinks.count { it > rules.drinks.heavyDay },
        )
    }

    /** Sarge's score with meals and drinks: points off for too many drinks or meals out, a little back for a good drinks week. */
    fun score(t: WeekTarget, d: WeekDone, prevKm: Double?, h: WeekHabits, rules: RoadRules): Int {
        var s = score(t, d, prevKm)
        val sh = rules.sargeHabits
        if (h.anyDrinks) {
            if (h.drinks > rules.drinks.weekMax) s -= sh.drinksOverWeekMax
            s -= min(h.heavyDays * sh.perHeavyDay, sh.heavyDayMax)
            if (h.drinkDays >= rules.drinks.minLoggedDays && h.drinks <= rules.drinks.weekGood) s += sh.goodDrinkWeek
        }
        if (h.out > rules.food.outFreePerWeek + 1) s -= sh.manyMealsOut
        return s.coerceIn(0, 100)
    }

    fun score(t: WeekTarget, d: WeekDone, prevKm: Double?): Int {
        val ratio = if (t.km > 0) d.km / t.km else 1.0
        // Short of the plan costs more the further short it is; over it costs fast (not getting hurt comes first).
        val volume = when {
            t.km <= 0 -> 45.0
            ratio < 0.9 -> 45.0 * (ratio / 0.9) * (ratio / 0.9)
            ratio <= 1.1 -> 45.0
            else -> max(0.0, 45.0 - (ratio - 1.1) * 165.0)
        }
        val runs = if (t.runs <= 0) 15.0 else 15.0 * min(d.runs, t.runs) / t.runs
        val lifts = 25.0 * min(d.gymDays, 2) / 2.0
        var care = 15.0
        if (t.longKm > 0 && d.longest > t.longKm * 1.15 + 1.0) care -= 10
        if (prevKm != null && prevKm >= 10 && d.km > prevKm * 1.2 && d.km > t.km * 1.1) care -= 10
        return (volume + runs + lifts + max(0.0, care)).roundToInt().coerceIn(0, 100)
    }

    /** Lifts a week asks for: what the plan has, at least the rules' weekly number. */
    fun liftsAsked(t: WeekTarget, rules: RoadRules) = max(t.lifts, rules.plan.liftsPerWeek)

    private fun ratePoints(acts: List<CActivity>, rate: Rate): Double =
        acts.groupBy { it.date }.values.sumOf { day ->
            val p = day.sumOf { it.km * rate.perKm + it.movingSec / 60.0 * rate.perMin + rate.perSession }
            if (rate.dayCap > 0) min(p, rate.dayCap) else p
        }

    /**
     * Points for one week from its activities and the plan. Grade and streak points are
     * only added once the week is graded ([grade] and [streaks] given).
     */
    fun weekPoints(
        rules: RoadRules,
        t: WeekTarget,
        week: List<CActivity>,
        gymDays: Int,
        grade: String? = null,
        streaks: Map<String, Int> = emptyMap(),
        h: WeekHabits = WeekHabits(),
        checkins: Map<Long, CheckIn> = emptyMap(),
    ): WeekPoints {
        val parts = mutableListOf<Pair<String, Int>>()
        fun add(label: String, v: Double) { val r = v.roundToInt(); if (r != 0) parts += label to r }
        val runs = week.filter { it.isRun && it.km >= 1.0 }
        val rides = week.filter { it.isRide }
        val other = week.filter { !it.isRun && !it.isRide && !it.isStrength && it.movingSec >= 600 }
        val runKm = runs.sumOf { it.km }
        val runPts = ratePoints(runs, rules.run)
        val capKm = if (t.fromPlan && t.km > 0 && rules.plan.runKmCapOfPlan > 0) t.km * rules.plan.runKmCapOfPlan else Double.MAX_VALUE
        add("Running", if (runKm > capKm) runPts * capKm / runKm else runPts)
        add("Bike", ratePoints(rides, rules.ride))
        add("Weights", gymDays * rules.weights.perSession)
        add("Other activities", ratePoints(other, rules.other))

        val p = rules.plan
        val lifts = liftsAsked(t, rules)
        val (runsDone, bikesDone) = sessionsDone(week, checkins)
        val matched = min(runsDone, t.runs) + min(bikesDone, t.bikes) + min(gymDays, lifts)
        val asked = t.runs + t.bikes + lifts
        add("Planned sessions done", matched * p.perSession.toDouble())
        if (asked > 0 && matched >= asked) add("Every session done", p.allDone.toDouble())
        if (t.km > 0) {
            val ratio = runKm / t.km
            if (ratio >= 0.9 && ratio <= 1.1) add("Run km on plan", p.kmOnPlan.toDouble())
            if (ratio >= 1.0 && ratio <= 1.1) add("A bit more than planned", p.kmBitMore.toDouble())
        }
        add("Extra lift", min(max(0, gymDays - lifts), p.extraLiftMax) * p.extraLift.toDouble())

        val f = rules.food
        if (h.anyMeals) {
            add("Dinners at home", (h.home * f.homeDinner + h.labelPoints).toDouble())
            if (h.dinners >= f.minLogged && h.out <= f.outFreePerWeek) add("${f.outFreePerWeek} meals out or fewer", f.outUnderBonus.toDouble())
            if (h.out > f.outFreePerWeek) add("${h.out} meals out", (h.out - f.outFreePerWeek) * f.outOver.toDouble())
        }
        val dr = rules.drinks
        if (h.anyDrinks) {
            add("Days without a drink", h.dryDays * dr.dryDay.toDouble())
            if (h.drinkDays >= dr.minLoggedDays && h.drinks <= dr.weekGood) add("${h.drinks} drinks this week", dr.weekGoodBonus.toDouble())
            if (h.drinks > dr.weekMax) add("${h.drinks} drinks this week", dr.weekOver.toDouble())
            add("Days over ${dr.heavyDay} drinks", h.heavyDays * dr.heavyDayPoints.toDouble())
        }
        if (grade != null) add("Sarge's $grade", (rules.grade[grade] ?: 0).toDouble())
        streaks.forEach { (kind, n) ->
            if (n >= 2) add(streakLabel(kind, n), min(rules.streaks.perWeek * n, rules.streaks.cap).toDouble())
        }
        return WeekPoints(max(0, parts.sumOf { it.second }), parts)
    }

    /** One line on a week's meals and drinks, or null when nothing was logged in Repas. */
    fun habitsLine(h: WeekHabits): String? {
        val bits = mutableListOf<String>()
        if (h.anyMeals) bits += "${h.home} dinner${if (h.home == 1) "" else "s"} at home, ${h.out} out"
        if (h.anyDrinks) bits += "${h.drinks} drink${if (h.drinks == 1) "" else "s"} (${h.drinkDays} day${if (h.drinkDays == 1) "" else "s"} logged)"
        return bits.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** When a week without a grade gets it. */
    fun gradeWhen(w: WeekVerdict): String {
        if (w.waitingFor.isEmpty()) return "Sarge grades it on Tuesday ${GRADE_DAY.format(gradeDay(w.monday))}, or at the first sync after."
        return "Sarge grades it once " + w.waitingFor.joinToString(" and ") {
            if (it == DataFreshness.STRAVA) "Strava has synced" else "$it has been read"
        } + "."
    }

    private val GRADE_DAY = DateTimeFormatter.ofPattern("MMM d", java.util.Locale.ENGLISH)

    /** The Tuesday after the week starting [monday]: the first day it can be graded. */
    fun gradeDay(monday: LocalDate): LocalDate = monday.plusDays(8)

    fun streakLabel(kind: String, n: Int) = when (kind) {
        "plan" -> "B or better, $n weeks in a row"
        "lifts" -> "Two lifts, $n weeks in a row"
        "runs" -> "Every planned run, $n weeks in a row"
        else -> "$kind streak, $n weeks"
    }

    /** Whether a graded week keeps each streak going. */
    private fun streakHits(grade: String, runs: Int, plannedRuns: Int, gym: Int, liftsAsked: Int) = mapOf(
        "plan" to (grade == "A" || grade == "B"),
        "lifts" to (gym >= liftsAsked),
        "runs" to (plannedRuns > 0 && runs >= plannedRuns),
    )

    /** Sarge's one line on a week, in his voice, from what stood out. */
    fun sargeLine(
        n: Int, grade: String, t: WeekTarget, d: WeekDone, prevKm: Double?,
        h: WeekHabits = WeekHabits(), rules: RoadRules = RoadRules(), painNoted: Boolean = false,
    ): String {
        fun k(v: Double) = if (v >= 10) v.roundToInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
        fun pick(vararg s: String) = s[Math.floorMod(n, s.size)]
        val ratio = if (t.km > 0) d.km / t.km else 1.0
        val tooLong = t.longKm > 0 && d.longest > t.longKm * 1.15 + 1.0
        val jumped = prevKm != null && prevKm >= 10 && d.km > prevKm * 1.2 && d.km > t.km * 1.1
        if (d.runs == 0 && d.km < 1.0 && d.gymDays == 0) return pick(
            "Nothing logged. If you were sick, rest up. If not, I'll see you Monday.",
            "Empty week, recruit. The road to Chicago doesn't run itself.",
        )
        return when {
            painNoted -> pick(
                "You wrote that something hurt. Not getting hurt comes first: easy days until it's gone.",
                "Your notes say pain. Back off, recruit. A missed run beats a missed Chicago.",
            )
            ratio > 1.2 || jumped -> pick(
                "Too much, too soon. ${k(d.km)} km against ${k(t.km)} planned. Rest is training too.",
                "Easy, hotshot. ${k(d.km)} km when the plan said ${k(t.km)}. Injured runners don't reach Chicago.",
            )
            h.anyDrinks && (h.drinks > rules.drinks.weekMax || h.heavyDays > 0) -> pick(
                "${h.drinks} drinks this week. Legs don't recover on beer, recruit.",
                "The running was fine. ${h.drinks} drinks wasn't. Ease off the bar.",
            )
            tooLong -> pick(
                "That ${k(d.longest)} km run was longer than the plan. Don't get hurt on my watch.",
                "Long run went past the plan. Keep it at ${k(t.longKm)} and you'll get there in one piece.",
            )
            grade == "A" && h.drinkDays >= rules.drinks.minLoggedDays && h.drinks <= rules.drinks.weekGood -> pick(
                "On plan, two lifts, easy on the drinks. That's a soldier.",
                "Clean week, recruit. Plan done, ${h.drinks} drinks. Keep it up.",
            )
            h.out > rules.food.outFreePerWeek + 1 && grade != "A" -> pick(
                "${h.out} meals out. Fuel matters, recruit. Cook a few more.",
                "Restaurants ${h.out} times this week. Training starts in the kitchen.",
            )
            grade == "A" -> pick(
                "Textbook week, recruit. ${k(d.km)} km and ${d.gymDays} lifts. Do it again.",
                "That's how it's done. On plan, legs intact.",
                "No notes. Well, one: keep it boring like that.",
            )
            d.gymDays == 0 && ratio >= 0.9 -> pick(
                "Good running. Where were the weights? Two sessions, recruit.",
                "Legs did the work, the gym saw nothing. Two lifts next week.",
            )
            d.gymDays == 1 && ratio >= 0.9 -> pick(
                "One lift. I asked for two. Running was right on.",
                "Nice running, half the lifting. Get the second session in.",
            )
            t.runs > 0 && d.runs < t.runs && ratio >= 0.75 -> pick(
                "You missed a run. The plan had ${t.runs}, you did ${d.runs}.",
                "${d.runs} of ${t.runs} runs. Close isn't on the plan, recruit.",
            )
            ratio < 0.6 -> pick(
                "${k(d.km)} of ${k(t.km)} km. If something hurts, tell the plan. If not, get out there.",
                "Light week: ${k(d.km)} km of ${k(t.km)}. Chicago is still 42.2 km long.",
            )
            ratio < 0.9 -> pick(
                "Solid, but you left ${k(t.km - d.km)} km on the road.",
                "Almost. ${k(d.km)} of ${k(t.km)} km. Finish the job next week.",
            )
            else -> pick(
                "Decent week. Tighten it up and it's an A.",
                "Good work. Nothing fancy, just the plan. Keep stacking.",
            )
        }
    }

    /**
     * Works the whole state out. [saved] holds what must not change; the result's
     * second value is the new save (with weeks newly graded, bosses started or ended,
     * unlocks newly earned). A week is graded from its Tuesday on, once [fresh] says the data
     * is from that day or later; until then its points are provisional and nothing is saved for it.
     */
    fun compute(
        today: LocalDate,
        activities: Collection<CActivity>,
        gymSessionDates: Collection<LocalDate>,
        plan: ChicagoPlanData,
        overrides: ChicagoOverrides,
        saved: RoadSave,
        now: Long = System.currentTimeMillis(),
        rules: RoadRules = RoadRules(version = -1),
        meals: Map<LocalDate, MealDay> = emptyMap(),
        checkins: Map<Long, CheckIn> = emptyMap(),
        fresh: DataFreshness = DataFreshness(),
    ): Pair<RoadState, RoadSave> {
        // An activity matched to a planned session counts in the week that session was planned.
        val activities = activities.map { a ->
            val d = ActivityMatch.countedDate(a, checkins)
            if (d != a.date) a.copy(date = d) else a
        }
        val start = plan.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val inRange = activities.filter { !it.date.isBefore(start) && !it.date.isAfter(today) }
        val runs = activities.filter { it.isRun && it.km >= 1.0 && !it.date.isBefore(start) && !it.date.isAfter(today) }
        val gymDays = (gymSessionDates + activities.filter { it.isStrength }.map { it.date })
            .filter { !it.isBefore(start) && !it.isAfter(today) }.toSet()
        val roadStart = plan.start
        val raceDay = plan.raceDay
        if (today.isBefore(start)) return RoadState.empty(roadStart, raceDay).copy(rules = rules, levelNext = rules.pointsFor(2)) to saved

        val savedV = saved.verdicts.associateBy { it.n }.toMutableMap()
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekCount = ChronoUnit.WEEKS.between(start, thisMonday).toInt() + 1
        val weeks = mutableListOf<WeekVerdict>()
        var current: WeekVerdict? = null
        val recentKm = ArrayDeque<Double>()
        var recentLongest = 0.0
        var prevKm: Double? = null
        var weekPointsTotal = 0
        val streak = mutableMapOf<String, Int>()
        for (n in 1..weekCount) {
            val monday = start.plusWeeks((n - 1).toLong())
            val target = target(monday, plan, overrides, recentKm.toList(), recentLongest)
            val isCurrent = monday == thisMonday
            val done = done(monday, runs, gymDays, if (isCurrent) today else null, checkins, inRange)
            val gradeDay = gradeDay(monday)
            val sv = savedV[n]
            val weekActs = inRange.filter { !it.date.isBefore(monday) && !it.date.isAfter(monday.plusDays(6)) }
            fun nextStreaks(hits: Map<String, Boolean>): Map<String, Int> =
                rules.streaks.kinds.associateWith { k -> if (hits[k] == true) (streak[k] ?: 0) + 1 else 0 }
            val verdict = when {
                sv != null -> {
                    val t = WeekTarget(sv.plannedKm, sv.plannedRuns, target.longKm, target.fromPlan, target.bikes, target.lifts)
                    val d = WeekDone(sv.km, sv.runs, sv.longest, sv.gym)
                    val st = nextStreaks(streakHits(sv.grade, sv.runs, sv.plannedRuns, sv.gym, sv.plannedLifts))
                    val pts = if (sv.points >= 0) WeekPoints(sv.points, sv.parts.toList())
                    else weekPoints(rules, target, weekActs, done.gymDays, sv.grade, st, checkins = checkins)
                    if (sv.points < 0) savedV[n] = sv.copy(points = pts.total, parts = pts.parts.toMap(), rules = rules.version,
                        plannedLifts = liftsAsked(target, rules))
                    streak.putAll(st)
                    val h = WeekHabits(dinners = sv.dinners, home = sv.dinners - sv.mealsOut, out = sv.mealsOut,
                        drinkDays = sv.drinkDays, drinks = sv.drinks)
                    WeekVerdict(n, monday, t, d, sv.grade, sv.score, sv.line, true, pts, h)
                }
                else -> {
                    val h = habits(monday, meals, rules, if (isCurrent) today else null)
                    val s = score(target, done, prevKm, h, rules)
                    val g = Grade.of(s)
                    val due = !today.isBefore(gradeDay)
                    val waitingFor = if (due) fresh.missing(gradeDay) else emptyList()
                    val settledNow = due && waitingFor.isEmpty()
                    val pts = if (settledNow) {
                        val st = nextStreaks(streakHits(g, done.runs, target.runs, done.gymDays, liftsAsked(target, rules)))
                        streak.putAll(st)
                        weekPoints(rules, target, weekActs, done.gymDays, g, st, h, checkins)
                    } else weekPoints(rules, target, weekActs.filter { !it.date.isAfter(today) }, done.gymDays, h = h, checkins = checkins)
                    val pain = weekActs.any { a -> checkins[a.id]?.let(ActivityMatch::hurt) == true }
                    val v = WeekVerdict(n, monday, target, done, g, s, sargeLine(n, g, target, done, prevKm, h, rules, pain), settledNow, pts, h, waitingFor)
                    if (v.settled) savedV[n] = SavedVerdict(n, monday.toString(), g, s, v.line, round1(done.km), round1(target.km),
                        done.runs, target.runs, done.gymDays, round1(done.longest), now,
                        pts.total, pts.parts.toMap(), rules.version, liftsAsked(target, rules),
                        h.dinners, h.out, h.drinkDays, h.drinks)
                    v
                }
            }
            weekPointsTotal += verdict.points.total
            if (isCurrent) current = verdict else weeks += verdict
            recentKm.addLast(verdict.done.km); if (recentKm.size > 4) recentKm.removeFirst()
            recentLongest = max(recentLongest, verdict.done.longest)
            prevKm = verdict.done.km
        }
        val settled = weeks.filter { it.settled }

        // Bosses, one at a time, in level order.
        val bosses = saved.bosses.associateBy { it.level }.toMutableMap()
        fun xpNow(): Int {
            val won = bosses.values.count { it.status == "won" }
            return weekPointsTotal + rules.bossWin * won
        }
        val weekFn = { monday: LocalDate ->
            Triple(target(monday, plan, overrides, emptyList(), recentLongest), done(monday, runs, gymDays, today, checkins, inRange), monday)
        }
        var changed = true
        while (changed) {
            changed = false
            // settle the active one
            bosses.values.filter { it.status == "active" }.forEach { b ->
                val ev = evaluate(b, today, runs, gymDays, weekFn, settled + listOfNotNull(current))
                if (ev.won) { bosses[b.level] = b.copy(status = "won", doneOn = ev.on.toString(), savedAt = now); changed = true }
                // A day of grace after the window, for a run that syncs late, and not before a sync made after it.
                else if (LocalDate.parse(b.to).plusDays(2).let { !today.isBefore(it) && fresh.stravaIn(it) }) { bosses[b.level] = b.copy(status = "escaped", doneOn = b.to, savedAt = now); changed = true }
            }
            if (bosses.values.none { it.status == "active" }) {
                val level = rules.levelFor(xpNow())
                val nextLevel = Bosses.levelsFrom(level).firstOrNull { it !in bosses }
                if (nextLevel != null) {
                    val def = Bosses.forLevel(nextLevel)
                    val (from, to) = if (def.planWeeks > 0) {
                        val m = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
                        m to m.plusWeeks(def.planWeeks.toLong()).minusDays(1)
                    } else today to today.plusDays(def.days.toLong() - 1)
                    val tgt = if (def.key == "cruiser") {
                        val planned = (0 until def.days).flatMap { ChicagoPlanOverrides.dayPlan(from.plusDays(it.toLong()), overrides, plan) }
                            .filter { it.kind == PlannedItem.RUN }.mapNotNull { kmIn(it) }.maxOrNull()
                        max(8.0, planned ?: recentLongest).roundToInt().toDouble()
                    } else 0.0
                    bosses[nextLevel] = SavedBoss(nextLevel, def.key, today.toString(), from.toString(), to.toString(), target = tgt, savedAt = now)
                    changed = true
                }
            }
        }
        val xp = xpNow()
        val level = rules.levelFor(xp)

        fun view(b: SavedBoss): BossView {
            val def = Bosses.all.firstOrNull { it.key == b.key } ?: Bosses.all.first()
            val ev = evaluate(b, today, runs, gymDays, weekFn, settled + listOfNotNull(current))
            val task = if (def.key == "cruiser") "One steady run of ${b.target.roundToInt()} km or more. That's the longest run your plan has in these 10 days." else def.task
            return BossView(def, b.level, Bosses.rematch(b.level), LocalDate.parse(b.from), LocalDate.parse(b.to), b.status,
                if (b.status == "won") 1.0 else ev.progress, ev.text, task)
        }
        val ordered = bosses.values.sortedByDescending { it.level }
        val boss = ordered.firstOrNull { it.status == "active" }?.let(::view)
        val past = ordered.filter { it.status != "active" }.map(::view)

        // Unlocks
        var run = 0; var best = 0
        settled.sortedBy { it.n }.forEach { if (it.grade == "A" || it.grade == "B") { run++; best = max(best, run) } else run = 0 }
        val weekGym = (settled + listOfNotNull(current)).count { it.done.gymDays >= 2 }
        val stats = RoadStats(
            runKm = runs.sumOf { it.km },
            runCount = runs.size,
            gymDays = gymDays.size,
            twoLiftWeeks = weekGym,
            gradeA = settled.count { it.grade == "A" },
            bPlusStreak = best,
            longestRun = runs.maxOfOrNull { it.km } ?: 0.0,
            hillyRun = runs.any { it.elevM >= 150.0 },
            nightRun = runs.any { startHour(it.start)?.let { h -> h < 6.5 || h >= 20.5 } == true },
            bossesWon = bosses.values.count { it.status == "won" },
        )
        val unlocks = saved.unlocks.associateBy { it.key }.toMutableMap()
        Unlocks.all.forEach { u -> if (u.key !in unlocks && u.earned(stats)) unlocks[u.key] = SavedUnlock(u.key, today.toString(), false, now) }

        // The road follows the calendar; each big city is reached on its date.
        val mapKm = Route.kmOn(today, roadStart, raceDay)
        val miles = saved.milestones.associateBy { it.key }.toMutableMap()
        Milestones.all.forEach { m ->
            val due = Route.dateAt(m.km, roadStart, raceDay)
            if (m.key !in miles && !today.isBefore(due)) miles[m.key] = SavedMilestone(m.key, due.toString(), false, now)
        }
        val milestoneViews = Milestones.all.map { m ->
            val s = miles[m.key]
            MilestoneView(m, s != null, s?.let { LocalDate.parse(it.on) } ?: Route.dateAt(m.km, roadStart, raceDay))
        }

        val state = RoadState(
            start = start,
            started = true,
            mapKm = mapKm,
            raceDay = raceDay,
            xp = xp,
            level = level,
            levelFloor = rules.pointsFor(level),
            levelNext = rules.pointsFor(level + 1),
            current = current,
            weeks = weeks.sortedByDescending { it.n },
            boss = boss,
            pastBosses = past,
            unlocked = unlocks.keys,
            unseen = unlocks.values.filter { !it.seen }.sortedBy { it.on }.mapNotNull { Unlocks.byKey(it.key) },
            rules = rules,
            streaks = streak.toMap(),
            milestones = milestoneViews,
            unseenMilestones = miles.values.filter { !it.seen }.sortedBy { it.on }.mapNotNull { Milestones.byKey(it.key) },
        )
        val save = RoadSave(
            verdicts = savedV.values.sortedBy { it.n },
            bosses = bosses.values.sortedBy { it.level },
            unlocks = unlocks.values.sortedBy { it.on },
            milestones = miles.values.sortedBy { it.on },
        )
        return state to save
    }

    private class Eval(val won: Boolean, val on: LocalDate, val progress: Double, val text: String)

    private fun evaluate(
        b: SavedBoss,
        today: LocalDate,
        runs: List<CActivity>,
        gymDays: Set<LocalDate>,
        weekFn: (LocalDate) -> Triple<WeekTarget, WeekDone, LocalDate>,
        graded: List<WeekVerdict>,
    ): Eval {
        val from = LocalDate.parse(b.from)
        val to = LocalDate.parse(b.to)
        val end = if (today.isBefore(to)) today else to
        val inWindow = runs.filter { !it.date.isBefore(from) && !it.date.isAfter(end) }
        val gym = gymDays.filter { !it.isBefore(from) && !it.isAfter(end) }.sorted()
        fun k(v: Double) = if (v >= 10) v.roundToInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
        return when (b.key) {
            "storm" -> {
                val sorted = inWindow.sortedBy { it.date }
                Eval(sorted.size >= 3, sorted.getOrNull(2)?.date ?: end, min(1.0, sorted.size / 3.0), "${min(3, sorted.size)} of 3 runs")
            }
            "spider" -> Eval(gym.size >= 3, gym.getOrNull(2) ?: end, min(1.0, gym.size / 3.0), "${min(3, gym.size)} of 3 lifts")
            "cruiser" -> {
                val target = max(8.0, b.target)
                val hit = inWindow.firstOrNull { it.km >= target - 0.05 }
                val longest = inWindow.maxOfOrNull { it.km } ?: 0.0
                Eval(hit != null, hit?.date ?: end, min(1.0, longest / target), "Longest so far: ${k(longest)} of ${k(target)} km")
            }
            "sarge" -> {
                if (today.isBefore(from)) return Eval(false, end, 0.0, "Starts Monday")
                val (t, d) = weekFn(from)
                val runsOk = d.runs >= t.runs
                val kmOk = t.km <= 0 || d.km >= t.km * 0.9
                val over = t.km > 0 && d.km > t.km * 1.1
                val p = min(1.0, (min(1.0, if (t.runs > 0) d.runs.toDouble() / t.runs else 1.0) + min(1.0, if (t.km > 0) d.km / (t.km * 0.9) else 1.0)) / 2)
                // Won once the week is over and it was on plan, not over it.
                val won = runsOk && kmOk && !over && !today.isBefore(to)
                Eval(won, to, if (over) 0.5 else p, "${d.runs} of ${t.runs} runs · ${k(d.km)} of ${k(t.km)} km")
            }
            "oni" -> {
                if (today.isBefore(from)) return Eval(false, end, 0.0, "Starts Monday")
                var ok = 0
                for (w in 0 until 2) {
                    val m = from.plusWeeks(w.toLong())
                    if (today.isBefore(m)) break
                    val (t, d) = weekFn(m)
                    val good = (t.km <= 0 || d.km >= t.km * 0.9) && d.gymDays >= 2
                    if (good) ok++
                    if (!good && !today.isBefore(m.plusDays(7))) return Eval(false, end, ok / 2.0, "$ok of 2 weeks")
                }
                Eval(ok == 2, to, ok / 2.0, "$ok of 2 weeks")
            }
            "dragon" -> {
                if (today.isBefore(from)) return Eval(false, end, 0.0, "Starts Monday")
                val (t, d) = weekFn(from)
                val s = score(t, d, null)
                val won = !today.isBefore(to) && s >= 88
                Eval(won, to, min(1.0, s / 88.0), "Score so far: $s, an A takes 88")
            }
            else -> Eval(false, end, 0.0, "")
        }
    }

    private fun startHour(start: String): Double? = runCatching {
        val t = start.substringAfter('T').take(5)
        t.substring(0, 2).toInt() + t.substring(3, 5).toInt() / 60.0
    }.getOrNull()

    private fun round1(v: Double) = Math.round(v * 10) / 10.0
}
