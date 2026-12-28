package com.vibetraining.assistant.gym.data

import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.round

/** One session's work on one exercise. Weights are in kg whatever unit they were typed in. */
data class ExerciseDay(
    val date: LocalDate,
    val sessionName: String,
    val sets: List<CompletedSetLog>,
    /** Heaviest set, in kg; null for bodyweight work. */
    val topKg: Double?,
    /** Reps of the heaviest set, or the most reps of any set when there is no weight. */
    val topReps: Int?,
    val longestSec: Int?,
    /** Estimated one-rep max from the best set, in kg (Epley, sets of up to 12). */
    val e1rmKg: Double?,
)

enum class NextStep { UP, SAME, DOWN }

/** What to lift next time and why. [weight] is in [unit]. */
data class Suggestion(val step: NextStep, val weight: Double, val unit: WeightUnit, val reason: String)

/** One exercise's history, newest day last. */
data class ExerciseProgress(
    val exerciseId: String,
    val name: String,
    val usesWeight: Boolean,
    val days: List<ExerciseDay>,
) {
    val last: ExerciseDay get() = days.last()
    /** The heaviest set ever, most reps first at the same weight. */
    val heaviest: ExerciseDay? get() = days.filter { it.topKg != null }.maxWithOrNull(compareBy({ it.topKg }, { it.topReps ?: 0 }))
    val bestE1rm: ExerciseDay? get() = days.filter { it.e1rmKg != null }.maxByOrNull { it.e1rmKg!! }
    val mostReps: ExerciseDay? get() = days.filter { it.topReps != null }.maxByOrNull { it.topReps!! }
    val longest: ExerciseDay? get() = days.filter { it.longestSec != null }.maxByOrNull { it.longestSec!! }
}

/** Works out strength progress from the logged gym sessions. */
object StrengthProgress {
    private const val LB = 0.45359237

    fun toKg(weight: Double, unit: String?): Double = if (unit.equals(WeightUnit.LB.label, ignoreCase = true)) weight * LB else weight

    fun all(sessions: Collection<CompletedSession>): List<ExerciseProgress> {
        val days = LinkedHashMap<String, MutableList<Pair<CompletedExerciseLog, ExerciseDay>>>()
        sessions.sortedBy { it.startedAt.ifBlank { it.date } }.forEach { s ->
            val date = runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull() ?: return@forEach
            s.exercises.groupBy { it.exerciseId }.forEach { (id, logs) ->
                val sets = logs.flatMap { it.sets }.filter { it.completed }
                if (sets.isNotEmpty()) days.getOrPut(id) { mutableListOf() } += logs.first() to day(date, s, logs.first().usesWeight, sets)
            }
        }
        return days.map { (id, l) ->
            ExerciseProgress(id, l.last().first.exerciseName, l.last().first.usesWeight, l.map { it.second })
        }.sortedByDescending { it.last.date }
    }

    fun of(sessions: Collection<CompletedSession>, exerciseId: String): ExerciseProgress? =
        all(sessions).firstOrNull { it.exerciseId == exerciseId }

    private fun day(date: LocalDate, s: CompletedSession, usesWeight: Boolean, sets: List<CompletedSetLog>): ExerciseDay {
        fun kg(x: CompletedSetLog) = x.weight?.takeIf { usesWeight && it > 0 }?.let { toKg(it, x.weightUnit ?: s.weightUnit) }
        val top = sets.filter { kg(it) != null }.maxWithOrNull(compareBy({ kg(it) }, { it.reps ?: 0 }))
        return ExerciseDay(
            date = date, sessionName = s.sessionName, sets = sets.map { it.copy(weightUnit = it.weightUnit ?: s.weightUnit) },
            topKg = top?.let(::kg),
            topReps = top?.reps ?: sets.mapNotNull { it.reps }.maxOrNull(),
            longestSec = sets.mapNotNull { it.durationSeconds }.maxOrNull(),
            e1rmKg = sets.mapNotNull { x ->
                val w = kg(x) ?: return@mapNotNull null
                val r = x.reps ?: return@mapNotNull null
                if (r in 1..12) (if (r == 1) w else w * (1 + r / 30.0)) else null
            }.maxOrNull(),
        )
    }

    /**
     * Next weight for an exercise, from the last two times it was done. Every planned set at the top
     * weight with all the reps: one step up. Well short of the reps twice in a row at the same weight:
     * 10 % down. Anything else: the same weight again. [pain] is his newest pain score; above 2 the
     * weight doesn't go up on leg work.
     */
    fun suggest(p: ExerciseProgress, targetSets: Int, targetReps: Int, legs: Boolean, pain: Int?): Suggestion? {
        if (!p.usesWeight) return null
        val last = p.last
        if (last.topKg == null || last.sets.all { it.reps == null }) return null
        val unit = WeightUnit.entries.firstOrNull { it.label.equals(last.sets.last().weightUnit, ignoreCase = true) } ?: WeightUnit.KG
        val top = last.sets.mapNotNull { it.weight }.max()
        fun allReps(d: ExerciseDay) = d.sets.filter { it.weight == d.sets.mapNotNull { s -> s.weight }.maxOrNull() }
            .let { l -> l.size >= targetSets.coerceAtLeast(1) && l.all { (it.reps ?: 0) >= targetReps } }
        fun wayShort(d: ExerciseDay) = d.sets.minOf { it.reps ?: 0 } <= targetReps - 3
        val before = p.days.getOrNull(p.days.size - 2)
        return when {
            allReps(last) && legs && (pain ?: 0) > 2 ->
                Suggestion(NextStep.SAME, top, unit, "You had the reps, but your last pain score was $pain/10")
            allReps(last) -> Suggestion(NextStep.UP, top + unit.step, unit, "All sets of $targetReps done last time")
            before != null && wayShort(last) && wayShort(before) && before.sets.mapNotNull { it.weight }.maxOrNull()?.let { it <= top } == true ->
                Suggestion(NextStep.DOWN, floor(top * 0.9 / unit.step) * unit.step, unit, "Short on reps twice in a row")
            else -> Suggestion(NextStep.SAME, top, unit, "First do $targetSets sets of $targetReps at this weight")
        }?.takeIf { it.weight > 0 }
    }

    fun kgText(kg: Double): String = GymFormatters.formatWeight(round(kg * 10) / 10)

    /** "3 × 8 at 40 kg", or each set when they differ. */
    fun setsLine(d: ExerciseDay): String {
        fun one(s: CompletedSetLog): String {
            val amount = s.reps?.toString() ?: GymFormatters.formatDurationShort(s.durationSeconds ?: 0)
            return amount + if (s.weight != null && s.weight > 0) " at ${GymFormatters.formatWeight(s.weight)} ${s.weightUnit}" else ""
        }
        val each = d.sets.map(::one)
        return if (each.distinct().size == 1) "${each.size} × ${each.first()}" else each.joinToString(", ")
    }
}
