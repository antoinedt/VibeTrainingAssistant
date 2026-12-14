package com.vibetraining.assistant.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Chicago Marathon 2027 — winter base block (Dec 14, 2026 → May 30, 2027).
 *
 * Everything the Chicago section stores lives in ONE file in the training Drive
 * folder, `chicago_log.json`, so it can be read for analysis outside the app:
 *
 *   {
 *     "version": 1,
 *     "updated": "<ISO instant>",
 *     "plan_start": "2026-12-14",
 *     "activities": [ {id, name, sport, date, start, km, moving_s, elev_m, avg_hr, effort}, … ],
 *     "checkins":   [ {id, date, type, effort, pain, where:[…], note, saved_at}, … ],
 *     "weeknotes":  [ {n, text, saved_at}, … ]
 *   }
 *
 * The plan is bundled below. If `chicago_plan.json` exists in the same folder
 * ({"weeks":[{n,start,phase,runs,km,long_km,hard,recovery}, …]}) it replaces the
 * bundled plan, so targets can be revised without a new APK.
 */

const val CHICAGO_LOG_FILE = "chicago_log.json"
const val CHICAGO_PLAN_FILE = "chicago_plan.json"

data class PlanWeek(
    val n: Int,
    val start: LocalDate,
    val phase: String,
    val runs: Int,
    val km: Double,
    val longKm: Double,
    val hard: String,
    val recovery: Boolean
) {
    val end: LocalDate get() = start.plusDays(6)
}

object ChicagoPlan {
    val START: LocalDate = LocalDate.of(2026, 12, 14)
    val RACE_DAY: LocalDate = LocalDate.of(2027, 10, 10)

    /** Strava activities from this date on are pulled (a little before week 1 for context). */
    val SYNC_FROM: LocalDate = LocalDate.of(2026, 12, 1)

