package com.vibetraining.assistant.road

import android.content.Context
import com.vibetraining.assistant.data.ActivityMatch
import com.vibetraining.assistant.data.ActivityStore
import com.vibetraining.assistant.data.AppJson
import com.vibetraining.assistant.data.ChicagoLogStore
import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.ChicagoPlanOverrides
import com.vibetraining.assistant.data.ChicagoPlanSync
import com.vibetraining.assistant.data.DriveMirror
import com.vibetraining.assistant.data.DriveService
import com.vibetraining.assistant.data.GymLink
import com.vibetraining.assistant.gym.data.GymRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Road to Chicago state: worked out from the activities, gym sessions and plan, with what
 * must not change later kept in road_to_chicago.json on the phone and in the
 * VibeTrainingAssistant Drive folder (merged record by record).
 */
object RoadStore {
    const val FILE = "road_to_chicago.json"

    private val _state = MutableStateFlow(RoadState.empty(ChicagoPlan.state.value.start, ChicagoPlan.state.value.raceDay))
    val state: StateFlow<RoadState> = _state.asStateFlow()

    private var saved = RoadSave()
    private var file: File? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        appContext = context.applicationContext
        ActivityStore.init(context)
        ChicagoPlanSync.init(context)
        RoadRulesStore.init(context)
        RepasData.init(context)
        ChicagoLogStore.init(context)
        val f = File(context.filesDir, FILE)
        file = f
        saved = runCatching { parse(f.readText()) }.getOrDefault(RoadSave())
    }

    /** Works the state out again from what is on the phone. Saves when something new was settled. */
    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        // Before the data itself: a sync ending in between then only makes this too old, never too new.
        val fresh = freshness(context)
        val sessions = runCatching { GymRepository(context.applicationContext).loadAllCompletedSessions() }.getOrDefault(emptyList())
        val log = ChicagoLogStore.log.value
        // Each session once, also when it is both in the app and on Strava.
        val (gymActs, acts) = GymLink.all(ActivityStore.activities.value.values, log, sessions).partition { GymLink.isGym(it.id) }
        // A gym session matched to a planned one counts on the day that one was planned.
        val today = LocalDate.now()
        val gym = gymActs.map { a -> ActivityMatch.countedDate(a, log.checkins).takeIf { !it.isAfter(today) } ?: a.date }
        val (st, newSave) = synchronized(this@RoadStore) {
            RoadGame.compute(
                today,
                acts,
                gym,
                ChicagoPlan.state.value,
                ChicagoPlanOverrides.state.value,
                saved,
                rules = RoadRulesStore.state.value,
                meals = RepasData.days.value,
                checkins = log.checkins,
                fresh = fresh,
            )
        }
        _state.value = st
        if (newSave != saved) {
            saved = newSave
            write()
            scope.launch { runCatching { push(context) } }
        }
    }

    private fun freshness(context: Context): DataFreshness {
        fun day(at: Long?) = at?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        return DataFreshness(
            // Always waited for: on a new phone, not connected yet, a week would be graded without its runs.
            needStrava = true,
            stravaOn = day(ActivityStore.syncedAt),
            repasReadable = DriveService(context).isSignedIn(),
            repasOn = day(RepasData.readAt),
        )
    }

    /** Merges the Drive copy in, then works the state out and saves both copies. */
    suspend fun syncWithDrive(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        val remote = DriveMirror.pull(context, FILE)?.let { runCatching { parse(it) }.getOrNull() }
        if (remote != null) synchronized(this@RoadStore) { saved = merge(saved, remote) }
        runCatching { ChicagoLogStore.pull(context) }
        write()
        refresh(context)
        push(context)
    }

    /** Marks surprises as shown, so they don't pop up again. */
    fun markSeen(context: Context, keys: Collection<String>) {
        init(context)
        val now = System.currentTimeMillis()
        synchronized(this) {
            saved = saved.copy(
                unlocks = saved.unlocks.map { if (it.key in keys) it.copy(seen = true, savedAt = now) else it },
                milestones = saved.milestones.map { if (it.key in keys) it.copy(seen = true, savedAt = now) else it },
            )
        }
        _state.value = _state.value.copy(
            unseen = _state.value.unseen.filter { it.key !in keys },
            unseenMilestones = _state.value.unseenMilestones.filter { it.key !in keys },
        )
        write()
        scope.launch { runCatching { push(context) } }
    }

    fun isUnlocked(key: String) = key in _state.value.unlocked

    private fun write() {
        val text = encode(saved)
        file?.let { f -> runCatching { f.writeText(text) } }
    }

    /**
     * Writes the phone's record to Drive, merged with what Drive holds right then, so a phone
     * that couldn't read Drive earlier never writes over grades or unlocks it hasn't seen.
     * Nothing is written when Drive can't be read or its copy can't be understood.
     */
    private suspend fun push(context: Context) {
        DriveMirror.sync(context, FILE) { remoteText ->
            if (remoteText != null) {
                val remote = runCatching { parse(remoteText) }.getOrNull() ?: return@sync null
                synchronized(this@RoadStore) { saved = merge(saved, remote) }
            }
            encode(saved)
        }
        write()
    }

    internal fun merge(a: RoadSave, b: RoadSave): RoadSave {
        // A grade, once given, stays: the first one given wins.
        // Points filled in later for the same grade keep the grade's time, so the copy with points wins the tie.
        val v = (a.verdicts + b.verdicts).groupBy { it.n }.map { (_, l) ->
            l.sortedWith(compareBy({ it.savedAt }, { if (it.points >= 0) 0 else 1 })).first()
        }
        // A boss that was settled wins over one still running; else the first one started.
        val bs = (a.bosses + b.bosses).groupBy { it.level }.map { (_, l) ->
            l.filter { it.status != "active" }.minByOrNull { it.savedAt } ?: l.minByOrNull { it.savedAt }!!
        }
        val u = (a.unlocks + b.unlocks).groupBy { it.key }.map { (_, l) ->
            l.minByOrNull { it.on }!!.copy(seen = l.any { it.seen }, savedAt = l.maxOf { it.savedAt })
        }
        val m = (a.milestones + b.milestones).groupBy { it.key }.map { (_, l) ->
            l.minByOrNull { it.on }!!.copy(seen = l.any { it.seen }, savedAt = l.maxOf { it.savedAt })
        }
        return RoadSave(
            verdicts = v.sortedBy { it.n },
            bosses = bs.sortedBy { it.level },
            unlocks = u.sortedBy { it.on },
            milestones = m.sortedBy { it.on },
        )
    }

    private fun parse(text: String): RoadSave = AppJson.compact.decodeFromString(RoadSave.serializer(), text)
    private fun encode(s: RoadSave): String = AppJson.pretty.encodeToString(RoadSave.serializer(), s)
}
