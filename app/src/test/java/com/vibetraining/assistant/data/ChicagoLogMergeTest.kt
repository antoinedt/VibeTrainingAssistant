package com.vibetraining.assistant.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChicagoLogMergeTest {

    @Test
    fun aBrokenLogIsNotReadAsAnEmptyOne() {
        assertNull(ChicagoLog.parseOrNull("{\"checkins\": [ {\"id\": 1, "))
        assertNull(ChicagoLog.parseOrNull("not json"))
        assertNotNull(ChicagoLog.parseOrNull("{}"))
    }

    @Test
    fun aLogSurvivesAWriteAndARead() {
        val log = ChicagoLog(
            checkins = mapOf(7L to CheckIn(id = 7, date = "2026-12-22", comment = "calf tight", savedAt = "2026-12-22T20:00:00Z")),
            notes = mapOf(1 to "Easy first week"),
        )
        val back = ChicagoLog.parseOrNull(log.toJson())!!
        assertEquals("calf tight", back.checkins[7]?.comment)
        assertEquals("Easy first week", back.notes[1])
    }

    @Test
    fun claudesWeekNotesAndNewerCheckInsAreKept() {
        val phone = ChicagoLog(
            checkins = mapOf(
                1L to CheckIn(id = 1, comment = "old phone note", savedAt = "2026-12-22T10:00:00Z"),
                2L to CheckIn(id = 2, comment = "only on phone", savedAt = "2026-12-23T10:00:00Z"),
            ),
            notes = mapOf(1 to "phone's old note"),
        )
        val drive = ChicagoLog(
            checkins = mapOf(1L to CheckIn(id = 1, comment = "newer, from the other phone", savedAt = "2026-12-24T10:00:00Z")),
            notes = mapOf(1 to "Claude's grade", 2 to "Claude's plan note"),
        )
        val merged = ChicagoLogStore.merge(phone, drive)
        assertEquals("newer, from the other phone", merged.checkins[1]?.comment)
        assertEquals("only on phone", merged.checkins[2]?.comment)
        assertEquals("Claude's grade", merged.notes[1])
        assertEquals("Claude's plan note", merged.notes[2])
    }

    @Test
    fun mergingTwiceGivesTheSameLog() {
        // A save can merge again when Drive changed meanwhile, so the merge must be stable.
        val phone = ChicagoLog(checkins = mapOf(3L to CheckIn(id = 3, comment = "a", savedAt = "2026-12-25T10:00:00Z")))
        val drive = ChicagoLog(notes = mapOf(1 to "n"))
        val once = ChicagoLogStore.merge(phone, drive)
        assertEquals(once, ChicagoLogStore.merge(once, drive))
    }
}