    /** Office days: no runs planned. */
    val NO_RUN_DAYS = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)

    private fun w(n: Int, phase: String, runs: Int, km: Double, long: Double, hard: String, rec: Boolean = false) =
        PlanWeek(n, START.plusWeeks((n - 1).toLong()), phase, runs, km, long, hard, rec)

    val bundled: List<PlanWeek> = listOf(
        w(1, "Restart", 3, 18.0, 8.0, "Bike: 5 x 1 min hard, 2 min easy"),
        w(2, "Restart", 3, 21.0, 9.0, "Bike: 6 x 1 min hard, 2 min easy"),
        w(3, "Restart", 3, 18.0, 8.0, "Bike: easy spin with 4 x 30 s quick", true),
        w(4, "Restart", 3, 24.0, 10.0, "Bike: 4 x 3 min hard, 2 min easy"),
        w(5, "Aerobic base", 4, 27.0, 11.0, "Bike: 5 x 3 min hard, 2 min easy"),
        w(6, "Aerobic base", 4, 30.0, 12.0, "Bike: 4 x 5 min threshold, 2 min easy"),
        w(7, "Aerobic base", 4, 33.0, 13.0, "Bike: 3 x 8 min threshold, 3 min easy"),
        w(8, "Aerobic base", 4, 26.0, 10.0, "Bike: easy spin with 4 x 30 s quick", true),
        w(9, "Aerobic base", 4, 34.0, 14.0, "Bike: 5 x 5 min threshold, 2 min easy"),
        w(10, "Aerobic base", 4, 36.0, 15.0, "Bike: 3 x 10 min threshold, 3 min easy"),
        w(11, "Aerobic base", 4, 38.0, 16.0, "Bike: 2 x 15 min threshold, 4 min easy"),
        w(12, "Aerobic base", 4, 30.0, 12.0, "Bike: easy spin with 4 x 30 s quick", true),
        w(13, "Development", 4, 38.0, 16.0, "Bike: 3 x 12 min threshold, 3 min easy"),
        w(14, "Development", 4, 40.0, 17.0, "Bike: 6 x 3 min very hard, 3 min easy"),
        w(15, "Development", 4, 42.0, 18.0, "Bike: 2 x 20 min threshold, 5 min easy"),
        w(16, "Development", 4, 34.0, 13.0, "Bike: easy spin, plus strides outdoors if the paths are clear", true),
        w(17, "Development", 4, 42.0, 18.0, "Run (Wed): tempo 3 x 8 min at 4:45-4:55/km, 2 min jog"),
        w(18, "Development", 4, 44.0, 19.0, "Run (Wed): tempo 3 x 10 min"),
        w(19, "Development", 4, 45.0, 20.0, "Run (Wed): 5 x 1 km at about 4:30/km, 2 min jog"),
        w(20, "Development", 4, 36.0, 14.0, "Optional 5 km time trial", true),
        w(21, "Consolidation", 4, 45.0, 20.0, "Run (Wed): 20 min continuous tempo"),
        w(22, "Consolidation", 4, 47.0, 21.0, "Run (Wed): 6 x 1 km at about 4:30/km"),
        w(23, "Consolidation", 4, 48.0, 22.0, "Run (Wed): 25 min continuous tempo"),
        w(24, "Consolidation", 4, 38.0, 16.0, "Optional 10 km time trial to set June paces", true)
    )

    fun weekOf(date: LocalDate): Int =
        Math.floorDiv(ChronoUnit.DAYS.between(START, date), 7L).toInt() + 1

    fun daysToRace(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, RACE_DAY).coerceAtLeast(0)

    /**
     * What the plan has for one day, following the typical week: Mon easy, Tue indoor bike
     * (weeks 1-16), Wed easy or the run workout (from week 17), Thu rest, Fri long run,
     * Sat easy bike, Sun easy. A 3-run week drops Monday's run. Empty outside the plan.
     */
    fun dayPlan(date: LocalDate, weeks: List<PlanWeek> = bundled): List<PlannedItem> {
        if (date == RACE_DAY) return listOf(PlannedItem(PlannedItem.RACE, "Chicago Marathon", "42.2 km"))
        val week = weeks.firstOrNull { !date.isBefore(it.start) && !date.isAfter(it.end) } ?: return emptyList()
        val bikeHard = week.hard.startsWith("Bike", ignoreCase = true)
        val runWorkout = week.hard.startsWith("Run", ignoreCase = true)
        val easyCount = (week.runs - 1).coerceAtLeast(1)
        val easyKm = ((week.km - week.longKm) / easyCount).coerceAtLeast(0.0)
        fun kmText(v: Double) = if (v <= 0) "" else "about ${Math.round(v)} km"
        val easy = PlannedItem(PlannedItem.RUN, "Easy run", kmText(easyKm))
        val rec = if (week.recovery) " (lighter week)" else ""
        return when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> if (week.runs >= 4) listOf(easy) else emptyList()
            DayOfWeek.TUESDAY -> if (bikeHard) listOf(
                PlannedItem(PlannedItem.BIKE, "Indoor bike$rec", week.hard.removePrefix("Bike:").trim())
            ) else emptyList()
            DayOfWeek.WEDNESDAY -> if (runWorkout) listOf(
                PlannedItem(PlannedItem.RUN, "Run workout$rec", week.hard.substringAfter(":").trim())
            ) else listOf(easy)
            DayOfWeek.THURSDAY -> emptyList()
            DayOfWeek.FRIDAY -> listOf(PlannedItem(PlannedItem.RUN, "Long run$rec", kmText(week.longKm).removePrefix("about ")))
            DayOfWeek.SATURDAY -> listOf(
                if (!bikeHard && !runWorkout && week.hard.isNotBlank())
                    PlannedItem(PlannedItem.RUN, week.hard, "")
                else PlannedItem(PlannedItem.BIKE, "Easy bike", "optional")
            )
            DayOfWeek.SUNDAY -> listOf(easy)
            else -> emptyList()
        }
    }

    /** Parses `chicago_plan.json`; null when absent or malformed (bundled plan is used). */
    fun parse(text: String?): List<PlanWeek>? = runCatching {
        if (text.isNullOrBlank()) return null
        val arr = JSONObject(text).getJSONArray("weeks")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val n = o.getInt("n")
            PlanWeek(
                n = n,
                start = o.optString("start").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
                    ?: START.plusWeeks((n - 1).toLong()),
                phase = o.optString("phase"),
                runs = o.optInt("runs", 4),
                km = o.optDouble("km", 0.0),
                longKm = o.optDouble("long_km", 0.0),
                hard = o.optString("hard", o.optString("quality")),
                recovery = o.optBoolean("recovery", false)
            )
        }.sortedBy { it.n }.takeIf { it.isNotEmpty() }
    }.getOrNull()
}

/** One planned item on a day of the Chicago plan. */
data class PlannedItem(
    val kind: String,
    val title: String,
    val detail: String,
    /** Structured blocks for a bike item, when Claude's plan gave them. */
    val steps: List<PlanStep> = emptyList(),
) {
    companion object {
        const val RUN = "run"
        const val BIKE = "bike"
        const val RACE = "race"
        const val GYM = "gym"
    }
}

