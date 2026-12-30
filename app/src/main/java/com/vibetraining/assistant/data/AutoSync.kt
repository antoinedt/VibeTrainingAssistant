package com.vibetraining.assistant.data

import android.content.Context
import com.vibetraining.assistant.road.RepasData
import com.vibetraining.assistant.road.RoadStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How the last background sync went, for the line on the Home screen. */
data class SyncStatus(val running: Boolean = false, val at: Long? = null, val error: String? = null)

/**
 * Fetches new Strava activities when the Home screen comes up, at most every [EVERY_MS]. Only once
 * Strava is connected: it never opens Strava's permission page by itself.
 */
object AutoSync {
    private const val EVERY_MS = 15 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    private var lastTry = 0L

    /** [force]: he tapped the line, so don't wait for the interval. */
    fun run(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        if (_status.value.running || (!force && now - lastTry < EVERY_MS)) return
        lastTry = now
        scope.launch {
            val p = PreferencesManager(app).preferences.first()
            if (p.stravaClientId.isBlank() || p.stravaClientSecret.isBlank() || p.stravaRefreshToken.isBlank()) return@launch
            _status.value = _status.value.copy(running = true, error = null)
            val res = runCatching { ActivityStore.sync(app) }
            // What Claude planned and what another phone logged, too. Quiet when offline.
            runCatching { ChicagoPlanSync.refresh(DriveService(app), 30_000) }
            runCatching { ChicagoLogStore.pull(app); ChicagoLogStore.tidy(app) }
            runCatching { WeightStore.syncWithDrive(app) }
            refreshRoad(app)
            _status.value = if (res.isSuccess) SyncStatus(at = System.currentTimeMillis())
            else _status.value.copy(running = false, error = "Strava sync didn't work. Tap to try again.")
        }
    }

    /** Meals and drinks first: a week isn't graded without them. */
    private suspend fun refreshRoad(app: Context) {
        runCatching { RepasData.init(app); RepasData.refresh(DriveService(app)) }
        runCatching { RoadStore.refresh(app) }
    }
}
