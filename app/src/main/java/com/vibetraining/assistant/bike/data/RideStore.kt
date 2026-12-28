package com.vibetraining.assistant.bike.data

import android.content.Context
import com.vibetraining.assistant.bike.session.RideSnapshot
import com.vibetraining.assistant.data.AppJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Indoor rides that still need something: one being ridden, one the app was closed on, one that
 * was never saved, or one Strava hasn't got yet. One file per ride on the phone, removed when
 * the ride is dealt with.
 */
object RideStore {
    /** Newest first. */
    private val _rides = MutableStateFlow<List<RideSnapshot>>(emptyList())
    val rides: StateFlow<List<RideSnapshot>> = _rides.asStateFlow()

    private var dir: File? = null
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Removed rides, so a save that was already on its way doesn't bring one back. */
    private val removed = mutableSetOf<Long>()

    @Synchronized
    fun init(context: Context) {
        if (dir != null) return
        val d = File(context.applicationContext.filesDir, "bike_rides")
        dir = d
        scope.launch {
            mutex.withLock {
                val onPhone = d.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
                    runCatching { decode(f.readText()) }.getOrNull()
                }
                publish(onPhone.filter { r -> r.startMillis !in removed && _rides.value.none { it.startMillis == r.startMillis } } + _rides.value)
            }
        }
    }

    suspend fun save(ride: RideSnapshot) = withContext(Dispatchers.IO) {
        mutex.withLock { if (ride.startMillis !in removed) write(ride) }
    }

    /** Changes what is known about a stored ride, such as that Strava has it. */
    suspend fun update(startMillis: Long, change: (RideSnapshot) -> RideSnapshot) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _rides.value.firstOrNull { it.startMillis == startMillis }?.let { write(change(it)) }
        }
    }

    fun remove(startMillis: Long) {
        scope.launch {
            mutex.withLock {
                removed += startMillis
                file(startMillis)?.delete()
                publish(_rides.value.filter { it.startMillis != startMillis })
            }
        }
    }

    /** Written next to the old copy first, so closing the app half way can't damage it. */
    private fun write(ride: RideSnapshot) {
        val f = file(ride.startMillis) ?: return
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        runCatching {
            tmp.writeText(AppJson.compact.encodeToString(RideSnapshot.serializer(), ride))
            tmp.renameTo(f)
        }
        publish(_rides.value.filter { it.startMillis != ride.startMillis } + ride)
    }

    private fun publish(all: List<RideSnapshot>) { _rides.value = all.sortedByDescending { it.startMillis } }

    private fun file(startMillis: Long): File? = dir?.let { File(it, "$startMillis.json") }

    internal fun decode(text: String): RideSnapshot = AppJson.compact.decodeFromString(RideSnapshot.serializer(), text)
}