/** Session kinds. A check-in's type overrides the automatic guess. */
object Kind {
    const val EASY = "easy"
    const val LONG = "long"
    const val HARD_RUN = "hard_run"
    const val HARD_BIKE = "hard_bike"
    const val BIKE = "bike"
    const val STRENGTH = "strength"
    const val OTHER = "other"

    val choices = listOf(EASY, LONG, HARD_RUN, HARD_BIKE, BIKE, STRENGTH, OTHER)

    fun label(k: String): String = when (k) {
        EASY -> "Easy run"
        LONG -> "Long run"
        HARD_RUN -> "Hard run"
        HARD_BIKE -> "Hard bike"
        BIKE -> "Easy bike"
        STRENGTH -> "Strength"
        else -> "Other"
    }

    fun isHard(k: String) = k == HARD_RUN || k == HARD_BIKE
}

data class CActivity(
    val id: Long,
    val name: String,
    val sport: String,
    val date: LocalDate,
    val start: String,
    val km: Double,
    val movingSec: Int,
    val elevM: Double,
    val avgHr: Double?,
    val effort: Int?
) {
    val isRun: Boolean get() = sport.contains("Run", ignoreCase = true)
    val isRide: Boolean get() = sport.contains("Ride", ignoreCase = true) || sport.contains("Cycl", ignoreCase = true)
    val isStrength: Boolean get() = sport.contains("Weight", ignoreCase = true) ||
        sport.contains("Workout", ignoreCase = true) || sport.contains("Crossfit", ignoreCase = true)
    val paceSec: Int? get() = if (isRun && km > 0.2) (movingSec / km).toInt() else null

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("sport", sport)
        put("date", date.toString()); put("start", start)
        put("km", Math.round(km * 100) / 100.0); put("moving_s", movingSec)
        put("elev_m", Math.round(elevM).toInt())
        avgHr?.let { put("avg_hr", Math.round(it).toInt()) }
        effort?.let { put("effort", it) }
    }

    companion object {
        fun fromStrava(d: StravaActivityDetail) = CActivity(
            id = d.id,
            name = d.name,
            sport = d.type,
            date = runCatching { LocalDate.parse(d.startDateLocal.take(10)) }.getOrDefault(LocalDate.now()),
            start = d.startDateLocal,
            km = d.distanceMeters / 1000.0,
            movingSec = d.movingTimeSec,
            elevM = d.elevationGain,
            avgHr = d.averageHeartrate,
            effort = d.sufferScore
        )

        fun fromJson(o: JSONObject) = CActivity(
            id = o.getLong("id"),
            name = o.optString("name"),
            sport = o.optString("sport"),
            date = LocalDate.parse(o.getString("date")),
            start = o.optString("start"),
            km = o.optDouble("km", 0.0),
            movingSec = o.optInt("moving_s", 0),
            elevM = o.optDouble("elev_m", 0.0),
            avgHr = if (o.has("avg_hr")) o.optDouble("avg_hr") else null,
            effort = if (o.has("effort")) o.optInt("effort") else null
        )
    }
}

data class CheckIn(
    val id: Long,
    val date: String,
    val type: String,
    val effort: Int,
    val pain: Int,
    val where: List<String>,
    val note: String,
    val savedAt: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("date", date); put("type", type)
        put("effort", effort); put("pain", pain)
        put("where", JSONArray(where)); put("note", note); put("saved_at", savedAt)
    }

    companion object {
        fun fromJson(o: JSONObject): CheckIn {
            val w = o.optJSONArray("where") ?: JSONArray()
            return CheckIn(
                id = o.getLong("id"),
                date = o.optString("date"),
                type = o.optString("type"),
                effort = o.optInt("effort", 3),
                pain = o.optInt("pain", 0),
                where = (0 until w.length()).map { w.optString(it) },
                note = o.optString("note"),
                savedAt = o.optString("saved_at")
            )
        }
    }
}

