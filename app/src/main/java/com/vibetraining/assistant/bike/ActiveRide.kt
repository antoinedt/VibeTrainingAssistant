package com.vibetraining.assistant.bike

import com.vibetraining.assistant.bike.data.RideStore
import com.vibetraining.assistant.bike.session.IndoorRideEngine
import com.vibetraining.assistant.bike.session.RideStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The ride going on now. It belongs to the app, not to a screen, so it carries on when the
 * screen is rebuilt, and it is written to the phone every few seconds so closing the app
 * loses next to nothing.
 */
object ActiveRide {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _engine = MutableStateFlow<IndoorRideEngine?>(null)
    val engine: StateFlow<IndoorRideEngine?> = _engine.asStateFlow()
    private var saver: Job? = null

    fun begin(engine: IndoorRideEngine) {
        end()
        _engine.value = engine
        if (engine.state.value.status == RideStatus.Finished) return // only its summary is left
        engine.start(scope)
        saver = scope.launch {
            // At once on pause, resume and finish, and every few seconds in between.
            launch {
                engine.state.map { it.status }.distinctUntilChanged().collect {
                    store(engine)
                    if (it == RideStatus.Finished) saver?.cancel()
                }
            }
            while (true) {
                delay(SAVE_EVERY_MS)
                if (engine.state.value.status == RideStatus.Running) store(engine)
            }
        }
    }

    /** The app is leaving the screen: save now, Android may close it any time. */
    fun saveNow() {
        val e = _engine.value ?: return
        val status = e.state.value.status
        if (status == RideStatus.Running || status == RideStatus.Paused) scope.launch { store(e) }
    }

    /** Leaves the ride. What is stored of it stays until it is removed from [RideStore]. */
    fun end() {
        saver?.cancel()
        saver = null
        _engine.value?.discard()
        _engine.value = null
    }

    private suspend fun store(e: IndoorRideEngine) {
        val snap = e.snapshot()
        if (snap.elapsedMs >= WORTH_KEEPING_MS || snap.finished) RideStore.save(snap)
    }

    private const val SAVE_EVERY_MS = 10_000L
    /** A ride this short was a try, not a ride. */
    private const val WORTH_KEEPING_MS = 30_000L
}
