package com.example.hellocompose.speech

import com.example.hellocompose.data.JarvisSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCatalogTest {

    @Test
    fun defaultEngineGoesFirstThenAlphabetical() {
        val engines = listOf(
            VoiceCatalog.Engine("com.google.android.tts", "Google", false),
            VoiceCatalog.Engine("com.github.olga_yakovleva.rhvoice.android", "RHVoice", false),
            VoiceCatalog.Engine("com.example.sherpa", "SherpaTTS", true)
        )
        val ordered = VoiceCatalog.order(engines, "com.example.sherpa")
        assertEquals("com.example.sherpa", ordered.first().id)
        assertEquals(
            listOf("com.google.android.tts", "com.github.olga_yakovleva.rhvoice.android"),
            ordered.drop(1).map { it.id }
        )
    }

    @Test
    fun unknownDefaultFallsBackToAlphabetical() {
        val engines = listOf(
            VoiceCatalog.Engine("b", "Бета", false),
            VoiceCatalog.Engine("a", "Альфа", false)
        )
        assertEquals(listOf("a", "b"), VoiceCatalog.order(engines, null).map { it.id })
        assertEquals(listOf("a", "b"), VoiceCatalog.order(engines, "missing").map { it.id })
    }

    @Test
    fun voiceLabelIncludesLanguageAndName() {
        assertEquals(
            "Русский · ru-ru-x-denis",
            VoiceCatalog.voiceLabel("ru-ru-x-denis", "Русский", network = false)
        )
    }

    @Test
    fun networkVoiceIsMarked() {
        assertEquals(
            "Русский · ru-ru-x-denis · сеть",
            VoiceCatalog.voiceLabel("ru-ru-x-denis", "Русский", network = true)
        )
    }

    @Test
    fun voiceLabelWithoutLanguageUsesName() {
        assertEquals("ru-ru-x-denis", VoiceCatalog.voiceLabel("ru-ru-x-denis", "", false))
    }

    @Test
    fun engineSettingDefaultsToSystemAndSurvivesCopy() {
        assertEquals("", JarvisSettings().ttsEngine)
        val changed = JarvisSettings().copy(ttsEngine = "com.example.sherpa", voiceName = "v")
        assertEquals("com.example.sherpa", changed.ttsEngine)
        assertEquals("v", changed.voiceName)
    }
}
