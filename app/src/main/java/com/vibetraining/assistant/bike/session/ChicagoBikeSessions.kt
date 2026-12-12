package com.vibetraining.assistant.bike.session

import com.vibetraining.assistant.data.ChicagoPlan
import com.vibetraining.assistant.data.PlanWeek

/**
 * Turns the Chicago plan's Tuesday bike sessions ("Bike: 5 x 1 min hard, 2 min easy")
 * into structured [Workout]s, so the indoor bike section can play them.
 *
 * Intensity words map to a fraction of FTP: easy 0.55, hard 1.10, threshold 1.00,
 * very hard 1.20, quick 1.50 (short spin-ups). Every session gets the same 10 min
 * warm-up and 8 min cool-down; "easy spin" weeks become 40 min at 0.60 with the
 * listed quick bursts spread through it.
 */
object ChicagoBikeSessions {

    private val warmup = listOf(WorkoutStep(300, 0.45), WorkoutStep(180, 0.55), WorkoutStep(120, 0.65))
    private val cooldown = listOf(WorkoutStep(480, 0.45))

    private val repeatRx = Regex("""(\d+)\s*x\s*(\d+)\s*(min|s)\s+([a-z ]+?)(?:,\s*(\d+)\s*(min|s)\s+easy)?$""")

    private fun intensity(word: String): Double = when (word.trim()) {
        "very hard" -> 1.20
        "threshold" -> 1.00
        "hard" -> 1.10
        "quick" -> 1.50
        else -> 0.55
    }

    private fun seconds(n: Int, unit: String) = if (unit == "s") n else n * 60

    /** Parses one plan line; null when the line has no bike session we can read. */
    fun parse(id: String, name: String, line: String): Workout? {
        val text = line.removePrefix("Bike:").trim().lowercase()
        if (text.startsWith("easy spin")) {
            val burst = repeatRx.find(text.substringAfter("with", ""))
            val n = burst?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val len = burst?.let { seconds(it.groupValues[2].toInt(), it.groupValues[3]) } ?: 30
            val total = 2400
            val steps = ArrayList<WorkoutStep>()
            if (n <= 0) {
                steps += WorkoutStep(total, 0.60)
            } else {
                val gap = (total - n * len) / (n + 1)
                repeat(n) { steps += WorkoutStep(gap, 0.60); steps += WorkoutStep(len, intensity("quick")) }
                steps += WorkoutStep(total - n * (gap + len), 0.60)
            }
            return Workout(id, name, 1, warmup + steps + cooldown)
        }
        val m = repeatRx.find(text) ?: return null
        val reps = m.groupValues[1].toInt()
        val on = seconds(m.groupValues[2].toInt(), m.groupValues[3])
        val frac = intensity(m.groupValues[4])
        val off = m.groupValues[5].toIntOrNull()?.let { seconds(it, m.groupValues[6]) } ?: 120
        val main = (0 until reps).flatMap { i ->
            if (i < reps - 1) listOf(WorkoutStep(on, frac), WorkoutStep(off, 0.55)) else listOf(WorkoutStep(on, frac))
        }
        val difficulty = when {
            frac >= 1.15 -> 5
            frac >= 1.05 -> 4
            else -> 3
        }
        return Workout(id, name, difficulty, warmup + main + WorkoutStep(off, 0.55) + cooldown)
    }

    /** The plan's bike sessions, one per week, as playable workouts. */
    fun fromPlan(weeks: List<PlanWeek> = ChicagoPlan.bundled): List<Workout> =
        weeks.filter { it.hard.startsWith("Bike:") }.mapNotNull { wk ->
            parse("chicago-w${wk.n}", "Chicago wk ${wk.n}: ${wk.hard.removePrefix("Bike:").trim()}", wk.hard)
        }
}
