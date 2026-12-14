package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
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
 * A date listed in "days" replaces the bundled plan for that date. kind is run,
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
            val o = JSONObject(text ?: return null)
            val days = HashMap<LocalDate, List<PlannedItem>>()
            o.optJSONObject("days")?.let { d ->
                d.keys().forEach { k ->
                    val date = runCatching { LocalDate.parse(k) }.getOrNull() ?: return@forEach
                    val arr = d.optJSONArray(k) ?: JSONArray()
                    days[date] = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::item) }
                }
            }
            val notes = HashMap<LocalDate, String>()
            o.optJSONObject("weekNotes")?.let { n ->
                n.keys().forEach { k ->
                    runCatching { LocalDate.parse(k) }.getOrNull()?.let { notes[it] = n.optString(k) }
                }
            }
            val handled = o.optJSONArray("handled")?.let { h ->
                (0 until h.length()).mapNotNull { runCatching { LocalDate.parse(h.optString(it)) }.getOrNull() }.toSet()
            } ?: emptySet()
            ChicagoOverrides(if (version >= 0) version else o.optInt("version", 0), days, notes, handled)
        }.getOrNull()

        private fun item(o: JSONObject): PlannedItem {
            val st = o.optJSONArray("steps")
            val steps = if (st == null) emptyList() else (0 until st.length()).mapNotNull { j ->
                st.optJSONObject(j)?.let { PlanStep(it.optInt("s", 60).coerceIn(5, 7200), it.optDouble("f", 0.55).coerceIn(0.3, 2.0)) }
            }
            return PlannedItem(
                o.optString("kind", PlannedItem.RUN).lowercase(),
                o.optString("title", "Session"),
                o.optString("detail", ""),
                steps,
            )
        }
    }
}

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
        val ver = runCatching { JSONObject(text ?: "{}").optInt("_cacheVersion", -1) }.getOrDefault(-1)
        ChicagoOverrides.parse(text, ver)?.let { _state.value = it }
    }

    /** Stores a fresh copy read from Drive (raw JSON text and its file version). */
    fun update(text: String, version: Int) {
        val parsed = ChicagoOverrides.parse(text, version) ?: return
        _state.value = parsed
        file?.let { f -> runCatching { f.writeText(JSONObject(text).put("_cacheVersion", version).toString()) } }
    }

    /** The plan for [date]: Claude's override when there is one, else the bundled plan. */
    fun dayPlan(date: LocalDate, o: ChicagoOverrides = _state.value): List<PlannedItem> =
        o.days[date] ?: ChicagoPlan.dayPlan(date)

    fun isOverridden(date: LocalDate, o: ChicagoOverrides = _state.value) = o.days.containsKey(date)
}
