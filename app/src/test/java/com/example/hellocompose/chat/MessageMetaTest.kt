package com.example.hellocompose.chat

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class MessageMetaTest {

    private fun ts(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private val now = ts(2026, Calendar.DECEMBER, 8, 20, 0)

    private fun message(
        ts: Long,
        completionTokens: Int = 0,
        generationMs: Long = 0L
    ) = ChatMessage(
        role = "assistant",
        text = "ответ",
        imagePath = null,
        ts = ts,
        completionTokens = completionTokens,
        generationMs = generationMs
    )

    @Test
    fun formatsTodayTime() {
        assertEquals(
            "18:42",
            MessageMeta.time(ts(2026, Calendar.DECEMBER, 8, 18, 42), now)
        )
    }

    @Test
    fun formatsYesterdayAndOlder() {
        assertEquals(
            "вчера 18:42",
            MessageMeta.time(ts(2026, Calendar.DECEMBER, 7, 18, 42), now)
        )
        assertEquals(
            "05.12 18:42",
            MessageMeta.time(ts(2026, Calendar.DECEMBER, 5, 18, 42), now)
        )
    }

    @Test
    fun buildsFullLineWithTokensAndSpeed() {
        val line = MessageMeta.line(
            message(ts(2026, Calendar.DECEMBER, 8, 18, 42), 142, 8_400),
            now
        )
        assertEquals("18:42 · 142 ток · 8,4 с · 17 ток/с", line)
    }

    @Test
    fun hidesTokensWithoutUsage() {
        val line = MessageMeta.line(
            message(ts(2026, Calendar.DECEMBER, 8, 18, 42), 0, 8_400),
            now
        )
        assertEquals("18:42 · 8,4 с", line)
    }

    @Test
    fun showsOnlyTimeWithoutGeneration() {
        val line = MessageMeta.line(
            message(ts(2026, Calendar.DECEMBER, 8, 18, 42)),
            now
        )
        assertEquals("18:42", line)
    }

    @Test
    fun groupsThousandsWithNbsp() {
        assertEquals("1\u00A0234", MessageMeta.tokens(1_234))
    }
}
