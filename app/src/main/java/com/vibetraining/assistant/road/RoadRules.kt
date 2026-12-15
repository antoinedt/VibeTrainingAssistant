package com.vibetraining.assistant.road

import android.content.Context
import com.vibetraining.assistant.data.AppJson
import com.vibetraining.assistant.data.DriveService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * How Road to Chicago points are given. The rules live in Drive as road_rules_<n>.json
 * in the VibeTrainingAssistant folder (highest n wins), so they can be changed each
 * month without a new build. A week keeps the points it got when Sarge graded it; new
 * rules count from the next week graded. Format: docs/road-rules.md.
 */

/** Points for one kind of activity. Any of the three can be used; [dayCap] limits one day. */
@Serializable
data class Rate(
    val perKm: Double = 0.0,
    val perMin: Double = 0.0,
    val perSession: Double = 0.0,
    val dayCap: Double = 0.0,
)

@Serializable
data class PlanBonus(
    /** Each planned run, bike or lift session done that week (matched by kind, within the week). */
    val perSession: Int = 10,
    /** Every planned session of the week done. */
    val allDone: Int = 30,
    /** Run km within 90-110% of the plan. */
    val kmOnPlan: Int = 20,
    /** Run km at 100-110% of the plan: a bit more, not too much. */
    val kmBitMore: Int = 10,
    /** Lifts the week asks for when the plan names none. */
    val liftsPerWeek: Int = 2,
    /** Each lift past what the week asked for, up to [extraLiftMax]. */
    val extraLift: Int = 10,
    val extraLiftMax: Int = 1,
    /** Run km past this share of the planned km earn no points (not getting hurt comes first). */
    val runKmCapOfPlan: Double = 1.2,
)

@Serializable
data class StreakBonus(
    /** Points per week in the streak, so the 3rd week in a row gets 3 x perWeek, up to [cap]. */
    val perWeek: Int = 10,
    val cap: Int = 60,
    /** Which streaks count: "plan" (graded B or better), "lifts" (two lifts or more), "runs" (every planned run). */
    val kinds: List<String> = listOf("plan", "lifts", "runs"),
)

@Serializable
data class LevelCurve(
    /** Points to reach level L: base x (L-1)^exponent. Above 1, each level takes longer than the last. */
    val base: Double = 100.0,
    val exponent: Double = 1.6,
)

/** Dinners logged in the Repas app. */
@Serializable
data class FoodRules(
    /** Each dinner cooked at home (any logged dinner not named in [outNames]). */
    val homeDinner: Int = 5,
    /** Added to a home dinner with one of these Repas labels (the best one counts). */
    val labels: Map<String, Int> = mapOf("Végétarien" to 3, "Poisson" to 3),
    /** Dinner names that mean eating out. */
    val outNames: List<String> = listOf("Restaurant", "Buffet", "Resto", "Take-out", "Livraison"),
    /** A week with at most this many meals out, and at least [minLogged] dinners logged, gets [outUnderBonus]. */
    val outFreePerWeek: Int = 2,
    val outUnderBonus: Int = 15,
    val minLogged: Int = 5,
    /** Points per meal out past [outFreePerWeek] (negative takes points away). */
    val outOver: Int = -5,
)

/** Daily drink counts logged in the Repas app. A day not logged counts as nothing, not as zero. */
@Serializable
data class DrinkRules(
    /** Each day logged with no drink. */
    val dryDay: Int = 5,
    /** Week total at or under [weekGood], with at least [minLoggedDays] days logged, earns [weekGoodBonus]. */
    val weekGood: Int = 6,
    val weekGoodBonus: Int = 20,
    val minLoggedDays: Int = 5,
    /** Week total over [weekMax] adds [weekOver] (negative takes points away). */
    val weekMax: Int = 12,
    val weekOver: Int = -20,
    /** A day with more than [heavyDay] drinks adds [heavyDayPoints]. */
    val heavyDay: Int = 4,
    val heavyDayPoints: Int = -10,
)

/** How meals and drinks move Sarge's 0-100 weekly score (points off). Only logged days count. */
@Serializable
data class SargeHabits(
    val drinksOverWeekMax: Int = 8,
    val perHeavyDay: Int = 4,
    val heavyDayMax: Int = 8,
    /** Off when meals out pass outFreePerWeek + 1. */
    val manyMealsOut: Int = 4,
    /** Added back (up to 100) for a week at or under drinks.weekGood with enough days logged. */
    val goodDrinkWeek: Int = 3,
)

@Serializable
data class RoadRules(
    val version: Int = 0,
    val note: String = "",
    val run: Rate = Rate(perKm = 3.0),
    val ride: Rate = Rate(perMin = 0.4, dayCap = 60.0),
    val weights: Rate = Rate(perSession = 20.0),
    /** Anything that isn't a run, a ride or weights: walks, hikes, swims, skis, yoga... */
    val other: Rate = Rate(perMin = 0.25, dayCap = 30.0),
    val plan: PlanBonus = PlanBonus(),
    /** Points added to the week by Sarge's grade. */
    val grade: Map<String, Int> = mapOf("A" to 40, "B" to 25, "C" to 10, "D" to 0),
    val streaks: StreakBonus = StreakBonus(),
    val bossWin: Int = 100,
    val levels: LevelCurve = LevelCurve(),
    val food: FoodRules = FoodRules(),
    val drinks: DrinkRules = DrinkRules(),
    val sargeHabits: SargeHabits = SargeHabits(),
) {
    fun pointsFor(level: Int): Int = if (level <= 1) 0 else (levels.base * (level - 1).toDouble().pow(levels.exponent)).roundToInt()

    fun levelFor(points: Int): Int {
        var l = 1
        while (pointsFor(l + 1) <= points && l < 999) l++
        return l
    }
}

object RoadRulesStore {
    const val BASE = "road_rules"
    private const val CACHE = "road_rules_cache.json"

    private val _state = MutableStateFlow(RoadRules(version = -1))
    /** The rules in use: newest read from Drive, else the phone's cached copy, else the built-in ones. */
    val state: StateFlow<RoadRules> = _state
    private var cacheFile: File? = null

    fun init(context: Context) {
        if (cacheFile != null) return
        val f = File(context.filesDir, CACHE)
        cacheFile = f
        runCatching { parse(f.readText()) }.getOrNull()?.let { _state.value = it }
    }

    fun parse(text: String): RoadRules = AppJson.compact.decodeFromString(RoadRules.serializer(), text)

    fun update(text: String, version: Int): Boolean {
        val r = runCatching { parse(text).copy(version = version) }.getOrNull() ?: return false
        _state.value = r
        cacheFile?.let { f -> runCatching { f.writeText(AppJson.pretty.encodeToString(RoadRules.serializer(), r)) } }
        return true
    }

    /** Reads the newest rules file when signed in; keeps the cached copy otherwise. */
    suspend fun refresh(drive: DriveService, timeoutMs: Long = 30_000) {
        if (!drive.isSignedIn()) return
        withTimeoutOrNull(timeoutMs) { drive.readRoadRules() }?.getOrNull()?.let { (v, text) ->
            if (v != _state.value.version) update(text, v)
        }
    }
}