data class ChicagoLog(
    val activities: Map<Long, CActivity> = emptyMap(),
    val checkins: Map<Long, CheckIn> = emptyMap(),
    val notes: Map<Int, String> = emptyMap()
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("updated", Instant.now().toString())
        root.put("plan_start", ChicagoPlan.START.toString())
        root.put("activities", JSONArray().apply {
            activities.values.sortedBy { it.start }.forEach { put(it.toJson()) }
        })
        root.put("checkins", JSONArray().apply {
            checkins.values.sortedBy { it.date }.forEach { put(it.toJson()) }
        })
        root.put("weeknotes", JSONArray().apply {
            notes.toSortedMap().forEach { (n, t) -> put(JSONObject().put("n", n).put("text", t)) }
        })
        return root.toString(2)
    }

    fun withActivities(fresh: List<CActivity>): ChicagoLog =
        copy(activities = activities + fresh.associateBy { it.id })

    fun withCheckIn(c: CheckIn): ChicagoLog = copy(checkins = checkins + (c.id to c))

    fun withNote(n: Int, text: String): ChicagoLog =
        copy(notes = if (text.isBlank()) notes - n else notes + (n to text))

    fun weekActivities(n: Int): List<CActivity> =
        activities.values.filter { ChicagoPlan.weekOf(it.date) == n }.sortedBy { it.start }

    /** Session kind for each activity of a week (check-in type first, then a guess). */
    fun kinds(n: Int): List<Pair<CActivity, String>> {
        val acts = weekActivities(n)
        val longest = acts.filter { it.isRun }.maxByOrNull { it.km }
        return acts.map { a ->
            val set = checkins[a.id]?.type?.takeIf { it.isNotBlank() }
            a to (set ?: when {
                a.isRun && a == longest && a.km >= 8.0 -> Kind.LONG
                a.isRun && (a.paceSec ?: 999) < 305 -> Kind.HARD_RUN
                a.isRun -> Kind.EASY
                a.isRide -> Kind.BIKE
                a.isStrength -> Kind.STRENGTH
                else -> Kind.OTHER
            })
        }
    }

    fun runKm(n: Int): Double = weekActivities(n).filter { it.isRun }.sumOf { it.km }

    companion object {
        fun parse(text: String?): ChicagoLog {
            if (text.isNullOrBlank()) return ChicagoLog()
            return runCatching {
                val root = JSONObject(text)
                val acts = root.optJSONArray("activities") ?: JSONArray()
                val cis = root.optJSONArray("checkins") ?: JSONArray()
                val wn = root.optJSONArray("weeknotes") ?: JSONArray()
                ChicagoLog(
                    activities = (0 until acts.length())
                        .mapNotNull { runCatching { CActivity.fromJson(acts.getJSONObject(it)) }.getOrNull() }
                        .associateBy { it.id },
                    checkins = (0 until cis.length())
                        .mapNotNull { runCatching { CheckIn.fromJson(cis.getJSONObject(it)) }.getOrNull() }
                        .associateBy { it.id },
                    notes = (0 until wn.length())
                        .mapNotNull { i -> wn.optJSONObject(i)?.let { it.optInt("n") to it.optString("text") } }
                        .filter { it.first > 0 }
                        .toMap()
                )
            }.getOrDefault(ChicagoLog())
        }
    }
}

/** Alerts for a week, in the plan's own rules. */
fun chicagoAlerts(log: ChicagoLog, week: PlanWeek): List<String> {
    val out = mutableListOf<String>()
    val runs = log.weekActivities(week.n).filter { it.isRun }
    val km = runs.sumOf { it.km }
    if (km > week.km * 1.1) out.add("You're %.1f km over this week's %.0f km target. Small jumps protect the build.".format(km - week.km, week.km))
    if (runs.size > 4) out.add("${runs.size} runs this week. Your rule is 4 at most.")
    val officeRuns = runs.filter { it.date.dayOfWeek in ChicagoPlan.NO_RUN_DAYS }
    if (officeRuns.isNotEmpty()) out.add("Run logged on an office day (Tue/Thu). Fine once in a while, but check the next day is easy.")
    val lastChecked = log.activities.values.filter { it.isRun && log.checkins.containsKey(it.id) }
        .sortedByDescending { it.start }.take(2).map { log.checkins.getValue(it.id) }
    if (lastChecked.size == 2 && lastChecked.all { it.pain > 2 })
        out.add("Pain above 2/10 on your last two runs. Repeat last week, swap a run for the bike, and get it looked at.")
    else if (lastChecked.isNotEmpty() && lastChecked[0].pain > 2)
        out.add("Pain ${lastChecked[0].pain}/10 on your last run. Keep the next one easy and see how it responds.")
    val unchecked = log.weekActivities(week.n).count { (it.isRun || it.isRide) && !log.checkins.containsKey(it.id) }
    if (unchecked > 0) out.add("$unchecked session${if (unchecked > 1) "s" else ""} this week waiting for a check-in.")
    return out
}
