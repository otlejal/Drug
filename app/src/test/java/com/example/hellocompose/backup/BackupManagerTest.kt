package com.example.hellocompose.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupManagerTest {

    private val valid = """
        {
          "format": "drug-backup",
          "version": 1,
          "exportedAt": 123,
          "notes": {
            "tasks": [{"id": "t1"}],
            "notes": [{"id": "n1"}, {"id": "n2"}]
          },
          "conversations": [
            {"id": "b1", "messages": [{"text": "a"}, {"text": "b"}]},
            {"id": "b2", "messages": [{"text": "c"}]}
          ],
          "runs": {"runs": [{"id": "r1"}, {"id": "r2"}]}
        }
    """.trimIndent()

    @Test
    fun parsesCounts() {
        val backup = BackupManager.parse(valid)
        assertNotNull(backup)
        assertEquals(1, backup!!.counts.tasks)
        assertEquals(2, backup.counts.notes)
        assertEquals(2, backup.counts.branches)
        assertEquals(3, backup.counts.messages)
        assertEquals(2, backup.counts.runs)
        assertEquals(123L, backup.exportedAt)
    }

    @Test
    fun rejectsWrongFormat() {
        assertNull(BackupManager.parse(valid.replace("drug-backup", "other")))
    }

    @Test
    fun rejectsFutureVersion() {
        assertNull(BackupManager.parse(valid.replace("\"version\": 1", "\"version\": 99")))
    }

    @Test
    fun rejectsMissingRequiredSections() {
        assertNull(BackupManager.parse("""{"format":"drug-backup","version":1}"""))
        assertNull(
            BackupManager.parse(
                """{"format":"drug-backup","version":1,"notes":{"tasks":[]},"conversations":[],"runs":{"runs":[]}}"""
            )
        )
    }

    @Test
    fun rejectsNonObjectConversation() {
        assertNull(
            BackupManager.parse(
                """{"format":"drug-backup","version":1,"notes":{"tasks":[],"notes":[]},"conversations":[1],"runs":{"runs":[]}}"""
            )
        )
    }

    @Test
    fun emptyBackupHasZeroCounts() {
        val backup = BackupManager.parse(
            """{"format":"drug-backup","version":1,"notes":{"tasks":[],"notes":[]},"conversations":[],"runs":{"runs":[]}}"""
        )
        assertNotNull(backup)
        assertEquals(0, backup!!.counts.tasks)
        assertEquals(0, backup.counts.branches)
        assertEquals(0, backup.counts.messages)
        assertEquals(0, backup.counts.runs)
    }
}
