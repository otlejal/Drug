package com.example.hellocompose.ai

import com.example.hellocompose.data.AgentProfile
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.withAgentProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPromptTest {

    private fun settings(profile: AgentProfile = AgentProfile.DEFAULT): JarvisSettings =
        JarvisSettings(
            systemPrompt = "Ты — тестовый ассистент.",
            model = "deepseek-chat"
        ).withAgentProfile(profile)

    @Test
    fun defaultProfileUsesVyFullHtmlAndCriticalClarification() {
        val prompt = AgentPrompt.build(settings(), channel = "chat")

        assertTrue(prompt.contains("Ты — тестовый ассистент."))
        assertTrue(prompt.contains("на «вы»"))
        assertTrue(prompt.contains("полная"))
        assertTrue(prompt.contains("всегда оформляй сводку"))
        assertTrue(prompt.contains("только если без уточнения"))
        assertFalse(prompt.contains("Примеры поведения"))
    }

    @Test
    fun customProfileChangesPreferencesAndExamples() {
        val profile = AgentProfile(
            address = "ty",
            answerLength = "short",
            htmlSummaries = "off",
            clarify = "always",
            useExamples = true,
            extraInstructions = "Не используй слово «очевидно»."
        )
        val prompt = AgentPrompt.build(settings(profile), channel = "voice")

        assertTrue(prompt.contains("на «ты»"))
        assertTrue(prompt.contains("краткая"))
        assertTrue(prompt.contains("не использовать"))
        assertTrue(prompt.contains("спрашивай при любой неоднозначности"))
        assertTrue(prompt.contains("Примеры поведения"))
        assertTrue(prompt.contains("Не используй слово «очевидно»."))
        assertTrue(prompt.contains("Сейчас голосовой запрос"))
    }

    @Test
    fun fixedRulesComeAfterExtraInstructions() {
        val prompt = AgentPrompt.build(
            settings(AgentProfile.DEFAULT.copy(extraInstructions = "СОВЕРШЕННО СЕКРЕТНО")),
            channel = "schedule"
        )
        val extra = prompt.indexOf("СОВЕРШЕННО СЕКРЕТНО")
        val rules = prompt.indexOf("Правила работы (обязательны)")
        assertTrue(extra >= 0)
        assertTrue(rules > extra)
        assertTrue(prompt.contains("фоновый запуск"))
    }
}
