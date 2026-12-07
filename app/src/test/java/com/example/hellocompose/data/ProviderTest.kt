package com.example.hellocompose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderTest {

    @Test
    fun encodesAndDecodesProviders() {
        val provider = AiProvider(
            id = "p1",
            name = "Anthropic",
            protocol = AiProtocol.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "secret",
            models = listOf(
                AiModel("claude-sonnet-4-5", "Sonnet", "3.00", "15.00"),
                AiModel("claude-haiku-4-5", "", "1.00", "5.00")
            )
        )

        val decoded = AiProviderCodec.decode(AiProviderCodec.encode(listOf(provider)))

        assertEquals(1, decoded.size)
        assertEquals("p1", decoded[0].id)
        assertEquals(AiProtocol.ANTHROPIC, decoded[0].protocol)
        assertEquals("secret", decoded[0].apiKey)
        assertEquals(2, decoded[0].models.size)
        assertEquals("Sonnet", decoded[0].models[0].title)
        assertEquals("claude-haiku-4-5", decoded[0].models[1].title)
    }

    @Test
    fun brokenJsonGivesEmptyList() {
        assertTrue(AiProviderCodec.decode("not json").isEmpty())
        assertTrue(AiProviderCodec.decode("").isEmpty())
    }

    @Test
    fun legacySettingsResolveToSingleProvider() {
        val settings = JarvisSettings(
            baseUrl = "https://api.deepseek.com",
            apiKey = "sk-old",
            model = "deepseek-chat"
        )

        assertEquals("DeepSeek", settings.resolvedProvider.name)
        assertEquals("deepseek-chat", settings.resolvedModelId)
        assertEquals("sk-old", settings.resolvedApiKey)
    }

    @Test
    fun selectionOverridesProviderWithoutChangingGlobal() {
        val settings = JarvisSettings(
            providers = listOf(
                ProviderPresets.openAi.copy(apiKey = "openai-key"),
                ProviderPresets.anthropic.copy(apiKey = "anthropic-key")
            ),
            activeProviderId = "openai",
            activeModel = "gpt-4o"
        )

        val branch = settings.forSelection("anthropic", "claude-haiku-4-5")

        assertEquals("Anthropic", branch.resolvedProvider.name)
        assertEquals("claude-haiku-4-5", branch.resolvedModelId)
        assertEquals("anthropic-key", branch.resolvedApiKey)
        // Глобальные настройки не меняются.
        assertEquals("OpenAI", settings.resolvedProvider.name)
        assertEquals("gpt-4o", settings.resolvedModelId)
    }

    @Test
    fun unknownSelectionFallsBackToActiveProvider() {
        val settings = JarvisSettings(
            providers = listOf(ProviderPresets.openAi.copy(apiKey = "k")),
            activeProviderId = "openai",
            activeModel = "gpt-4o-mini"
        )

        val branch = settings.forSelection("missing", "missing-model")

        assertEquals("openai", branch.resolvedProviderId)
        assertEquals("gpt-4o-mini", branch.resolvedModelId)
    }

    @Test
    fun modelPriceFallsBackToGeneralTariff() {
        val model = AiModel("m", inputPrice = "", outputPrice = "2.0")
        assertEquals(0.3, model.inputPriceOr(0.3), 0.0001)
        assertEquals(2.0, model.outputPriceOr(9.0), 0.0001)
    }

    @Test
    fun presetAnthropicUsesAnthropicProtocol() {
        assertEquals(AiProtocol.ANTHROPIC, ProviderPresets.anthropic.protocol)
        assertNull(ProviderPresets.anthropic.model("missing"))
    }
}
