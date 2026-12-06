package com.example.hellocompose.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentTextTest {

    @Test
    fun decodesUtf8() {
        assertEquals("Привет, мир", DocumentText.decode("Привет, мир".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun decodesUtf16WithBom() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "Документ".toByteArray(Charsets.UTF_16LE)
        assertEquals("Документ", DocumentText.decode(bytes))
    }

    @Test
    fun fallsBackToWindows1251() {
        val bytes = byteArrayOf(
            0xCF.toByte(), 0xF0.toByte(), 0xE8.toByte(),
            0xE2.toByte(), 0xE5.toByte(), 0xF2.toByte()
        )
        assertEquals("Привет", DocumentText.decode(bytes))
    }

    @Test
    fun cleansAndTruncates() {
        val text = DocumentText.clean("a\r\n\r\n\r\n\r\nb", maxChars = 3)
        assertTrue(text.length <= 3)
        assertTrue(!text.contains("\r"))
    }
}
