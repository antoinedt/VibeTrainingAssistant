package com.vibetraining.assistant.bike.data

import android.content.Context
import com.vibetraining.assistant.bike.session.Workout
import com.vibetraining.assistant.bike.session.WorkoutStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Workouts the rider made with "Save as" from a session's detail view.
 * Kept in one small JSON file in the app's private storage.
 */
object CustomWorkouts {
    const val ID_PREFIX = "custom-"

    private val _all = MutableStateFlow<List<Workout>>(emptyList())
    val all: StateFlow<List<Workout>> = _all
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "bike_custom_workouts.json")
        _all.value = runCatching { parse(file!!.readText()) }.getOrDefault(emptyList())
    }

    fun isCustom(w: Workout) = w.id.startsWith(ID_PREFIX)

    fun newId() = ID_PREFIX + System.currentTimeMillis()

    /** Adds [w], or replaces the saved workout with the same id. */
    fun save(w: Workout) {
        val list = _all.value.filterNot { it.id == w.id } + w
        _all.value = list
        write(list)
    }

    fun delete(id: String) {
        val list = _all.value.filterNot { it.id == id }
        _all.value = list
        write(list)
    }

    private fun write(list: List<Workout>) {
        val arr = JSONArray()
        list.forEach { w ->
            arr.put(
                JSONObject().put("id", w.id).put("name", w.name).put("difficulty", w.difficulty)
                    .put("steps", JSONArray().apply {
                        w.steps.forEach { put(JSONObject().put("s", it.seconds).put("f", it.ftpFraction)) }
                    }),
            )
        }
        file?.let { f -> runCatching { f.writeText(arr.toString()) } }
    }

    private fun parse(text: String): List<Workout> {
        val arr = JSONArray(text)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val st = o.optJSONArray("steps") ?: return@mapNotNull null
            val steps = (0 until st.length()).mapNotNull { j ->
                st.optJSONObject(j)?.let { WorkoutStep(it.optInt("s", 60).coerceAtLeast(5), it.optDouble("f", 0.5)) }
            }
            if (steps.isEmpty()) null
            else Workout(o.optString("id"), o.optString("name", "My workout"), o.optInt("difficulty", 3), steps)
        }
    }

    /** A rough 1..5 rating from how long and how hard the work above 85% FTP is. */
    fun difficultyOf(steps: List<WorkoutStep>): Int {
        val load = steps.sumOf { s -> if (s.ftpFraction >= 0.85) s.seconds * (s.ftpFraction - 0.75) * 4 else 0.0 } / 60.0
        val peak = steps.maxOfOrNull { it.ftpFraction } ?: 0.5
        return when {
            peak >= 1.15 && load >= 15 -> 5
            load >= 40 || peak >= 1.15 -> 4
            load >= 18 -> 3
            load >= 5 -> 2
            else -> 1
        }
    }
}
