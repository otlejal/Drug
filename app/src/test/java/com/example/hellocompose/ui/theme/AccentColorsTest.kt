package com.example.hellocompose.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccentColorsTest {

    @Test
    fun normalizesValidHex() {
        assertEquals("#3B5CF6", parseAccentHex("#3b5cf6"))
        assertEquals("#3B5CF6", parseAccentHex(" 3B5CF6 "))
        assertEquals("#000000", parseAccentHex("#000000"))
        assertEquals("#FFFFFF", parseAccentHex("ffffff"))
    }

    @Test
    fun rejectsInvalidHex() {
        assertNull(parseAccentHex(""))
        assertNull(parseAccentHex("#12345"))
        assertNull(parseAccentHex("#1234567"))
        assertNull(parseAccentHex("#GGGGGG"))
        assertNull(parseAccentHex("синий"))
        assertNull(parseAccentHex("##123456"))
    }

    @Test
    fun presetsAreAllValid() {
        AccentPresets.forEach { (hex, _) ->
            assertEquals(hex.uppercase(), parseAccentHex(hex))
        }
    }
}
