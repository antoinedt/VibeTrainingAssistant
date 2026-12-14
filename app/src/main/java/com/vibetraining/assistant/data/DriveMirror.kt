package com.vibetraining.assistant.data

import android.content.Context

/**
 * Keeps a copy of the app's own files in the VibeTrainingAssistant Drive folder. The phone copy
 * is used right away; Drive is the copy that survives a new phone and that Claude reads.
 * Nothing happens when the phone isn't signed in to Google yet.
 */
object DriveMirror {
    suspend fun push(context: Context, name: String, text: String): Result<Unit> {
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return Result.success(Unit)
        return drive.writeFile(name, text)
    }

    /** The Drive copy, or null when there is none or the phone isn't signed in. */
    suspend fun pull(context: Context, name: String): String? {
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return null
        return drive.readFile(name).getOrNull()
    }
}
