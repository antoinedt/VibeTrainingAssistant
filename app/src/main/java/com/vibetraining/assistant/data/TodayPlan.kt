package com.vibetraining.assistant.data

import java.time.LocalDate

/** One planned session of today and whether it is done. */
data class TodayItem(
    val slot: PlanSlot,
    /** The activity that counts for it, on whatever day it was done. */
    val doneBy: CActivity? = null,
    /** Something of the same kind was done today but not matched yet. */
    val maybeBy: CActivity? = null,
)

/** What the Home screen says about today. */
data class Today(
    val date: LocalDate,
    val items: List<TodayItem>,
    /** The next day with something planned, when today has nothing left to do. */
    val next: PlanSlot? = null,
)

object TodayPlan {
    fun of(
        date: LocalDate,
        plan: ChicagoPlanData,
        overrides: ChicagoOverrides,
        activities: Collection<CActivity>,
        checkins: Map<Long, CheckIn>,
    ): Today {
        val byId = activities.associateBy { it.id }
        val unmatched = activities.filter { it.date == date && checkins[it.id]?.answered != true }.toMutableList()
        val items = slots(date, plan, overrides).map { s ->
            val done = checkins.values.firstOrNull { c -> c.plan?.let { "${it.date}#${it.slot}" } == s.key }?.let { byId[it.id] }
            val maybe = if (done != null) null else unmatched.firstOrNull { ActivityMatch.kindOf(it) == s.item.kind }
            if (maybe != null) unmatched -= maybe
            TodayItem(s, done, maybe)
        }
        val left = items.any { it.doneBy == null && it.maybeBy == null }
        val next = if (left) null else (1L..14L).firstNotNullOfOrNull { slots(date.plusDays(it), plan, overrides).firstOrNull() }
        return Today(date, items, next)
    }

    private fun slots(d: LocalDate, plan: ChicagoPlanData, o: ChicagoOverrides): List<PlanSlot> =
        ChicagoPlanOverrides.dayPlan(d, o, plan).mapIndexed { i, item -> PlanSlot(d, i, item) }
}
