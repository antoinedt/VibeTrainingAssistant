package com.vibetraining.assistant.road

import android.content.Context
import com.vibetraining.assistant.data.DriveService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.LocalDate

/** One day from the Repas app: the dinner (recipe name and its labels) and the drinks count, each if logged. */
data class MealDay(
    val dinner: String? = null,
    val labels: List<String> = emptyList(),
    val drinks: Int? = null,
)

/**
 * What Antoine ate and drank, from the Repas app's Drive copy (repas-donnees.json, format "repas").
 * Vibe has full Drive access, so it reads that file directly; the last copy read is kept on the
 * phone for when Drive can't be reached.
 */
object RepasData {
    private const val CACHE = "repas_cache.json"

    private val _days = MutableStateFlow<Map<LocalDate, MealDay>>(emptyMap())
    val days: StateFlow<Map<LocalDate, MealDay>> = _days
    private var cacheFile: File? = null

    fun init(context: Context) {
        if (cacheFile != null) return
        val f = File(context.filesDir, CACHE)
        cacheFile = f
        runCatching { parse(f.readText()) }.getOrNull()?.let { _days.value = it }
    }

    suspend fun refresh(drive: DriveService, timeoutMs: Long = 30_000) {
        if (!drive.isSignedIn()) return
        val text = withTimeoutOrNull(timeoutMs) { drive.readRepas() }?.getOrNull() ?: return
        val parsed = runCatching { parse(text) }.getOrNull() ?: return
        _days.value = parsed
        cacheFile?.let { f -> runCatching { f.writeText(text) } }
    }

    fun parse(text: String): Map<LocalDate, MealDay> {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root.str("format") == "repas")
        val labels = HashMap<String, List<String>>()
        root.arr("recipes").forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val name = o.str("name")?.trim() ?: return@forEach
            labels[name] = (o["labels"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        }
        val out = HashMap<LocalDate, MealDay>()
        root.arr("dinners").forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val d = o.str("date")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return@forEach
            val name = o.str("recipe")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            out[d] = (out[d] ?: MealDay()).copy(dinner = name, labels = labels[name].orEmpty())
        }
        root.arr("drinks").forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val d = o.str("date")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return@forEach
            val c = (o["count"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 } ?: return@forEach
            out[d] = (out[d] ?: MealDay()).copy(drinks = c)
        }
        return out
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray) ?: emptyList()
}
