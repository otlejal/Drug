package com.example.hellocompose.memory

import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.data.JarvisSettings
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FactAutoCaptureTest {

    @Before
    fun resetMemory() {
        MemoryRepository.clear()
    }

    @Test
    fun parsesPlainJsonArray() {
        val facts = FactAutoCapture.parseFacts("""["живёт в Москве", "любит кофе"]""")
        assertEquals(listOf("живёт в Москве", "любит кофе"), facts)
    }

    @Test
    fun parsesJsonInsideCodeFence() {
        val raw = """
            Вот факты:
            ```json
            ["работает программистом"]
            ```
        """.trimIndent()
        assertEquals(listOf("работает программистом"), FactAutoCapture.parseFacts(raw))
    }

    @Test
    fun parsesLineListWhenModelIgnoresJson() {
        val raw = "- живёт в Москве\n- любит кофе"
        assertEquals(
            listOf("живёт в Москве", "любит кофе"),
            FactAutoCapture.parseFacts(raw)
        )
    }

    @Test
    fun dropsSecretsAndQuestions() {
        assertNull(FactAutoCapture.cleanFact("api_key: sk-1234567890abcdef"))
        assertNull(FactAutoCapture.cleanFact("пароль: qwerty"))
        assertNull(FactAutoCapture.cleanFact("Как дела?"))
        assertNull(FactAutoCapture.cleanFact("нет"))
        assertEquals("живёт в Москве", FactAutoCapture.cleanFact("- \"живёт в Москве\""))
    }

    @Test
    fun ignoresDuplicatesWithDifferentCaseAndPunctuation() {
        val first = FactAutoCapture.save(listOf("живёт в Москве"))
        assertEquals(1, first.size)

        val second = FactAutoCapture.save(listOf("Живёт в Москве!", "  живёт   в москве "))
        assertTrue(second.isEmpty())
        assertEquals(1, MemoryRepository.facts.value.size)
    }

    @Test
    fun truncatesLongFacts() {
        val long = "а".repeat(500)
        assertNull(FactAutoCapture.cleanFact(long))
    }

    @Test
    fun normalizeUnifiesYoAndSymbols() {
        assertEquals(
            FactAutoCapture.normalize("Живёт в Москве!"),
            FactAutoCapture.normalize("живет в москве")
        )
    }

    @Test
    fun capturesFactsFromModelResponse() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """{"choices":[{"message":{"content":"[\"живёт в Москве\"]"}}]}"""
                )
            )
            val settings = JarvisSettings(
                baseUrl = server.url("/").toString().trimEnd('/'),
                apiKey = "test-key",
                model = "deepseek-chat",
                memoryAutoCapture = true
            )

            val added = FactAutoCapture.capture(
                AiClient(),
                settings,
                "я живу в Москве",
                "Понял, вы живёте в Москве."
            )

            assertEquals(listOf("живёт в Москве"), added.map { it.text })
            assertTrue(MemoryRepository.facts.value.any { it.text == "живёт в Москве" })
            assertTrue(server.takeRequest().body.readUtf8().contains("долговременные факты"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun disabledSettingSkipsRequest() = runBlocking {
        val added = FactAutoCapture.capture(
            AiClient(),
            JarvisSettings(memoryAutoCapture = false, apiKey = "test-key"),
            "я живу в Москве",
            "Понял, вы живёте в Москве."
        )
        assertTrue(added.isEmpty())
    }
}
