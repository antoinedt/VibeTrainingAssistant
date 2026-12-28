package com.vibetraining.assistant.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.ChicagoLogStore
import com.vibetraining.assistant.data.GymLink
import com.vibetraining.assistant.data.PlanSlot
import com.vibetraining.assistant.gym.data.GymRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vibetraining.assistant.road.RoadStore
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.ChicagoPlanSync
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.StravaNotConfigured
import com.vibetraining.assistant.data.WeightStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Calendar: Strava activities from the shared store, and the Chicago plan requests. */
class CalendarViewModel(app: Application) : AndroidViewModel(app) {
    private val drive = DriveService(app)

    init {
        ActivityStore.init(app)
        ChicagoPlanSync.init(app)
        WeightStore.init(app)
        ChicagoLogStore.init(app)
    }

    /** What he said about each activity: the planned session it counts for and his comment. */
    val checkins: StateFlow<Map<Long, CheckIn>> = ChicagoLogStore.log
        .map { it.checkins }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ChicagoLogStore.checkins)

    /** Activities the match dialog walks through now, oldest first; empty when it is closed. */
    private val _matching = MutableStateFlow<List<CActivity>>(emptyList())
    val matching: StateFlow<List<CActivity>> = _matching.asStateFlow()

    /** Activities and gym sessions since the plan started that still wait for a match. */
    private suspend fun pending(): List<CActivity> = withContext(Dispatchers.IO) {
        val gym = GymRepository(getApplication()).loadAllCompletedSessions()
        val log = ChicagoLogStore.log.value
        ActivityMatch.pending(
            GymLink.all(ActivityStore.activities.value.values, log, gym), log.checkins, ChicagoPlan.state.value,
        )
    }

    /** Opens the match dialog on everything waiting (or only [only]). */
    fun startMatching(only: List<CActivity>? = null) {
        viewModelScope.launch { _matching.value = only ?: pending() }
    }

    /** Leaves [a] unanswered for now; the next sync asks again. */
    fun skipMatch(a: CActivity) {
        _matching.value = _matching.value.filter { it.id != a.id }
    }

    fun closeMatching() { _matching.value = emptyList() }

    /** Saves which planned session [a] was ([slot] null: extra) and his comment, then moves to the next one. */
    fun saveMatch(a: CActivity, slot: PlanSlot?, comment: String, pain: Map<String, Int>?) {
        _matching.value = _matching.value.filter { it.id != a.id }
        viewModelScope.launch {
            val now = java.time.Instant.now().toString()
            val msg = runCatching {
                ChicagoLogStore.update(getApplication()) { ActivityMatch.answer(it, a, slot, comment, now, pain) }
            }.getOrElse { "Couldn't save: ${it.message}" }
            runCatching { RoadStore.refresh(getApplication()) }
            if (msg != null) _events.send(UiEvent.Message(msg))
        }
    }

    /** Body weight by date (kg), from the phone with a Drive copy. */
    val weights: StateFlow<Map<LocalDate, Double>> = WeightStore.weights

    fun setWeight(date: LocalDate, kg: Double?) = WeightStore.set(getApplication(), date, kg)

    val activities: StateFlow<Map<Long, CActivity>> = ActivityStore.activities
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()
    private val _planning = MutableStateFlow<String?>(null)
    val planning: StateFlow<String?> = _planning.asStateFlow()
    private val _requests = MutableStateFlow<Map<LocalDate, String>>(emptyMap())
    val requests: StateFlow<Map<LocalDate, String>> = _requests.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun sync() {
        if (_busy.value != null) return
        viewModelScope.launch {
            try {
                val added = ActivityStore.sync(getApplication()) { _busy.value = it }
                runCatching { ChicagoLogStore.pull(getApplication()); ChicagoLogStore.tidy(getApplication()) }
                _busy.value = null
                _events.send(UiEvent.Message(newActivitiesMessage(added)))
                val waiting = pending()
                if (waiting.isNotEmpty()) _matching.value = waiting
            } catch (e: StravaNotConfigured) {
                _busy.value = null
                _events.send(UiEvent.Message(e.message!!))
            } catch (e: Exception) {
                _busy.value = null
                _events.send(UiEvent.Failure(e, "Sync failed") { sync() })
            }
        }
    }

    /** Reads the plan and Claude's latest plan changes from Drive, and the requests already sent. */
    suspend fun refreshPlan(): Int {
        if (!drive.isSignedIn()) return ChicagoPlanOverrides.state.value.version
        ChicagoPlanSync.refresh(drive)
        withTimeoutOrNull(45_000) { drive.readChicagoRequests() }?.getOrNull()?.let { _requests.value = it }
        return ChicagoPlanOverrides.state.value.version
    }

    fun loadPlan() {
        viewModelScope.launch { runCatching { refreshPlan() } }
        viewModelScope.launch { runCatching { WeightStore.syncWithDrive(getApplication()) } }
        viewModelScope.launch { runCatching { ChicagoLogStore.pull(getApplication()) } }
    }

    /** Saves a plan request to Drive, then waits for Claude's answer if a trigger is set up. */
    fun submitPlan(monday: LocalDate, directives: String) {
        viewModelScope.launch {
            _planning.value = "Saving your plan request…"
            val baseline = drive.chicagoOverridesVersion()
            val res = withTimeoutOrNull(60_000) {
                drive.submitChicagoPlanRequest(monday, ChicagoPlan.weekOf(monday), directives)
            } ?: Result.failure(IllegalStateException("Drive didn't answer in time."))
            res.fold(
                onSuccess = { fired ->
                    _requests.value = _requests.value + (monday to directives.trim())
                    if (!fired) {
                        _planning.value = null
                        _events.send(UiEvent.Message("Saved to Drive. Claude will plan the week on its next check."))
                        return@fold
                    }
                    _planning.value = "Claude is planning the week of ${monday.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))}. " +
                        "The calendar updates when it's ready."
                    val deadline = System.currentTimeMillis() + 20 * 60_000L
                    while (System.currentTimeMillis() < deadline) {
                        delay(20_000)
                        if (drive.chicagoOverridesVersion() > baseline) {
                            refreshPlan()
                            _planning.value = null
                            _events.send(UiEvent.Message("The week is planned."))
                            return@fold
                        }
                    }
                    _planning.value = null
                    _events.send(UiEvent.Message("Claude is still working on it. Open the calendar again in a few minutes."))
                },
                onFailure = {
                    _planning.value = null
                    _events.send(UiEvent.Failure(it, "Couldn't save the plan request") { submitPlan(monday, directives) })
                }
            )
        }
    }
}
