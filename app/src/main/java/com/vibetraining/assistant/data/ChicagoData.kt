package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/*
 * Chicago Marathon 2027.
 *
 * Everything the Chicago section stores lives in ONE file in the training Drive
 * folder, `chicago_log.json`, so it can be read for analysis outside the app:
 *
 *   {
 *     "version": 1,
 *     "updated": "<ISO instant>",
 *     "plan_start": "2026-12-21",
 *     "activities": [ {id, name, sport, date, start, km, moving_s, elev_m, avg_hr, effort}, … ],
 *     "checkins":   [ {id, date, type, effort, pain, where:[…], note, saved_at,
 *                      pain_by_area: {calf, hip, knee} (0 to 10) | absent when not asked,
 *                      plan: {date, slot, kind, title} | absent, unplanned, comment, answered_at}, … ],
 *     "weeknotes":  [ {n, text, saved_at}, … ]
 *   }
 *
 * The plan itself (start date, race, weeks, phases and every day's sessions) is read from
 * Drive: `chicago_plan.json` or `chicago_plan_<n>.json` in the same folder, highest n wins
 * (format in docs/chicago-plan-requests.md). The newest copy read is cached on the phone.
 * The built-in plan below is only used on a phone that has never reached Drive.
 */

const val CHICAGO_LOG_FILE = "chicago_log.json"
/** Base name of the plan file in Drive: `chicago_plan.json` / `chicago_plan_<n>.json`. */
const val CHICAGO_PLAN_BASE = "chicago_plan"

data class PlanWeek(
    val n: Int,
    val start: LocalDate,
    val phase: String,
    val runs: Int,
    val km: Double,
    val longKm: Double,
    val hard: String,
    val recovery: Boolean,
    /** Sessions per weekday, from the plan file. Null: built from the week's numbers. */
    val days: Map<DayOfWeek, List<PlannedItem>>? = null,
) {
    val end: LocalDate get() = start.plusDays(6)
}

/** The whole Chicago plan: what the Drive file holds. */
data class ChicagoPlanData(
    /** Version of the Drive file it came from; -1 for the plan built into the app. */
    val version: Int,
    val start: LocalDate,
    val raceDay: LocalDate,
    val raceTitle: String,
    val raceDetail: String,
    val noRunDays: Set<DayOfWeek>,
    val weeks: List<PlanWeek>,
) {
    val fromDrive: Boolean get() = version >= 0
}

object ChicagoPlan {
    private const val CACHE = "chicago_plan_cache.json"

