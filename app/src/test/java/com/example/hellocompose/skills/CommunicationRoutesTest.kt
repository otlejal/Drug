package com.example.hellocompose.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationRoutesTest {

    @Test
    fun detectsPhoneNumbersAndNames() {
        assertTrue(CommunicationRoutes.looksLikePhoneNumber("+7 (999) 123-45-67"))
        assertTrue(CommunicationRoutes.looksLikePhoneNumber("112"))
        assertFalse(CommunicationRoutes.looksLikePhoneNumber("Анна"))
        assertFalse(CommunicationRoutes.looksLikePhoneNumber(""))
    }

    @Test
    fun normalizesNumberKeepingPlus() {
        assertEquals("+79991234567", CommunicationRoutes.normalizeNumber("+7 (999) 123-45-67"))
        assertEquals("89991234567", CommunicationRoutes.normalizeNumber("8 999 123-45-67"))
        assertEquals("112", CommunicationRoutes.normalizeNumber("112"))
    }

    @Test
    fun buildsTelAndSmsUris() {
        assertEquals("tel:+79991234567", CommunicationRoutes.telUri("+7 999 123-45-67"))
        assertEquals("smsto:+79991234567", CommunicationRoutes.smsUri("+7 999 123-45-67"))
    }

    @Test
    fun numberMatchesIgnoresFormattingAndCountryCode() {
        assertTrue(CommunicationRoutes.numberMatches("3238188232", "+1 323-818-8232"))
        assertTrue(CommunicationRoutes.numberMatches("+1 323 818 8232", "+1 323-818-8232"))
        assertTrue(CommunicationRoutes.numberMatches("3238188232", "13238188232"))
        assertFalse(CommunicationRoutes.numberMatches("3238188232", "+7 999 123-45-67"))
        assertFalse(CommunicationRoutes.numberMatches("12", "+1 323-818-8232"))
    }

    @Test
    fun calendarEndDefaultsToHour() {
        val start = 1_800_000_000_000L
        assertEquals(start + 3_600_000L, CalendarTimes.endOrHour(start, null))
        assertEquals(start + 3_600_000L, CalendarTimes.endOrHour(start, start))
        assertEquals(start + 7_200_000L, CalendarTimes.endOrHour(start, start + 7_200_000L))
    }
}
