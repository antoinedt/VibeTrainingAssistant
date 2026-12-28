package com.vibetraining.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What [DriveMirror.sync] needs from Drive; [DriveService] in the app, a fake in tests. */
interface MirrorRemote {
    fun isSignedIn(): Boolean
    /** Null in the result: there is no such file. A failure: it couldn't be read. */
    suspend fun read(name: String): Result<DriveCopy?>
    /** False: the file changed (or appeared) since it was read at [expectedVersion]. */
    suspend fun writeIfUnchanged(name: String, text: String, expectedVersion: Long?): Result<Boolean>
}

/** How a [DriveMirror.sync] went. Only [SAVED] means Drive holds the merged copy. */
enum class MirrorResult {
    /** Drive now holds the merged copy (or already did). */
    SAVED,
    /** Not signed in to Google: only the phone copy was kept. */
    NOT_SIGNED_IN,
    /** Drive couldn't be read, so nothing was written there. */
    READ_FAILED,
    /** The merge chose not to write (its copy couldn't be understood, or there was nothing to add). */
    LEFT_AS_IS,
    /** The write itself failed. */
    WRITE_FAILED,
    /** The Drive copy kept changing while we merged; it was left as it is. */
    KEPT_CHANGING,
}

/**
 * Keeps a copy of the app's own files in the VibeTrainingAssistant Drive folder. The phone copy
 * is used right away; Drive is the copy that survives a new phone and that Claude reads.
 *
 * The Drive copy is only ever written after it was read and merged: a read that fails never
 * lets the phone's copy overwrite Drive, and a Drive file that changed between the read and
 * the write (Claude writing at the same moment) is read and merged again.
 */
object DriveMirror {
    /**
     * Reads [name] from Drive and hands its text to [merge] (null when Drive has no copy yet).
     * [merge] folds it into the phone's data and returns the text to keep in Drive, or null
     * to leave Drive untouched (when its copy can't be understood, or there is nothing to add). [merge] can run
     * more than once, so it must give the same result when run again.
     */
    suspend fun sync(context: Context, name: String, merge: suspend (remote: String?) -> String?): MirrorResult =
        sync(DriveService(context.applicationContext), name, merge)

    internal suspend fun sync(
        remote: MirrorRemote,
        name: String,
        merge: suspend (remote: String?) -> String?,
        attempts: Int = 3,
    ): MirrorResult {
        if (!remote.isSignedIn()) return MirrorResult.NOT_SIGNED_IN
        repeat(attempts) {
            val copy = remote.read(name).getOrElse { return MirrorResult.READ_FAILED }
            val text = merge(copy?.text) ?: return MirrorResult.LEFT_AS_IS
            if (copy != null && text == copy.text) return MirrorResult.SAVED
            val written = remote.writeIfUnchanged(name, text, copy?.version)
                .getOrElse { return MirrorResult.WRITE_FAILED }
            if (written) return MirrorResult.SAVED
        }
        return MirrorResult.KEPT_CHANGING
    }

    /** The Drive copy, or null when there is none, it couldn't be read, or the phone isn't signed in. */
    suspend fun pull(context: Context, name: String): String? {
        val drive = DriveService(context.applicationContext)
        if (!drive.isSignedIn()) return null
        return drive.read(name).getOrNull()?.text
    }
}

/**
 * Names of files that have more than one copy in the Drive folder. The app always uses the
 * one changed last; Settings lists them so the extra copy can be removed by hand.
 */
object DriveDuplicates {
    private val _names = MutableStateFlow<Set<String>>(emptySet())
    val names: StateFlow<Set<String>> = _names.asStateFlow()

    fun report(name: String, copies: Int) {
        val now = _names.value
        val next = if (copies > 1) now + name else now - name
        if (next != now) _names.value = next
    }
}