    /** Office days: no runs planned (built-in default; the plan file can change it). */
    private val OFFICE_DAYS = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)

    private fun builtInWeeks(start: LocalDate): List<PlanWeek> {
        fun w(n: Int, phase: String, runs: Int, km: Double, long: Double, hard: String, rec: Boolean = false) =
            PlanWeek(n, start.plusWeeks((n - 1).toLong()), phase, runs, km, long, hard, rec)
        return listOf(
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
    }

    /** Fallback for a phone that has never read the plan from Drive (Drive's plan as of Dec 15, 2026). */
    val builtIn: ChicagoPlanData = LocalDate.of(2026, 12, 21).let { s ->
        ChicagoPlanData(
            version = -1, start = s, raceDay = LocalDate.of(2027, 10, 10),
            raceTitle = "Chicago Marathon", raceDetail = "42.2 km",
            noRunDays = OFFICE_DAYS, weeks = builtInWeeks(s),
        )
    }

    private val _state = MutableStateFlow(builtIn)
    /** The plan in use: newest read from Drive, else the phone's cached copy, else [builtIn]. */
    val state: StateFlow<ChicagoPlanData> = _state
    private var cacheFile: File? = null

    val START: LocalDate get() = _state.value.start
    val RACE_DAY: LocalDate get() = _state.value.raceDay
    val NO_RUN_DAYS: Set<DayOfWeek> get() = _state.value.noRunDays

    /** Loads the phone's cached copy of the Drive plan, once. */
    fun init(context: Context) {
        if (cacheFile != null) return
        val f = File(context.filesDir, CACHE)
        cacheFile = f
        val text = runCatching { f.readText() }.getOrNull() ?: return
        parse(text, cacheVersionOf(text))?.let { _state.value = it }
    }

    /** Stores a fresh copy read from Drive (raw JSON text and its file version). False when it doesn't parse. */
    fun update(text: String, version: Int): Boolean {
        val parsed = parse(text, version) ?: return false
        _state.value = parsed
        cacheFile?.let { f -> runCatching { f.writeText(withCacheVersion(text, version)) } }
        return true
    }

    fun weekOf(date: LocalDate, plan: ChicagoPlanData = _state.value): Int =
        Math.floorDiv(ChronoUnit.DAYS.between(plan.start, date), 7L).toInt() + 1

    fun daysToRace(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, RACE_DAY).coerceAtLeast(0)

    /**
     * What the plan has for one day. A week with "days" in the plan file gives them as is.
     * Otherwise the day follows the typical week: Mon easy, Tue indoor bike (when the hard
     * session is a bike one), Wed easy or the run workout, Thu rest, Fri long run, Sat easy
     * bike, Sun easy. A 3-run week drops Monday's run. Empty outside the plan.
     */
    fun dayPlan(date: LocalDate, plan: ChicagoPlanData = _state.value): List<PlannedItem> {
        if (date == plan.raceDay) return listOf(PlannedItem(PlannedItem.RACE, plan.raceTitle, plan.raceDetail))
        val week = plan.weeks.firstOrNull { !date.isBefore(it.start) && !date.isAfter(it.end) } ?: return emptyList()
        week.days?.let { return it[date.dayOfWeek].orEmpty() }
        return typicalDay(week, date.dayOfWeek)
    }

    private fun typicalDay(week: PlanWeek, day: DayOfWeek): List<PlannedItem> {
        val bikeHard = week.hard.startsWith("Bike", ignoreCase = true)
        val runWorkout = week.hard.startsWith("Run", ignoreCase = true)
        val easyCount = (week.runs - 1).coerceAtLeast(1)
        val easyKm = ((week.km - week.longKm) / easyCount).coerceAtLeast(0.0)
        fun kmText(v: Double) = if (v <= 0) "" else "about ${Math.round(v)} km"
        val easy = PlannedItem(PlannedItem.RUN, "Easy run", kmText(easyKm))
        val rec = if (week.recovery) " (lighter week)" else ""
        return when (day) {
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
        }
    }

    private fun weekday(key: String): DayOfWeek? = when (key.trim().lowercase().take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> null
    }

    /** Parses the Drive plan file; null when malformed or without weeks (the current plan stays). */
    fun parse(text: String?, version: Int = -1): ChicagoPlanData? = runCatching {
        if (text.isNullOrBlank()) return null
        val f = AppJson.compact.decodeFromString(PlanFile.serializer(), text)
        val start = LocalDate.parse(f.start)
        val weeks = f.weeks.map { o ->
            PlanWeek(
                n = o.n,
                start = o.start.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
                    ?: start.plusWeeks((o.n - 1).toLong()),
                phase = o.phase,
                runs = o.runs,
                km = o.km,
                longKm = o.longKm,
                hard = o.hard ?: o.quality.orEmpty(),
                recovery = o.recovery,
                days = o.days?.mapNotNull { (k, v) -> weekday(k)?.let { it to v.map(PlanItemFile::toItem) } }?.toMap(),
            )
        }.sortedBy { it.start }
        if (weeks.isEmpty()) return null
        ChicagoPlanData(
            version = if (version >= 0) version else f.version,
            start = start,
            raceDay = f.race?.date?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: builtIn.raceDay,
            raceTitle = f.race?.title?.takeIf { it.isNotBlank() } ?: builtIn.raceTitle,
            raceDetail = f.race?.detail ?: builtIn.raceDetail,
            noRunDays = f.noRunDays?.mapNotNull(::weekday)?.toSet() ?: OFFICE_DAYS,
            weeks = weeks,
        )
    }.getOrNull()

    @Serializable
    private data class RaceFile(val date: String = "", val title: String = "", val detail: String? = null)

    @Serializable
    private data class PlanWeekFile(
        val n: Int,
        val start: String = "",
        val phase: String = "",
        val runs: Int = 4,
        val km: Double = 0.0,
        @SerialName("long_km") val longKm: Double = 0.0,
        val hard: String? = null,
        val quality: String? = null,
        val recovery: Boolean = false,
        val days: Map<String, List<PlanItemFile>>? = null,
    )

    @Serializable
    private data class PlanFile(
        val version: Int = 0,
        val start: String,
        val race: RaceFile? = null,
        val noRunDays: List<String>? = null,
        val weeks: List<PlanWeekFile> = emptyList(),
    )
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
    /** When it started, local time; null when the file doesn't say. */
    val startTime: LocalDateTime? get() = runCatching { LocalDateTime.parse(start.take(19)) }.getOrNull()

    internal fun startGapMinutes(o: CActivity): Long? {
        val a = startTime ?: return null
        val b = o.startTime ?: return null
        return abs(ChronoUnit.MINUTES.between(a, b))
    }

    /** Two records of one ride: started within a few minutes of each other and about as long. */
    fun sameRideAs(o: CActivity): Boolean {
        val gap = startGapMinutes(o) ?: return false
        return gap <= 5 && abs(movingSec - o.movingSec) <= maxOf(300, movingSec / 4)
    }

    val paceSec: Int? get() = if (isRun && km > 0.2) (movingSec / km).toInt() else null

    internal fun toFile() = CActivityFile(
        id = id, name = name, sport = sport, date = date.toString(), start = start,
        km = Math.round(km * 100) / 100.0, movingS = movingSec, elevM = Math.round(elevM).toInt(),
        avgHr = avgHr?.let { Math.round(it).toInt() }, effort = effort
    )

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

        internal fun fromFile(f: CActivityFile) = CActivity(
            id = f.id, name = f.name, sport = f.sport, date = LocalDate.parse(f.date), start = f.start,
            km = f.km, movingSec = f.movingS, elevM = f.elevM.toDouble(),
            avgHr = f.avgHr?.toDouble(), effort = f.effort
        )
    }
}

