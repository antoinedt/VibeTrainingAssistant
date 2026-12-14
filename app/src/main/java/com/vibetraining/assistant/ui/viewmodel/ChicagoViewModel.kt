package com.vibetraining.assistant.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.CHICAGO_LOG_FILE
import com.vibetraining.assistant.data.CHICAGO_PLAN_FILE
import com.vibetraining.assistant.data.ChicagoLog
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.CheckIn
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.PlanWeek
import com.vibetraining.assistant.data.StravaNotConfigured
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Chicago 2027: the log (activities, check-ins, week notes), the plan, syncing and saving. */
class ChicagoViewModel(app: Application) : AndroidViewModel(app) {
    private val drive = DriveService(app)
    private val cacheFile = File(app.filesDir, CHICAGO_LOG_FILE)

    private val _log = MutableStateFlow(ChicagoLog.parse(runCatching { cacheFile.readText() }.getOrNull()))
    val log: StateFlow<ChicagoLog> = _log.asStateFlow()
    private val _plan = MutableStateFlow(ChicagoPlan.bundled)
    val plan: StateFlow<List<PlanWeek>> = _plan.asStateFlow()
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Saves on the phone right away, then to Drive (the copy used for analysis). */
    fun persist(newLog: ChicagoLog, doneMsg: String? = null) {
        _log.value = newLog
        val json = newLog.toJson()
        runCatching { cacheFile.writeText(json) }
        viewModelScope.launch {
            drive.writeFile(CHICAGO_LOG_FILE, json).fold(
                onSuccess = { doneMsg?.let { _events.send(UiEvent.Message(it)) } },
                onFailure = { e ->
                    _events.send(UiEvent.Failure(e, "Saved on the phone, but Drive didn't take it") { persist(_log.value, doneMsg) })
                }
            )
        }
    }

    fun loadFromDrive() {
        if (_busy.value != null) return
        viewModelScope.launch {
            _busy.value = "Reading your Chicago log from Drive…"
            val logRes = withTimeoutOrNull(45_000) { drive.readFile(CHICAGO_LOG_FILE) }
            val planRes = withTimeoutOrNull(45_000) { drive.readFile(CHICAGO_PLAN_FILE) }
            when {
                logRes == null -> _events.send(UiEvent.Message("Google Drive didn't respond. Showing what's on the phone."))
                logRes.isSuccess -> logRes.getOrNull()?.takeIf { it.isNotBlank() }?.let { text ->
                    _log.value = ChicagoLog.parse(text)
                    runCatching { cacheFile.writeText(text) }
                }
                else -> _events.send(UiEvent.Failure(logRes.exceptionOrNull(), "Couldn't read Drive") { loadFromDrive() })
            }
            ChicagoPlan.parse(planRes?.getOrNull())?.let { _plan.value = it }
            _busy.value = null
        }
    }

    /** Syncs the app's shared Strava list, then copies the Chicago-period activities into the log. */
    fun sync() {
        if (_busy.value != null) return
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                ActivityStore.sync(app) { _busy.value = it }
                val fresh = ActivityStore.activities.value.values.filter { !it.date.isBefore(ChicagoPlan.SYNC_FROM) }
                val added = fresh.count { it.id !in _log.value.activities }
                _busy.value = null
                persist(_log.value.withActivities(fresh), newActivitiesMessage(added))
            } catch (e: StravaNotConfigured) {
                _busy.value = null
                _events.send(UiEvent.Message(e.message!!))
            } catch (e: Exception) {
                _busy.value = null
                _events.send(UiEvent.Failure(e, "Sync failed") { sync() })
            }
        }
    }

    fun saveCheckIn(c: CheckIn) = persist(_log.value.withCheckIn(c), "Check-in saved.")
    fun saveNote(week: Int, text: String) = persist(_log.value.withNote(week, text), "Week note saved.")
}
