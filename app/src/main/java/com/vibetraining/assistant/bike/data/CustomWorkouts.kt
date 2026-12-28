package com.vibetraining.assistant.bike.data

import android.content.Context
import com.vibetraining.assistant.bike.session.Workout
import com.vibetraining.assistant.bike.session.WorkoutStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.vibetraining.assistant.data.AppJson
import com.vibetraining.assistant.data.DriveMirror
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Workouts the rider made with "Save as" from a session's detail view.
 * Kept in one small JSON file on the phone, with a copy in the VibeTrainingAssistant
 * Drive folder (same name) so they survive a new phone.
 */
object CustomWorkouts {
    const val ID_PREFIX = "custom-"
    const val FILE = "bike_custom_workouts.json"

    @Serializable private data class StepFile(val s: Int = 60, val f: Double = 0.5)
    @Serializable private data class WorkoutFile(
        val id: String = "",
        val name: String = "My workout",
        val difficulty: Int = 3,
        val steps: List<StepFile> = emptyList(),
    )
    /** Deleted ids are kept so a delete on one phone isn't undone by the Drive copy. */
    @Serializable private data class StoreFile(
        val workouts: List<WorkoutFile> = emptyList(),
        val deleted: List<String> = emptyList(),
    )
    private var deleted: Set<String> = emptySet()

    private val _all = MutableStateFlow<List<Workout>>(emptyList())
    val all: StateFlow<List<Workout>> = _all
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        appContext = context.applicationContext
        file = File(context.filesDir, FILE)
        runCatching { parse(file!!.readText()) }.getOrNull()?.let { (list, del) ->
            _all.value = list; deleted = del
        }
    }

    /**
     * Merges the Drive copy in (new workouts from there are added), then saves both copies. When
     * Drive can't be read, or its copy can't be understood, only the phone copy is saved.
     */
    suspend fun syncWithDrive(context: Context) {
        init(context)
        DriveMirror.sync(context, FILE) { remoteText ->
            if (remoteText != null) {
                val remote = runCatching { parse(remoteText) }.getOrNull() ?: return@sync null
                deleted = deleted + remote.second
                val mine = _all.value.associateBy { it.id }
                _all.value = (remote.first.filter { it.id !in mine } + _all.value).filter { it.id !in deleted }
            }
            encode(_all.value)
        }
        val text = encode(_all.value)
        file?.let { f -> runCatching { f.writeText(text) } }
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
        deleted = deleted + id
        _all.value = list
        write(list)
    }

    private val mirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null

    private fun encode(list: List<Workout>): String = AppJson.pretty.encodeToString(
        StoreFile.serializer(),
        StoreFile(
            workouts = list.map { w -> WorkoutFile(w.id, w.name, w.difficulty, w.steps.map { StepFile(it.seconds, it.ftpFraction) }) },
            deleted = deleted.sorted(),
        )
    )

    private fun write(list: List<Workout>) {
        val text = encode(list)
        file?.let { f -> runCatching { f.writeText(text) } }
        // Merged with the Drive copy first, so this phone never writes over workouts it hasn't seen.
        appContext?.let { ctx -> mirrorScope.launch { runCatching { syncWithDrive(ctx) } } }
    }

    /** Reads the file; the first versions were a bare list of workouts. */
    private fun parse(text: String): Pair<List<Workout>, Set<String>> {
        val trimmed = text.trimStart()
        val store = if (trimmed.startsWith("[")) {
            StoreFile(workouts = AppJson.compact.decodeFromString(ListSerializer(WorkoutFile.serializer()), trimmed))
        } else AppJson.compact.decodeFromString(StoreFile.serializer(), trimmed)
        val list = store.workouts.mapNotNull { o ->
            val steps = o.steps.map { WorkoutStep(it.s.coerceAtLeast(5), it.f) }
            if (steps.isEmpty()) null else Workout(o.id, o.name, o.difficulty, steps)
        }
        return list to store.deleted.toSet()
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
