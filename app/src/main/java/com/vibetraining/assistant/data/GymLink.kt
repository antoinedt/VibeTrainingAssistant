package com.vibetraining.assistant.data

import com.vibetraining.assistant.gym.data.CompletedSession
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs

/**
 * Lets gym sessions logged in the app be matched to planned sessions like Strava activities are.
 * Matches are kept by number, and gym sessions have text ids, so each one gets a fixed negative
 * number made from its id. A workout that is also on Strava (recorded on the watch at the same
 * time) is one session: the app's copy is the one kept, since it has the sets.
 */
object GymLink {
    /** Far below the app's own indoor rides (minus their start time), and exact in JSON readers. */
    private const val BASE = 2_000_000_000_000_000L
    private const val SPAN = 1L shl 50

    fun activityId(sessionId: String): Long {
        val h = runCatching { UUID.fromString(sessionId) }.getOrNull()
            ?.let { it.mostSignificantBits xor (it.leastSignificantBits * 31) }
            ?: sessionId.fold(1125899906842597L) { acc, c -> 31 * acc + c.code }
        return -(BASE + Math.floorMod(h, SPAN))
    }

    fun isGym(activityId: Long): Boolean = activityId <= -BASE

    fun dateOf(s: CompletedSession): LocalDate? = runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull()

    fun toActivity(s: CompletedSession): CActivity? {
        val date = dateOf(s) ?: return null
        return CActivity(
            id = activityId(s.id), name = s.sessionName, sport = "WeightTraining", date = date,
            start = s.startedAt.ifBlank { "${date}T00:00:00" }, km = 0.0, movingSec = s.durationSeconds,
            elevM = 0.0, avgHr = null, effort = null,
        )
    }

    /** Strava ids of strength activities that are one of these gym sessions, with that session. */
    fun stravaCopies(sessions: Collection<CompletedSession>, strava: Collection<CActivity>): Map<Long, CompletedSession> {
        val strength = strava.filter { it.id > 0 && it.isStrength }.groupBy { it.date }
        if (strength.isEmpty()) return emptyMap()
        val out = mutableMapOf<Long, CompletedSession>()
        sessions.sortedBy { it.startedAt }.forEach { s ->
            val a = strength[dateOf(s)].orEmpty()
                .filter { it.id !in out && overlap(s, it) }
                .minByOrNull { gap(s, it) } ?: return@forEach
            out[a.id] = s
        }
        return out
    }

    /**
     * Everything that can be matched to the plan, each session once: Strava activities, indoor rides
     * only the app has, and gym sessions. [checkins] keeps a Strava copy he already matched as the one
     * that counts, so an old answer isn't asked again.
     */
    fun all(
        strava: Collection<CActivity>,
        log: ChicagoLog,
        sessions: Collection<CompletedSession>,
    ): List<CActivity> {
        val copies = stravaCopies(sessions, strava)
        val answeredCopies = copies.filter { (id, s) ->
            log.checkins[id]?.answered == true && log.checkins[activityId(s.id)]?.answered != true
        }
        val hiddenGym = answeredCopies.values.map { it.id }.toSet()
        return strava.filter { it.id !in copies || it.id in answeredCopies } +
            log.activities.values.filter { it.id < 0 && !isGym(it.id) } +
            sessions.filter { it.id !in hiddenGym }.mapNotNull(::toActivity)
    }

    private fun time(text: String) = runCatching { LocalDateTime.parse(text.take(19)) }.getOrNull()

    private fun gap(s: CompletedSession, a: CActivity): Long {
        val x = time(s.startedAt); val y = a.startTime
        return if (x == null || y == null) Long.MAX_VALUE else abs(ChronoUnit.MINUTES.between(x, y))
    }

    /** Same day, and the two were going on at the same time, give or take a late start on the watch. */
    private fun overlap(s: CompletedSession, a: CActivity): Boolean {
        val x = time(s.startedAt) ?: return true
        val y = a.startTime ?: return true
        val xEnd = time(s.completedAt) ?: x.plusSeconds(s.durationSeconds.toLong())
        val yEnd = y.plusSeconds(a.movingSec.toLong())
        return !x.isAfter(yEnd.plusMinutes(SLACK_MIN)) && !y.isAfter(xEnd.plusMinutes(SLACK_MIN))
    }

    private const val SLACK_MIN = 20L
}
