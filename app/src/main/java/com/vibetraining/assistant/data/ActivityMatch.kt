package com.vibetraining.assistant.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/** One planned session that an activity can count for. */
data class PlanSlot(val date: LocalDate, val slot: Int, val item: PlannedItem) {
    val key: String get() = "$date#$slot"
    fun toMatch() = PlanMatch(date.toString(), slot, item.kind, item.title)
}

/**
 * Ties synced activities to the planned sessions they stand for. A session can be done on
 * another day, even in the next week; the link keeps it counted in the week it was planned.
 */
object ActivityMatch {
    private fun mondayOf(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** The plan item kind an activity most likely is, or null for other sports. */
    fun kindOf(a: CActivity): String? = when {
        a.isRun -> PlannedItem.RUN
        a.isRide -> PlannedItem.BIKE
        a.isStrength -> PlannedItem.GYM
        else -> null
    }

    /** Planned sessions of the week starting [monday]. */
    fun weekSlots(monday: LocalDate, plan: ChicagoPlanData, overrides: ChicagoOverrides): List<PlanSlot> =
        (0..6).flatMap { i ->
            val d = monday.plusDays(i.toLong())
            ChicagoPlanOverrides.dayPlan(d, overrides, plan).mapIndexedNotNull { slot, item ->
                if (item.kind == PlannedItem.RACE && d != plan.raceDay) null else PlanSlot(d, slot, item)
            }
        }

    /** Keys of planned sessions already claimed by another activity's check-in. */
    fun taken(checkins: Map<Long, CheckIn>, except: Long? = null): Set<String> =
        checkins.values.filter { it.id != except }.mapNotNull { c -> c.plan?.let { "${it.date}#${it.slot}" } }.toSet()

    /**
     * Choices for [a]: every session of its own week (taken ones still shown, marked by the caller),
     * then the sessions of the week before that nothing has claimed yet.
     */
    fun options(
        a: CActivity,
        plan: ChicagoPlanData,
        overrides: ChicagoOverrides,
        checkins: Map<Long, CheckIn>,
    ): Pair<List<PlanSlot>, List<PlanSlot>> {
        val monday = mondayOf(a.date)
        val taken = taken(checkins, except = a.id)
        val thisWeek = weekSlots(monday, plan, overrides)
        val lastWeek = weekSlots(monday.minusWeeks(1), plan, overrides).filter { it.key !in taken }
        return thisWeek to lastWeek
    }

    /** The session to preselect: same kind, not yet claimed, closest day (same day first, this week first). */
    fun suggest(
        a: CActivity,
        options: Pair<List<PlanSlot>, List<PlanSlot>>,
        checkins: Map<Long, CheckIn>,
    ): PlanSlot? {
        checkins[a.id]?.plan?.let { m -> (options.first + options.second).firstOrNull { it.date.toString() == m.date && it.slot == m.slot }?.let { return it } }
        val kind = kindOf(a) ?: return null
        val taken = taken(checkins, except = a.id)
        val free = (options.first + options.second).filter { it.key !in taken && it.item.kind == kind }
        return free.minWithOrNull(compareBy<PlanSlot>({ abs(it.date.toEpochDay() - a.date.toEpochDay()) }, { if (it.date.isAfter(a.date)) 1 else 0 }, { it.slot }))
            ?.takeIf { abs(it.date.toEpochDay() - a.date.toEpochDay()) <= 6 }
    }

    /** Activities since the plan started that still wait for a match, oldest first. */
    fun pending(
        activities: Collection<CActivity>,
        checkins: Map<Long, CheckIn>,
        plan: ChicagoPlanData,
        today: LocalDate = LocalDate.now(),
    ): List<CActivity> = activities
        .filter { !it.date.isBefore(plan.start) && !it.date.isAfter(today) }
        .filter { checkins[it.id]?.answered != true }
        .sortedBy { it.start }

    /** The date an activity counts on: the planned session's day when it is matched, else its own. */
    fun countedDate(a: CActivity, checkins: Map<Long, CheckIn>): LocalDate =
        checkins[a.id]?.plan?.localDate ?: a.date

    /** Saves the answer for [a] into its check-in, keeping what the check-in already held. */
    fun answer(
        log: ChicagoLog, a: CActivity, slot: PlanSlot?, comment: String, now: String,
        pain: Map<String, Int>? = null,
    ): ChicagoLog {
        val old = log.checkins[a.id]
        val c = (old ?: CheckIn(id = a.id, date = a.date.toString(), savedAt = now)).copy(
            plan = slot?.toMatch(),
            unplanned = slot == null,
            comment = comment.trim(),
            answeredAt = now,
        ).withPain(pain)
        return log.withActivities(listOf(a)).withCheckIn(c)
    }

    private val PAIN = Regex(
        """\b(pain|painful|hurts?|hurting|injur\w*|sore|aches?|aching|douleurs?|bless\w*|(?<!pas\s)mal)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** True when a comment mentions pain or an injury (English or French). */
    fun mentionsPain(text: String): Boolean = PAIN.containsMatchIn(text)

    /** Pain worth a warning: scored above [PainArea.OK_UP_TO], or named in a comment he gave no scores with. */
    fun hurt(c: CheckIn): Boolean =
        c.painByArea?.values?.any { it > PainArea.OK_UP_TO } ?: mentionsPain(c.comment)
}
