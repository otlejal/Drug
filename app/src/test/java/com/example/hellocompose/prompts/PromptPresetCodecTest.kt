package com.example.hellocompose.prompts

import com.example.hellocompose.data.JarvisSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptPresetCodecTest {

    @Test
    fun roundTripKeepsPresets() {
        val presets = listOf(
            PromptPreset(
                id = "1",
                name = "Разработчик",
                prompt = "Пиши код строго",
                emoji = "👨‍💻",
                updatedAt = 5L
            ),
            PromptPreset(id = "2", name = "Юрист", prompt = "Проверяй формулировки", updatedAt = 7L)
        )
        val decoded = PromptPresetCodec.decode(PromptPresetCodec.encode(presets))
        assertEquals(2, decoded.size)
        assertEquals("Разработчик", decoded[0].name)
        assertEquals("Пиши код строго", decoded[0].prompt)
        assertEquals("👨‍💻", decoded[0].emoji)
        assertEquals(5L, decoded[0].updatedAt)
        assertFalse(decoded[0].builtin)
    }

    @Test
    fun missingEmojiFallsBackToDefault() {
        val raw = """[{"id":"1","name":"Без смайлика","prompt":"Текст"}]"""
        assertEquals("🤖", PromptPresetCodec.decode(raw).first().emoji)
    }

    @Test
    fun skipsEntriesWithoutPrompt() {
        val raw = """[
            {"id":"1","name":"Пусто","prompt":"   "},
            {"id":"2","name":"Норм","prompt":"Текст"}
        ]"""
        val decoded = PromptPresetCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("Норм", decoded.first().name)
    }

    @Test
    fun blankNameFallsBack() {
        val raw = """[{"id":"1","name":" ","prompt":"Текст"}]"""
        assertEquals("Без названия", PromptPresetCodec.decode(raw).first().name)
    }

    @Test
    fun brokenJsonGivesEmptyList() {
        assertTrue(PromptPresetCodec.decode("not json").isEmpty())
    }

    @Test
    fun builtinPresetsAreAvailableWithoutStorage() {
        val ids = PromptPresetStore.all().filter { it.builtin }.map { it.id }
        assertTrue(ids.contains("builtin:friend"))
        assertTrue(ids.contains("builtin:critic"))
        assertTrue(ids.contains("builtin:brief"))
    }

    @Test
    fun mainPresetOverridesGlobalPrompt() {
        val settings = JarvisSettings(
            systemPrompt = "глобальный",
            promptPresetId = "builtin:critic"
        )
        val effective = PromptPresetStore.withPrompt(settings, null)
        assertEquals(
            PromptPresetStore.get("builtin:critic")!!.prompt,
            effective.systemPrompt
        )
    }

    @Test
    fun branchPresetOverridesMainPreset() {
        val settings = JarvisSettings(
            systemPrompt = "глобальный",
            promptPresetId = "builtin:critic"
        )
        val effective = PromptPresetStore.withPrompt(settings, "builtin:brief")
        assertEquals(PromptPresetStore.get("builtin:brief")!!.prompt, effective.systemPrompt)
    }

    @Test
    fun unknownPresetFallsBackToGlobalPrompt() {
        val settings = JarvisSettings(
            systemPrompt = "глобальный",
            promptPresetId = "нет-такого"
        )
        assertEquals("глобальный", PromptPresetStore.withPrompt(settings, null).systemPrompt)
        assertEquals(
            "глобальный",
            PromptPresetStore.withPrompt(settings, "тоже-нет").systemPrompt
        )
    }
}
