package com.vibetraining.assistant.ui.viewmodel

/** One-off things a ViewModel wants the screen to show. */
sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    /** Something failed; the screen may need Google's permission screen before [retry]. */
    data class Failure(val error: Throwable?, val what: String, val retry: () -> Unit) : UiEvent
}

internal fun newActivitiesMessage(added: Int): String =
    if (added == 0) "Up to date. No new activities."
    else "$added new activit${if (added == 1) "y" else "ies"} from Strava."
