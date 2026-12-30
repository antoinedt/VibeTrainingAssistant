package com.vibetraining.assistant.road

import java.time.LocalDate

/**
 * How recent the data behind a grade is. A grade is permanent, so a week waits for a Strava sync
 * that worked, and a read of Repas, on its grade day or later. Repas isn't waited for when he isn't
 * signed in to Google; a sync or read that failed just isn't newer.
 */
data class DataFreshness(
    val needStrava: Boolean = false,
    /** Local day of the last Strava sync that worked. */
    val stravaOn: LocalDate? = null,
    val repasReadable: Boolean = false,
    /** Local day Repas was last read, or Drive last answered that there is no Repas file. */
    val repasOn: LocalDate? = null,
) {
    fun stravaIn(day: LocalDate) = !needStrava || (stravaOn != null && !stravaOn.isBefore(day))
    private fun repasIn(day: LocalDate) = !repasReadable || (repasOn != null && !repasOn.isBefore(day))

    /** What a grade due on [day] still waits for; empty when it can be given. */
    fun missing(day: LocalDate): List<String> = listOfNotNull(
        STRAVA.takeIf { !stravaIn(day) },
        REPAS.takeIf { !repasIn(day) },
    )

    companion object {
        const val STRAVA = "Strava"
        const val REPAS = "Repas"
    }
}
