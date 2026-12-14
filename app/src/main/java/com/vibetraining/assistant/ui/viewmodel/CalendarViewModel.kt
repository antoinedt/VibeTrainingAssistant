package com.vibetraining.assistant.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.CActivity
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.StravaNotConfigured
import com.vibetraining.assistant.data.WeightStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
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
        ChicagoPlanOverrides.init(app)
        WeightStore.init(app)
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
                _busy.value = null
                _events.send(UiEvent.Message(newActivitiesMessage(added)))
            } catch (e: StravaNotConfigured) {
                _busy.value = null
                _events.send(UiEvent.Message(e.message!!))
            } catch (e: Exception) {
                _busy.value = null
                _events.send(UiEvent.Failure(e, "Sync failed") { sync() })
            }
        }
    }

    /** Reads Claude's latest plan changes and the requests already sent. */
    suspend fun refreshPlan(): Int {
        if (!drive.isSignedIn()) return ChicagoPlanOverrides.state.value.version
        withTimeoutOrNull(45_000) { drive.readChicagoOverrides() }?.getOrNull()?.let { (v, text) ->
            if (v != ChicagoPlanOverrides.state.value.version) ChicagoPlanOverrides.update(text, v)
        }
        withTimeoutOrNull(45_000) { drive.readChicagoRequests() }?.getOrNull()?.let { _requests.value = it }
        return ChicagoPlanOverrides.state.value.version
    }

    fun loadPlan() {
        viewModelScope.launch { runCatching { refreshPlan() } }
        viewModelScope.launch { runCatching { WeightStore.syncWithDrive(getApplication()) } }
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
