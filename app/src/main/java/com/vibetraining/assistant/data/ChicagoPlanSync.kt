package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Brings the phone's copy of the Chicago plan up to date with Drive: the plan file
 * (`chicago_plan*.json`) and Claude's day changes (`chicago_plan_overrides*.json`).
 * When Drive can't be reached, the last copies read stay in use.
 */
object ChicagoPlanSync {
    fun init(context: Context) {
        ChicagoPlan.init(context)
        ChicagoPlanOverrides.init(context)
    }

    /** Reads both files when signed in; quietly keeps the cached copies otherwise. */
    suspend fun refresh(drive: DriveService, timeoutMs: Long = 45_000) {
        if (!drive.isSignedIn()) return
        withTimeoutOrNull(timeoutMs) { drive.readChicagoPlan() }?.getOrNull()?.let { (v, text) ->
            if (v != ChicagoPlan.state.value.version) ChicagoPlan.update(text, v)
        }
        withTimeoutOrNull(timeoutMs) { drive.readChicagoOverrides() }?.getOrNull()?.let { (v, text) ->
            if (v != ChicagoPlanOverrides.state.value.version) ChicagoPlanOverrides.update(text, v)
        }
    }
}