/** How an activity is written in chicago_log.json and strava_activities.json. */
@Serializable
internal data class CActivityFile(
    val id: Long,
    val name: String = "",
    val sport: String = "",
    val date: String,
    val start: String = "",
    val km: Double = 0.0,
    @SerialName("moving_s") val movingS: Int = 0,
    @SerialName("elev_m") val elevM: Int = 0,
    @SerialName("avg_hr") val avgHr: Int? = null,
    val effort: Int? = null,
)

/** The planned session an activity counts for: the day it was planned and its place in that day's list. */
@Serializable
data class PlanMatch(
    val date: String,
    val slot: Int = 0,
    val kind: String = "",
    val title: String = "",
) {
    val localDate: LocalDate? get() = runCatching { LocalDate.parse(date) }.getOrNull()
}

/**
 * What was said about one activity (id = the activity's id). [plan] is the planned session it
 * counts for, [unplanned] marks one he said was extra; neither set means not answered yet.
 * [comment] is his own words; [note] is the app's summary (bike rides). [painByArea] is his 0 to 10
 * score per [PainArea], null when he wasn't asked or didn't say; [pain] is then the highest of them
 * and [where] the areas above 0. (Rides saved by older builds have pain 0 without having asked.)
 */
@Serializable
data class CheckIn(
    val id: Long,
    val date: String = "",
    val type: String = "",
    val effort: Int? = null,
    val pain: Int? = null,
    val where: List<String> = emptyList(),
    @SerialName("pain_by_area") val painByArea: Map<String, Int>? = null,
    val note: String = "",
    @SerialName("saved_at") val savedAt: String = "",
    val plan: PlanMatch? = null,
    val unplanned: Boolean = false,
    val comment: String = "",
    @SerialName("answered_at") val answeredAt: String = "",
) {
    /** True once he said which planned session it was, or that it was extra. */
    val answered: Boolean get() = plan != null || unplanned

    /** With his scores put in; null leaves what was there. */
    fun withPain(scores: Map<String, Int>?): CheckIn = if (scores.isNullOrEmpty()) this else copy(
        pain = scores.values.max(),
        where = PainArea.entries.map { it.key }.filter { (scores[it] ?: 0) > 0 },
        painByArea = scores,
    )
}

/** One session he scored for pain. */
data class PainScore(val date: LocalDate, val name: String, val scores: Map<String, Int>)

/** The sessions of the last 12 weeks he scored, oldest first, at most [max]. */
fun painHistory(checkins: Map<Long, CheckIn>, acts: Map<Long, CActivity>, today: LocalDate, max: Int = 30): List<PainScore> =
    checkins.values.mapNotNull { c ->
        val scores = c.painByArea ?: return@mapNotNull null
        val a = acts[c.id]
        val date = a?.date ?: runCatching { LocalDate.parse(c.date.take(10)) }.getOrNull() ?: return@mapNotNull null
        (a?.start ?: c.date) to PainScore(date, a?.name.orEmpty().ifBlank { a?.sport ?: "Session" }, scores)
    }.filter { !it.second.date.isBefore(today.minusWeeks(12)) }.sortedBy { it.first }.takeLast(max).map { it.second }

/** The three spots worth watching, scored 0 to 10 after a session. */
enum class PainArea(val key: String, val label: String) {
    CALF("calf", "Calf"), HIP("hip", "Hip"), KNEE("knee", "Knee");

    companion object {
        /** Up to this it is fine to carry on as planned. */
        const val OK_UP_TO = 2
    }
}

