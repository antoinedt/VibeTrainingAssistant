package com.vibetraining.assistant.gym.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibetraining.assistant.gym.data.AppSettings
import com.vibetraining.assistant.gym.data.CompletedExerciseLog
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.CompletedSetLog
import com.vibetraining.assistant.gym.data.Equipment
import com.vibetraining.assistant.gym.data.Exercise
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.GymRepository
import com.vibetraining.assistant.gym.data.SaveFolderInfo
import com.vibetraining.assistant.gym.data.SessionExerciseConfig
import com.vibetraining.assistant.gym.data.SessionSaveResult
import com.vibetraining.assistant.gym.data.SessionTemplate
import com.vibetraining.assistant.gym.data.WeightUnit
import com.vibetraining.assistant.gym.data.WorkoutAudioFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class WorkoutPhase {
    EXERCISE,
    REST_BETWEEN_SETS,
    PAUSE_BETWEEN_EXERCISES,
    SUMMARY
}

data class ActiveWorkoutState(
    val template: SessionTemplate,
    val startedAtIso: String,
    val phase: WorkoutPhase = WorkoutPhase.EXERCISE,
    val currentExerciseIndex: Int = 0,
    val currentSetNumber: Int = 1, // 1-based
    val elapsedSeconds: Int = 0,
    val isWorkoutPaused: Boolean = false,
    // Live inputs for current set
    val currentReps: Int = 10,
    val currentWeightInput: String = "",
    // Timed exercise countdown
    val exerciseTimerRemaining: Int = 0,
    val exerciseTimerTotal: Int = 0,
    val isExerciseTimerRunning: Boolean = false,
    // Rest / Pause countdown
    val pauseRemainingSeconds: Int = 0,
    val pauseTotalSeconds: Int = 0,
    val isPauseTimerRunning: Boolean = false,
    // Recorded sets per exercise index
    val completedSetsByExercise: Map<Int, List<CompletedSetLog>> = emptyMap(),
    // Summary & save state
    val finishedSession: CompletedSession? = null,
    val saveResult: SessionSaveResult? = null
) {
    val currentConfig: SessionExerciseConfig?
        get() = template.exercises.getOrNull(currentExerciseIndex)

    val currentExercise: Exercise?
        get() = currentConfig?.let { ExerciseCatalog.findById(it.exerciseId) }

    val nextConfig: SessionExerciseConfig?
        get() = template.exercises.getOrNull(currentExerciseIndex + 1)

    val nextExercise: Exercise?
        get() = nextConfig?.let { ExerciseCatalog.findById(it.exerciseId) }

    val totalSetsInSession: Int
        get() = template.exercises.sumOf { it.sets.coerceAtLeast(1) }

    val completedSetsCount: Int
        get() = completedSetsByExercise.values.sumOf { it.size }
}

class GymViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GymRepository(application.applicationContext)
    private val audioFeedback = WorkoutAudioFeedback(application.applicationContext)

    private val _templates = MutableStateFlow<List<SessionTemplate>>(emptyList())
    val templates: StateFlow<List<SessionTemplate>> = _templates.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _completedSessions = MutableStateFlow<List<CompletedSession>>(emptyList())
    val completedSessions: StateFlow<List<CompletedSession>> = _completedSessions.asStateFlow()

    private val _saveFolder = MutableStateFlow<SaveFolderInfo?>(null)
    val saveFolder: StateFlow<SaveFolderInfo?> = _saveFolder.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _displayedMonth = MutableStateFlow(YearMonth.now())
    val displayedMonth: StateFlow<YearMonth> = _displayedMonth.asStateFlow()

    private val _activeWorkout = MutableStateFlow<ActiveWorkoutState?>(null)
    val activeWorkout: StateFlow<ActiveWorkoutState?> = _activeWorkout.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var timerJob: Job? = null

    init {
        refreshAll()
    }

    fun refreshAll() {
        _saveFolder.value = repository.getSaveFolderInfo()
        _settings.value = repository.loadSettings()
        _templates.value = repository.loadTemplates()
        _completedSessions.value = repository.loadAllCompletedSessions()
    }

    fun reloadFromFolder() {
        val folder = repository.getSaveFolderInfo()
        _saveFolder.value = folder
        if (folder == null) {
            postMessage("Select a storage folder first")
            return
        }
        _settings.value = repository.loadSettings()
        _templates.value = repository.loadTemplates()
        _completedSessions.value = repository.loadAllCompletedSessions()
        postMessage("Reloaded ${_completedSessions.value.size} training(s) from ${folder.displayLabel}")
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    // --- Settings & Accessible Equipment (Saved in <Folder>/vibegym_settings.json) ---

    fun toggleEquipment(equipment: Equipment) {
        val current = _settings.value
        val nextSet = current.accessibleEquipment.toMutableSet()
        if (equipment in nextSet) {
            nextSet.remove(equipment)
        } else {
            nextSet.add(equipment)
        }
        updateSettings(current.copy(accessibleEquipment = nextSet))
    }

    fun setAccessibleEquipment(equipment: Set<Equipment>, presetLabel: String? = null) {
        updateSettings(_settings.value.copy(accessibleEquipment = equipment), presetLabel)
    }

    fun setOnlyShowMyEquipment(onlyMine: Boolean) {
        updateSettings(_settings.value.copy(onlyShowMyEquipment = onlyMine))
    }

    fun setDefaultWeightUnit(unit: WeightUnit) {
        updateSettings(_settings.value.copy(defaultWeightUnit = unit))
    }

    private fun updateSettings(updated: AppSettings, successNote: String? = null) {
        _settings.value = updated
        val result = repository.saveSettings(updated)
        if (result.isFailure) {
            postMessage("Select a storage folder to persist settings")
        } else if (successNote != null) {
            postMessage("Saved preset ($successNote) to folder")
        }
    }

    fun restoreStarterTemplates() {
        val res = repository.restoreMissingStarterTemplates()
        res.fold(
            onSuccess = { (merged, addedCount) ->
                _templates.value = merged
                if (addedCount > 0) {
                    postMessage("Restored $addedCount starter session(s) to folder")
                } else {
                    postMessage("All starter sessions are already in your folder")
                }
            },
            onFailure = {
                postMessage(it.message ?: "Select a storage folder first")
            }
        )
    }

    // --- Session Template CRUD (Saved in <Folder>/vibegym_templates.json) ---

    fun saveTemplate(template: SessionTemplate) {
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val updated = template.copy(updatedAtIso = nowIso)
        val current = _templates.value.toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        _templates.value = current
        val result = repository.saveTemplates(current)
        if (result.isSuccess) {
            postMessage("Saved \"${updated.name}\" to ${_saveFolder.value?.displayLabel ?: "folder"}")
        } else {
            postMessage("Not saved to disk: select a storage folder first")
        }
    }

    fun saveTemplateAsCopy(template: SessionTemplate) {
        val copy = template.copy(
            id = UUID.randomUUID().toString(),
            name = if (template.name.endsWith("(Copy)")) template.name else "${template.name} (Copy)",
            exercises = template.exercises.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        saveTemplate(copy)
    }

    fun duplicateTemplate(template: SessionTemplate) {
        val copy = template.copy(
            id = UUID.randomUUID().toString(),
            name = "${template.name} (Copy)",
            exercises = template.exercises.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        saveTemplate(copy)
    }

    fun deleteTemplate(templateId: String) {
        val updated = _templates.value.filterNot { it.id == templateId }
        _templates.value = updated
        val result = repository.saveTemplates(updated)
        if (result.isSuccess) {
            postMessage("Training session deleted from folder")
        } else {
            postMessage("Select a storage folder to persist deletion")
        }
    }

    // --- Calendar & Folder / JSON Management ---

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _displayedMonth.value = YearMonth.from(date)
    }

    fun changeMonth(deltaMonths: Long) {
        _displayedMonth.value = _displayedMonth.value.plusMonths(deltaMonths)
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        _selectedDate.value = today
        _displayedMonth.value = YearMonth.from(today)
    }

    fun onSaveFolderSelected(treeUri: Uri) {
        val info = repository.setSaveFolderUri(treeUri)
        _saveFolder.value = info

        // Load (or initialize on first use) settings, templates, and trainings strictly from this folder
        _settings.value = repository.loadSettings()
        _templates.value = repository.loadTemplates()

        // If user just finished a workout on Summary screen before picking a folder, save it now!
        val active = _activeWorkout.value
        if (active != null && active.phase == WorkoutPhase.SUMMARY && active.finishedSession != null) {
            val res = repository.saveCompletedSession(active.finishedSession)
            _activeWorkout.update { it?.copy(finishedSession = res.session, saveResult = res) }
            _completedSessions.value = repository.loadAllCompletedSessions()
            if (res.savedToUserFolder) {
                postMessage("Saved ${res.userFolderFileName} to ${info.displayLabel}")
            } else {
                postMessage(res.errorMessage ?: "Folder set to ${info.displayLabel}")
            }
        } else {
            _completedSessions.value = repository.loadAllCompletedSessions()
            postMessage("Storage folder set to ${info.displayLabel} (${_completedSessions.value.size} training(s) loaded)")
        }
    }

    fun exportSessionToUri(session: CompletedSession, targetUri: Uri) {
        val result = repository.exportSessionToUri(session, targetUri)
        if (result.isSuccess) {
            postMessage("Exported JSON for \"${session.sessionName}\"")
        } else {
            postMessage("Export failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}")
        }
    }

    fun importSessionFromUri(sourceUri: Uri) {
        val result = repository.importSessionFromUri(sourceUri)
        if (result.isSuccess) {
            val imported = result.getOrThrow()
            _completedSessions.value = repository.loadAllCompletedSessions()
            runCatching { LocalDate.parse(imported.date) }.onSuccess { d ->
                selectDate(d)
            }
            postMessage("Imported \"${imported.sessionName}\" into folder")
        } else {
            postMessage("Import failed: ${result.exceptionOrNull()?.message ?: "Invalid session JSON file"}")
        }
    }

    fun deleteCompletedSession(session: CompletedSession) {
        val res = repository.deleteCompletedSession(session)
        _completedSessions.value = repository.loadAllCompletedSessions()
        if (res.isSuccess && res.getOrDefault(false)) {
            postMessage("Deleted \"${session.sessionName}\" from folder")
        } else if (res.isFailure) {
            postMessage("Delete failed: ${res.exceptionOrNull()?.message ?: "Folder unavailable"}")
        } else {
            postMessage("Training removed")
        }
    }

    fun lastLoggedWeightForExercise(exerciseId: String): Pair<Double, String>? {
        for (session in _completedSessions.value) {
            val ex = session.exercises.firstOrNull { it.exerciseId == exerciseId && it.usesWeight }
            val w = ex?.sets?.lastOrNull { it.completed && it.weight != null }?.weight
            if (w != null) {
                val unit = ex.sets.lastOrNull { it.weightUnit != null }?.weightUnit ?: session.weightUnit
                return w to unit
            }
        }
        return null
    }

    // --- Active Workout Runner ---

    fun startWorkout(template: SessionTemplate) {
        if (template.exercises.isEmpty()) {
            postMessage("Add at least one exercise before starting")
            return
        }
        val firstConfig = template.exercises.first()
        val firstExercise = ExerciseCatalog.findById(firstConfig.exerciseId)
        val initialWeight = resolveInitialWeight(firstConfig, firstExercise)
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

        _activeWorkout.value = ActiveWorkoutState(
            template = template,
            startedAtIso = nowIso,
            phase = WorkoutPhase.EXERCISE,
            currentExerciseIndex = 0,
            currentSetNumber = 1,
            elapsedSeconds = 0,
            isWorkoutPaused = false,
            currentReps = firstConfig.reps.coerceAtLeast(1),
            currentWeightInput = initialWeight?.let { GymFormatters.formatWeight(it) } ?: "",
            exerciseTimerRemaining = if (firstConfig.isTimed) firstConfig.durationSeconds else 0,
            exerciseTimerTotal = if (firstConfig.isTimed) firstConfig.durationSeconds else 0,
            isExerciseTimerRunning = false
        )
        startTicker()
    }

    private fun resolveInitialWeight(config: SessionExerciseConfig, exercise: Exercise?): Double? {
        if (exercise?.usesWeight != true) return null
        if (config.targetWeight != null) return config.targetWeight
        val last = lastLoggedWeightForExercise(config.exerciseId)?.first
        return last ?: exercise.defaultWeightKg
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val state = _activeWorkout.value ?: break
                if (state.phase == WorkoutPhase.SUMMARY || state.isWorkoutPaused) continue

                var nextState = state.copy(elapsedSeconds = state.elapsedSeconds + 1)

                when (state.phase) {
                    WorkoutPhase.EXERCISE -> {
                        if (state.isExerciseTimerRunning && state.exerciseTimerRemaining > 0) {
                            val newRem = state.exerciseTimerRemaining - 1
                            nextState = nextState.copy(exerciseTimerRemaining = newRem)
                            if (newRem in 1..3) {
                                audioFeedback.playCountdownTick()
                            } else if (newRem == 0) {
                                audioFeedback.playTimerFinished()
                                nextState = nextState.copy(isExerciseTimerRunning = false)
                                _activeWorkout.value = nextState
                                completeCurrentSet()
                                continue
                            }
                        }
                    }

                    WorkoutPhase.REST_BETWEEN_SETS,
                    WorkoutPhase.PAUSE_BETWEEN_EXERCISES -> {
                        if (state.isPauseTimerRunning && state.pauseRemainingSeconds > 0) {
                            val newRem = state.pauseRemainingSeconds - 1
                            nextState = nextState.copy(pauseRemainingSeconds = newRem)
                            if (newRem in 1..3) {
                                audioFeedback.playCountdownTick()
                            } else if (newRem == 0) {
                                audioFeedback.playTimerFinished()
                                _activeWorkout.value = nextState
                                advanceFromPause()
                                continue
                            }
                        }
                    }

                    WorkoutPhase.SUMMARY -> Unit
                }

                _activeWorkout.value = nextState
            }
        }
    }

    fun toggleWorkoutPause() {
        _activeWorkout.update { state ->
            state?.copy(isWorkoutPaused = !state.isWorkoutPaused)
        }
    }

    fun updateCurrentWeightInput(value: String) {
        // Allow empty or valid decimal number
        val filtered = value.filter { it.isDigit() || it == '.' }
        if (filtered.count { it == '.' } > 1) return
        _activeWorkout.update { it?.copy(currentWeightInput = filtered) }
    }

    fun adjustCurrentWeight(delta: Double) {
        _activeWorkout.update { state ->
            if (state == null) return@update null
            val current = state.currentWeightInput.toDoubleOrNull() ?: 0.0
            val next = (current + delta).coerceAtLeast(0.0)
            state.copy(currentWeightInput = GymFormatters.formatWeight(next))
        }
    }

    fun adjustCurrentReps(delta: Int) {
        _activeWorkout.update { state ->
            if (state == null) return@update null
            state.copy(currentReps = (state.currentReps + delta).coerceAtLeast(1))
        }
    }

    fun toggleExerciseTimer() {
        _activeWorkout.update { state ->
            if (state == null) return@update null
            if (state.exerciseTimerRemaining <= 0) {
                state.copy(
                    exerciseTimerRemaining = state.exerciseTimerTotal,
                    isExerciseTimerRunning = true
                )
            } else {
                state.copy(isExerciseTimerRunning = !state.isExerciseTimerRunning)
            }
        }
    }

    fun resetExerciseTimer() {
        _activeWorkout.update { state ->
            state?.copy(
                exerciseTimerRemaining = state.exerciseTimerTotal,
                isExerciseTimerRunning = false
            )
        }
    }

    fun togglePauseTimer() {
        _activeWorkout.update { state ->
            state?.copy(isPauseTimerRunning = !state.isPauseTimerRunning)
        }
    }

    fun adjustPauseSeconds(deltaSeconds: Int) {
        _activeWorkout.update { state ->
            if (state == null) return@update null
            val newRem = (state.pauseRemainingSeconds + deltaSeconds).coerceAtLeast(0)
            val newTotal = maxOf(state.pauseTotalSeconds, newRem)
            state.copy(
                pauseRemainingSeconds = newRem,
                pauseTotalSeconds = newTotal
            )
        }
    }

    fun completeCurrentSet() {
        val state = _activeWorkout.value ?: return
        val cfg = state.currentConfig ?: return
        val ex = state.currentExercise
        val usesWeight = ex?.usesWeight == true
        val parsedWeight = if (usesWeight) state.currentWeightInput.toDoubleOrNull() else null

        val completedDuration = if (cfg.isTimed) {
            val elapsedOnTimer = state.exerciseTimerTotal - state.exerciseTimerRemaining
            if (elapsedOnTimer > 0) elapsedOnTimer else cfg.durationSeconds
        } else null

        val setLog = CompletedSetLog(
            setNumber = state.currentSetNumber,
            reps = if (cfg.isTimed) null else state.currentReps,
            durationSeconds = completedDuration,
            weight = parsedWeight,
            weightUnit = if (usesWeight) state.template.weightUnit.label else null,
            completed = true
        )

        audioFeedback.playSetCompleted()

        val updatedMap = state.completedSetsByExercise.toMutableMap()
        val existingList = updatedMap[state.currentExerciseIndex].orEmpty()
        updatedMap[state.currentExerciseIndex] = existingList + setLog

        val hasMoreSets = state.currentSetNumber < cfg.sets
        val hasMoreExercises = state.currentExerciseIndex < state.template.exercises.lastIndex

        when {
            hasMoreSets -> {
                if (cfg.restBetweenSetsSeconds > 0) {
                    _activeWorkout.value = state.copy(
                        phase = WorkoutPhase.REST_BETWEEN_SETS,
                        completedSetsByExercise = updatedMap,
                        isExerciseTimerRunning = false,
                        pauseRemainingSeconds = cfg.restBetweenSetsSeconds,
                        pauseTotalSeconds = cfg.restBetweenSetsSeconds,
                        isPauseTimerRunning = true
                    )
                } else {
                    _activeWorkout.value = state.copy(
                        phase = WorkoutPhase.EXERCISE,
                        currentSetNumber = state.currentSetNumber + 1,
                        completedSetsByExercise = updatedMap,
                        exerciseTimerRemaining = if (cfg.isTimed) cfg.durationSeconds else 0,
                        exerciseTimerTotal = if (cfg.isTimed) cfg.durationSeconds else 0,
                        isExerciseTimerRunning = false
                    )
                }
            }

            hasMoreExercises -> {
                if (cfg.pauseAfterExerciseSeconds > 0) {
                    _activeWorkout.value = state.copy(
                        phase = WorkoutPhase.PAUSE_BETWEEN_EXERCISES,
                        completedSetsByExercise = updatedMap,
                        isExerciseTimerRunning = false,
                        pauseRemainingSeconds = cfg.pauseAfterExerciseSeconds,
                        pauseTotalSeconds = cfg.pauseAfterExerciseSeconds,
                        isPauseTimerRunning = true
                    )
                } else {
                    _activeWorkout.value = state.copy(completedSetsByExercise = updatedMap)
                    moveToNextExercise()
                }
            }

            else -> {
                _activeWorkout.value = state.copy(completedSetsByExercise = updatedMap)
                finishWorkoutAndSave()
            }
        }
    }

    fun skipPause() {
        advanceFromPause()
    }

    private fun advanceFromPause() {
        val state = _activeWorkout.value ?: return
        when (state.phase) {
            WorkoutPhase.REST_BETWEEN_SETS -> {
                val cfg = state.currentConfig ?: return
                _activeWorkout.value = state.copy(
                    phase = WorkoutPhase.EXERCISE,
                    currentSetNumber = state.currentSetNumber + 1,
                    exerciseTimerRemaining = if (cfg.isTimed) cfg.durationSeconds else 0,
                    exerciseTimerTotal = if (cfg.isTimed) cfg.durationSeconds else 0,
                    isExerciseTimerRunning = false,
                    isPauseTimerRunning = false,
                    pauseRemainingSeconds = 0
                )
            }

            WorkoutPhase.PAUSE_BETWEEN_EXERCISES -> {
                moveToNextExercise()
            }

            else -> Unit
        }
    }

    fun skipCurrentExercise() {
        val state = _activeWorkout.value ?: return
        if (state.currentExerciseIndex < state.template.exercises.lastIndex) {
            moveToNextExercise()
        } else {
            finishWorkoutAndSave()
        }
    }

    private fun moveToNextExercise() {
        val state = _activeWorkout.value ?: return
        val nextIndex = state.currentExerciseIndex + 1
        val nextCfg = state.template.exercises.getOrNull(nextIndex)
        if (nextCfg == null) {
            finishWorkoutAndSave()
            return
        }
        val nextEx = ExerciseCatalog.findById(nextCfg.exerciseId)
        val initialWeight = resolveInitialWeight(nextCfg, nextEx)
        _activeWorkout.value = state.copy(
            phase = WorkoutPhase.EXERCISE,
            currentExerciseIndex = nextIndex,
            currentSetNumber = 1,
            currentReps = nextCfg.reps.coerceAtLeast(1),
            currentWeightInput = initialWeight?.let { GymFormatters.formatWeight(it) } ?: "",
            exerciseTimerRemaining = if (nextCfg.isTimed) nextCfg.durationSeconds else 0,
            exerciseTimerTotal = if (nextCfg.isTimed) nextCfg.durationSeconds else 0,
            isExerciseTimerRunning = false,
            isPauseTimerRunning = false,
            pauseRemainingSeconds = 0
        )
    }

    fun finishWorkoutAndSave(notes: String = "") {
        val state = _activeWorkout.value ?: return
        timerJob?.cancel()

        val completedNow = LocalDateTime.now()
        val exerciseLogs = state.template.exercises.mapIndexedNotNull { idx, cfg ->
            val sets = state.completedSetsByExercise[idx].orEmpty()
            if (sets.isEmpty()) return@mapIndexedNotNull null
            val ex = ExerciseCatalog.findById(cfg.exerciseId)
            CompletedExerciseLog(
                exerciseId = cfg.exerciseId,
                exerciseName = ex?.name ?: cfg.exerciseId,
                muscleGroup = ex?.muscleGroup?.displayName ?: "General",
                usesWeight = ex?.usesWeight == true,
                pauseAfterSeconds = cfg.pauseAfterExerciseSeconds,
                sets = sets
            )
        }

        val session = CompletedSession(
            id = UUID.randomUUID().toString(),
            sessionTemplateId = state.template.id,
            sessionName = state.template.name,
            date = completedNow.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE),
            startedAt = state.startedAtIso,
            completedAt = completedNow.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            durationSeconds = state.elapsedSeconds.coerceAtLeast(1),
            weightUnit = state.template.weightUnit.label,
            notes = notes,
            totalVolume = GymFormatters.calculateTotalVolume(exerciseLogs),
            exercises = exerciseLogs
        )

        val saveResult = repository.saveCompletedSession(session)
        _completedSessions.value = repository.loadAllCompletedSessions()
        selectDate(completedNow.toLocalDate())

        _activeWorkout.value = state.copy(
            phase = WorkoutPhase.SUMMARY,
            isWorkoutPaused = false,
            isExerciseTimerRunning = false,
            isPauseTimerRunning = false,
            finishedSession = saveResult.session,
            saveResult = saveResult
        )
    }

    fun updateFinishedSessionNotes(notes: String) {
        val state = _activeWorkout.value ?: return
        val session = state.finishedSession ?: return
        val updated = session.copy(notes = notes)
        val saveResult = repository.saveCompletedSession(updated)
        _completedSessions.value = repository.loadAllCompletedSessions()
        _activeWorkout.value = state.copy(
            finishedSession = saveResult.session,
            saveResult = saveResult
        )
    }

    fun discardOrCloseActiveWorkout() {
        timerJob?.cancel()
        _activeWorkout.value = null
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        audioFeedback.release()
    }
}
