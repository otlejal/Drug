package com.example.hellocompose.ai

import com.example.hellocompose.data.JarvisSettings
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class AiClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun settings() = JarvisSettings(
        baseUrl = server.url("/").toString().trimEnd('/'),
        apiKey = "test-key",
        model = "deepseek-chat"
    )

    @Test
    fun parsesAnswerFromOpenAiCompatibleResponse() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"choices":[{"message":{"role":"assistant","content":"Готов."}}]}"""
            )
        )

        val answer = AiClient(FakeRepository(settings())).ask("проверка")
        assertEquals("Готов.", answer)
    }

    @Test
    fun sendsModelAndSystemPrompt() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"choices":[{"message":{"content":"ok"}}]}""")
        )

        AiClient(FakeRepository(settings())).ask("вопрос")

        val request = server.takeRequest()
        assertEquals("/chat/completions", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"model\":\"deepseek-chat\""))
        assertTrue(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("вопрос"))
    }

    @Test(expected = IOException::class)
    fun throwsOnHttpError() {
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"bad key"}"""))
            AiClient(FakeRepository(settings())).ask("привет")
        }
    }

    @Test(expected = IOException::class)
    fun throwsWithoutApiKey() {
        runBlocking {
            AiClient(FakeRepository(settings().copy(apiKey = ""))).ask("привет")
        }
    }
}
