package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import java.time.LocalDate

/**
 * Body weight by date, in kg. Kept on the phone (weights.json) with a copy in the
 * VibeTrainingAssistant Drive folder, like the gym files, so it survives a new phone
 * and Claude can read it. Each day keeps the time it was last changed, so the phone
 * and Drive copies merge day by day; a removed day is kept as an entry without kg.
 */
object WeightStore {
    const val FILE = "weights.json"

    @Serializable
    private data class Entry(val date: String, val kg: Double? = null, val savedAt: Long = 0)

    @Serializable
    private data class StoreFile(val version: Int = 1, val entries: List<Entry> = emptyList())

    private var entries: Map<String, Entry> = emptyMap()
    private val _weights = MutableStateFlow<Map<LocalDate, Double>>(emptyMap())
    val weights: StateFlow<Map<LocalDate, Double>> = _weights.asStateFlow()

    private var file: File? = null
    private var appContext: Context? = null
    private val mirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        appContext = context.applicationContext
        val f = File(context.filesDir, FILE)
        file = f
        entries = runCatching { parse(f.readText()) }.getOrDefault(emptyMap())
        publish()
    }

    /** Saves [kg] for [date], or removes that day's weight when [kg] is null. */
    fun set(context: Context, date: LocalDate, kg: Double?) {
        init(context)
        val key = date.toString()
        entries = entries + (key to Entry(key, kg, System.currentTimeMillis()))
        publish()
        val text = encode()
        file?.let { f -> runCatching { f.writeText(text) } }
        val ctx = appContext ?: return
        mirrorScope.launch { runCatching { syncWithDrive(ctx) } }
    }

    /**
     * Merges the Drive copy in day by day (newest change wins), then saves both copies. When
     * Drive can't be read, or its copy can't be understood, only the phone copy is saved.
     */
    suspend fun syncWithDrive(context: Context): MirrorResult {
        init(context)
        val result = DriveMirror.sync(context, FILE) { remoteText ->
            if (remoteText != null) {
                val remote = runCatching { parse(remoteText) }.getOrNull() ?: return@sync null
                entries = mergeEntries(entries, remote)
                publish()
            }
            encode()
        }
        val text = encode()
        file?.let { f -> runCatching { f.writeText(text) } }
        return result
    }

    private fun mergeEntries(mine: Map<String, Entry>, remote: Map<String, Entry>): Map<String, Entry> {
        val merged = mine.toMutableMap()
        remote.forEach { (k, r) ->
            val m = merged[k]
            if (m == null || r.savedAt > m.savedAt) merged[k] = r
        }
        return merged
    }

    private fun publish() {
        _weights.value = entries.values
            .mapNotNull { e -> e.kg?.let { kg -> runCatching { LocalDate.parse(e.date) }.getOrNull()?.let { it to kg } } }
            .toMap()
    }

    private fun parse(text: String): Map<String, Entry> =
        AppJson.compact.decodeFromString(StoreFile.serializer(), text).entries.associateBy { it.date }

    private fun encode(): String =
        AppJson.pretty.encodeToString(StoreFile.serializer(), StoreFile(entries = entries.values.sortedBy { it.date }))

    /** The newest weight up to [today], used everywhere a body weight is needed. */
    fun latest(weights: Map<LocalDate, Double> = _weights.value, today: LocalDate = LocalDate.now()): Double? =
        weights.filterKeys { !it.isAfter(today) }.maxByOrNull { it.key }?.value

    /** "78.4" from "78,4" or "78.4"; null when it isn't a plausible body weight. */
    fun parseKg(input: String): Double? =
        input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 20.0..300.0 }?.let { Math.round(it * 10) / 10.0 }
}
