package com.vibetraining.assistant.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** A Drive folder in memory, with switches for the ways the real one goes wrong. */
private class FakeDrive(
    var signedIn: Boolean = true,
    var readFails: Boolean = false,
    var writeFails: Boolean = false,
) : MirrorRemote {
    val files = HashMap<String, DriveCopy>()
    var writes = 0
    /** Runs right after each read, to play another writer (Claude) getting in first. */
    var afterRead: (() -> Unit)? = null

    override fun isSignedIn() = signedIn

    override suspend fun read(name: String): Result<DriveCopy?> {
        if (readFails) return Result.failure(IOException("timeout"))
        val copy = files[name]
        afterRead?.invoke()
        return Result.success(copy)
    }

    override suspend fun writeIfUnchanged(name: String, text: String, expectedVersion: Long?): Result<Boolean> {
        if (writeFails) return Result.failure(IOException("offline"))
        val now = files[name]
        if (now?.version != expectedVersion) return Result.success(false)
        files[name] = DriveCopy(text, (now?.version ?: 0) + 1)
        writes++
        return Result.success(true)
    }

    /** Another writer changes the file. */
    fun put(name: String, text: String) {
        files[name] = DriveCopy(text, (files[name]?.version ?: 0) + 1)
    }
}

class DriveMirrorTest {
    private val name = "chicago_log.json"

    @Test
    fun aFailedReadNeverWritesThePhoneCopy() = runBlocking {
        val drive = FakeDrive(readFails = true)
        drive.files[name] = DriveCopy("claude's notes", 4)
        var merged = false
        val result = DriveMirror.sync(drive, name, { merged = true; "phone only" })
        assertEquals(MirrorResult.READ_FAILED, result)
        assertEquals(false, merged)
        assertEquals(0, drive.writes)
        assertEquals("claude's notes", drive.files[name]?.text)
    }

    @Test
    fun anUnreadableDriveCopyIsLeftAsItIs() = runBlocking {
        val drive = FakeDrive()
        drive.files[name] = DriveCopy("{broken", 2)
        val result = DriveMirror.sync(drive, name, { remote -> if (remote == "{broken") null else "x" })
        assertEquals(MirrorResult.LEFT_AS_IS, result)
        assertEquals(0, drive.writes)
        assertEquals("{broken", drive.files[name]?.text)
    }

    @Test
    fun noDriveCopyYetIsCreated() = runBlocking {
        val drive = FakeDrive()
        var seen: String? = "not called"
        val result = DriveMirror.sync(drive, name, { remote -> seen = remote; "first copy" })
        assertEquals(MirrorResult.SAVED, result)
        assertNull(seen)
        assertEquals("first copy", drive.files[name]?.text)
    }

    @Test
    fun theMergeGetsTheDriveCopyAndItsResultIsWritten() = runBlocking {
        val drive = FakeDrive()
        drive.put(name, "drive")
        val result = DriveMirror.sync(drive, name, { remote -> "$remote+phone" })
        assertEquals(MirrorResult.SAVED, result)
        assertEquals("drive+phone", drive.files[name]?.text)
    }

    @Test
    fun aChangeMadeBetweenReadAndWriteIsMergedInAgain() = runBlocking {
        val drive = FakeDrive()
        drive.put(name, "a")
        var first = true
        drive.afterRead = {
            if (first) { first = false; drive.put(name, "a+claude") }
        }
        val result = DriveMirror.sync(drive, name, { remote -> "$remote+phone" })
        assertEquals(MirrorResult.SAVED, result)
        // Claude's change survives: the second try merged on top of it.
        assertEquals("a+claude+phone", drive.files[name]?.text)
        assertEquals(1, drive.writes)
    }

    @Test
    fun aFileMadeElsewhereWhileMergingIsNotOverwritten() = runBlocking {
        val drive = FakeDrive()
        var first = true
        drive.afterRead = { if (first) { first = false; drive.put(name, "claude") } }
        val result = DriveMirror.sync(drive, name, { remote -> (remote ?: "") + "+phone" })
        assertEquals(MirrorResult.SAVED, result)
        assertEquals("claude+phone", drive.files[name]?.text)
    }

    @Test
    fun aFileThatKeepsChangingIsLeftAlone() = runBlocking {
        val drive = FakeDrive()
        drive.put(name, "0")
        var n = 0
        drive.afterRead = { drive.put(name, "other ${n++}") }
        val result = DriveMirror.sync(drive, name, { "phone" })
        assertEquals(MirrorResult.KEPT_CHANGING, result)
        assertEquals(0, drive.writes)
    }

    @Test
    fun notSignedInWritesNothing() = runBlocking {
        val drive = FakeDrive(signedIn = false)
        val result = DriveMirror.sync(drive, name, { "phone" })
        assertEquals(MirrorResult.NOT_SIGNED_IN, result)
        assertTrue(drive.files.isEmpty())
    }

    @Test
    fun aFailedWriteIsReported() = runBlocking {
        val drive = FakeDrive(writeFails = true)
        drive.put(name, "drive")
        assertEquals(MirrorResult.WRITE_FAILED, DriveMirror.sync(drive, name, { "phone" }))
        assertEquals("drive", drive.files[name]?.text)
    }

    @Test
    fun nothingNewIsNotWrittenAgain() = runBlocking {
        val drive = FakeDrive()
        drive.put(name, "same")
        assertEquals(MirrorResult.SAVED, DriveMirror.sync(drive, name, { it!! }))
        assertEquals(0, drive.writes)
    }

    @Test
    fun duplicatesAreListedAndClearedOnceThereIsOneCopy() {
        DriveDuplicates.report("weights.json", 2)
        assertTrue("weights.json" in DriveDuplicates.names.value)
        DriveDuplicates.report("weights.json", 1)
        assertTrue("weights.json" !in DriveDuplicates.names.value)
    }
}
