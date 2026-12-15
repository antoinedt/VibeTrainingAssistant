package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.LocalDate

/** Base name of the versioned overrides Claude writes after a Plan request. */
const val CHICAGO_OVERRIDES_BASE = "chicago_plan_overrides"
/** One request per planned week: `chicago_plan_request_<monday>.json`. */
const val CHICAGO_REQUEST_PREFIX = "chicago_plan_request_"

/** One block of a planned bike session: [seconds] at [ftp] × FTP. */
data class PlanStep(val seconds: Int, val ftp: Double)

/**
 * Day-by-day changes to the Chicago plan, written by Claude after the athlete
 * presses Plan in the Calendar. Lives in Drive as `chicago_plan_overrides.json`
 * or `chicago_plan_overrides_<n>.json` (highest n wins), so a new version is a
 * new file and nothing is overwritten. Format:
 *
 * {
 *   "version": 3, "updatedAt": "2026-12-14T20:00:00Z",
 *   "handled": ["2026-12-14"],                 // request weeks (Mondays) already planned
 *   "weekNotes": {"2026-12-14": "Why the week looks like this"},
 *   "days": {
 *     "2026-12-15": [{"kind": "bike", "title": "Indoor bike", "detail": "5 x 3 min hard",
 *                     "steps": [{"s": 600, "f": 0.55}, {"s": 180, "f": 1.1}]}],
 *     "2026-12-17": []                         // present and empty = rest day
 *   }
 * }
 *
 * A date listed in "days" replaces the plan file (chicago_plan*.json) for that date. kind is run,
 * bike, gym or race. steps are optional; with them a bike item becomes playable in
 * the indoor bike section. kind "gym" is a weights session (shown in the gym colour).
 */
data class ChicagoOverrides(
    val version: Int = -1,
    val days: Map<LocalDate, List<PlannedItem>> = emptyMap(),
    val weekNotes: Map<LocalDate, String> = emptyMap(),
    val handled: Set<LocalDate> = emptySet(),
) {
    companion object {
        fun parse(text: String?, version: Int = -1): ChicagoOverrides? = runCatching {
            val f = AppJson.compact.decodeFromString(OverridesFile.serializer(), text ?: return null)
            fun date(k: String) = runCatching { LocalDate.parse(k) }.getOrNull()
            ChicagoOverrides(
                version = if (version >= 0) version else f.version,
                days = f.days.mapNotNull { (k, v) -> date(k)?.let { it to v.map(PlanItemFile::toItem) } }.toMap(),
                weekNotes = f.weekNotes.mapNotNull { (k, v) -> date(k)?.let { it to v } }.toMap(),
                handled = f.handled.mapNotNull(::date).toSet(),
            )
        }.getOrNull()
    }
}

@Serializable
internal data class StepFile(val s: Int = 60, val f: Double = 0.55)

/** One planned item as the plan and overrides files write it. */
@Serializable
internal data class PlanItemFile(
    val kind: String = PlannedItem.RUN,
    val title: String = "Session",
    val detail: String = "",
    val steps: List<StepFile> = emptyList(),
) {
    fun toItem() = PlannedItem(
        kind.lowercase(), title, detail,
        steps.map { PlanStep(it.s.coerceIn(5, 7200), it.f.coerceIn(0.3, 2.0)) },
    )
}

@Serializable
private data class OverridesFile(
    val version: Int = 0,
    val days: Map<String, List<PlanItemFile>> = emptyMap(),
    val weekNotes: Map<String, String> = emptyMap(),
    val handled: List<String> = emptyList(),
)

/** A phone cache file: the file as read from Drive, plus the Drive version it came from. */
internal fun withCacheVersion(text: String, version: Int): String = runCatching {
    val obj = AppJson.compact.parseToJsonElement(text).jsonObject
    JsonObject(obj + ("_cacheVersion" to JsonPrimitive(version))).toString()
}.getOrDefault(text)

internal fun cacheVersionOf(text: String?): Int = runCatching {
    AppJson.compact.decodeFromString(CacheMark.serializer(), text ?: "{}").cacheVersion
}.getOrDefault(-1)

@Serializable
private data class CacheMark(@SerialName("_cacheVersion") val cacheVersion: Int = -1)

/** The current overrides, cached on the phone so the Calendar and bike section work offline. */
object ChicagoPlanOverrides {
    private const val CACHE = "chicago_plan_overrides_cache.json"
    private val _state = MutableStateFlow(ChicagoOverrides())
    val state: StateFlow<ChicagoOverrides> = _state
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, CACHE)
        val f = file!!
        val text = runCatching { f.readText() }.getOrNull()
        val ver = cacheVersionOf(text)
        ChicagoOverrides.parse(text, ver)?.let { _state.value = it }
    }

    /** Stores a fresh copy read from Drive (raw JSON text and its file version). */
    fun update(text: String, version: Int) {
        val parsed = ChicagoOverrides.parse(text, version) ?: return
        _state.value = parsed
        file?.let { f -> runCatching { f.writeText(withCacheVersion(text, version)) } }
    }

    /** The plan for [date]: Claude's override when there is one, else the plan file's day. */
    fun dayPlan(
        date: LocalDate,
        o: ChicagoOverrides = _state.value,
        plan: ChicagoPlanData = ChicagoPlan.state.value,
    ): List<PlannedItem> = o.days[date] ?: ChicagoPlan.dayPlan(date, plan)

    fun isOverridden(date: LocalDate, o: ChicagoOverrides = _state.value) = o.days.containsKey(date)
}
