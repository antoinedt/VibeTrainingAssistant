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
