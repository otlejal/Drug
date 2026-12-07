package com.example.hellocompose.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneFilesPathTest {

    @Test
    fun splitsRelativeAndAbsolutePaths() {
        assertEquals(listOf("Documents", "report.md"), PhoneFiles.splitPath("Documents/report.md"))
        assertEquals(listOf("Documents", "report.md"), PhoneFiles.splitPath("/Documents/report.md"))
        assertEquals(emptyList<String>(), PhoneFiles.splitPath(""))
        assertEquals(emptyList<String>(), PhoneFiles.splitPath("/"))
    }

    @Test
    fun rejectsTraversalAndJunk() {
        assertNull(PhoneFiles.splitPath("../secret"))
        assertNull(PhoneFiles.splitPath("Documents/../../etc/passwd"))
        assertNull(PhoneFiles.splitPath("Documents/./file"))
        assertNull(PhoneFiles.splitPath("a/".repeat(40) + "file"))
    }

    @Test
    fun joinsPaths() {
        assertEquals("Documents/report.md", PhoneFiles.joinPath("Documents", "report.md"))
        assertEquals("report.md", PhoneFiles.joinPath("", "report.md"))
        assertEquals("report.md", PhoneFiles.joinPath("/", "report.md"))
    }
}
