package com.vibetraining.assistant.road

import com.vibetraining.assistant.bike.data.BikeChasers
import com.vibetraining.assistant.bike.data.BikeRiders
import com.vibetraining.assistant.bike.data.BikeSettings

/** What the game draws for this ride, after checking the choices against what was earned. */
data class GameLook(val theme: String, val rider: String, val chaser: String?, val coach: String, val chaseAll: Boolean)

/** Which indoor bike choices the Road to Chicago has opened up. Nothing locked is ever listed. */
object BikeUnlocks {
    private fun items(unlocked: Set<String>, kind: String) =
        Unlocks.all.filter { it.kind == kind && it.key in unlocked }.map { it.item }.toSet()

    fun riders(unlocked: Set<String>): List<Pair<String, String>> {
        val earned = items(unlocked, UnlockKind.RIDER)
        return BikeRiders.all.filter { it.first !in Unlocks.lockedRiders || it.first in earned }
    }

    fun chasers(unlocked: Set<String>): List<Pair<String, String>> {
        val earned = items(unlocked, UnlockKind.CHASER)
        return BikeChasers.all.filter { it.first in earned }
    }

    fun chaseAll(unlocked: Set<String>) = Unlocks.CHASE_ALL in unlocked
    fun goldCoach(unlocked: Set<String>) = "sarge_gold" in items(unlocked, UnlockKind.COACH)

    fun look(s: BikeSettings, unlocked: Set<String>): GameLook {
        val rider = s.rider.takeIf { r -> riders(unlocked).any { it.first == r } } ?: BikeRiders.DEFAULT
        val chaser = s.chaser.takeIf { c -> chasers(unlocked).any { it.first == c } }
        val coach = if (s.coach == "sarge_gold" && goldCoach(unlocked)) "sarge_gold" else "sarge"
        return GameLook(s.theme, rider, chaser, coach, chaser != null && chaseAll(unlocked))
    }
}