@Serializable
private data class WeekNoteFile(val n: Int = 0, val text: String = "")

@Serializable
private data class ChicagoLogFile(
    val version: Int = 1,
    val updated: String = "",
    @SerialName("plan_start") val planStart: String = "",
    val activities: List<CActivityFile> = emptyList(),
    val checkins: List<CheckIn> = emptyList(),
    val weeknotes: List<WeekNoteFile> = emptyList(),
)

data class ChicagoLog(
    val activities: Map<Long, CActivity> = emptyMap(),
    val checkins: Map<Long, CheckIn> = emptyMap(),
    val notes: Map<Int, String> = emptyMap()
) {
    fun toJson(): String = AppJson.pretty.encodeToString(
        ChicagoLogFile.serializer(),
        ChicagoLogFile(
            updated = Instant.now().toString(),
            planStart = ChicagoPlan.START.toString(),
            activities = activities.values.sortedBy { it.start }.map { it.toFile() },
            checkins = checkins.values.sortedBy { it.date },
            weeknotes = notes.toSortedMap().map { (n, t) -> WeekNoteFile(n, t) },
        )
    )

    fun withActivities(fresh: List<CActivity>): ChicagoLog =
        copy(activities = activities + fresh.associateBy { it.id })

    /**
     * Moves everything said about [from] to activity [to], the same session under its other id,
     * and drops [from]. When both were answered, the answer given for [to] stays.
     */
    fun rekeyed(from: Long, to: Long): ChicagoLog {
        if (from == to) return this
        val a = checkins[from]
        val b = checkins[to]
        val c = when {
            a == null -> b
            b == null -> a.copy(id = to)
            else -> {
                val said = if (b.answered || !a.answered) b else a
                b.copy(
                    type = b.type.ifBlank { a.type }, effort = b.effort ?: a.effort, note = b.note.ifBlank { a.note },
                    pain = if (b.painByArea != null) b.pain else a.pain ?: b.pain,
                    where = if (b.painByArea != null) b.where else a.where,
                    painByArea = b.painByArea ?: a.painByArea,
                    plan = said.plan, unplanned = said.unplanned,
                    comment = b.comment.ifBlank { a.comment },
                    answeredAt = maxOf(a.answeredAt, b.answeredAt), savedAt = maxOf(a.savedAt, b.savedAt),
                )
            }
        }
        return copy(activities = activities - from, checkins = (checkins - from).let { if (c != null) it + (to to c) else it })
    }

    /**
     * An indoor ride logged without Strava can reach Strava later through Garmin. Once the Strava
     * copy is here, the app's own copy is dropped and what was said about it moves over.
     */
    fun withoutDoubles(): ChicagoLog {
        val own = activities.values.filter { it.id < 0 && it.isRide }
        if (own.isEmpty()) return this
        var log = this
        val used = mutableSetOf<Long>()
        own.sortedBy { it.start }.forEach { mine ->
            val twin = activities.values.filter { it.id > 0 && it.isRide && it.id !in used && mine.sameRideAs(it) }
                .minByOrNull { mine.startGapMinutes(it) ?: Long.MAX_VALUE } ?: return@forEach
            used += twin.id
            log = log.rekeyed(mine.id, twin.id)
        }
        return log
    }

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
            return parseOrNull(text) ?: ChicagoLog()
        }

        /** The log in [text], or null when it can't be read (so it isn't mistaken for an empty log). */
        fun parseOrNull(text: String): ChicagoLog? = runCatching {
            val f = AppJson.compact.decodeFromString(ChicagoLogFile.serializer(), text)
            ChicagoLog(
                activities = f.activities.mapNotNull { runCatching { CActivity.fromFile(it) }.getOrNull() }
                    .associateBy { it.id },
                checkins = f.checkins.associateBy { it.id },
                notes = f.weeknotes.filter { it.n > 0 }.associate { it.n to it.text },
            )
        }.getOrNull()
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
    if (lastChecked.size == 2 && lastChecked.all { (it.pain ?: 0) > 2 })
        out.add("Pain above 2/10 on your last two runs. Repeat last week, swap a run for the bike, and get it looked at.")
    else if (lastChecked.isNotEmpty() && (lastChecked[0].pain ?: 0) > 2)
        out.add("Pain ${lastChecked[0].pain}/10 on your last run. Keep the next one easy and see how it responds.")
    val unchecked = log.weekActivities(week.n).count { (it.isRun || it.isRide) && !log.checkins.containsKey(it.id) }
    if (unchecked > 0) out.add("$unchecked session${if (unchecked > 1) "s" else ""} this week waiting for a check-in.")
    return out
}
