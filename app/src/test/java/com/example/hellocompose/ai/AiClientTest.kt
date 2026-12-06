package com.example.hellocompose.ai

import com.example.hellocompose.data.JarvisSettings
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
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

    private fun messages(): JSONArray = JSONArray().put(
        JSONObject().put("role", "user").put("content", "привет")
    )

    @Test
    fun streamsContentAndUsage() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"При\"}}]}\n\n" +
                        "data: {\"choices\":[{\"delta\":{\"content\":\"вет\"}}]}\n\n" +
                        "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":10," +
                        "\"completion_tokens\":2,\"total_tokens\":12}}\n\n" +
                        "data: [DONE]\n\n"
                )
        )

        val client = AiClient(FakeRepository(settings()))
        val deltas = mutableListOf<String>()
        val result = client.chatStream(settings(), messages()) { deltas += it }

        assertEquals(listOf("При", "вет"), deltas)
        assertEquals("Привет", client.firstMessage(result).optString("content"))
        assertEquals(12, result.optJSONObject("usage")?.optInt("total_tokens"))
    }

    @Test
    fun assemblesStreamedToolCalls() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
                    data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"web_search","arguments":"{\"query\":"}}]}}]}

                    data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"android\"}"}}]}}]}

                    data: [DONE]

                    """.trimIndent()
                )
        )

        val client = AiClient(FakeRepository(settings()))
        val result = client.chatStream(settings(), messages()) { }
        val call = client.firstMessage(result)
            .optJSONArray("tool_calls")
            ?.getJSONObject(0)

        assertEquals("call_1", call?.optString("id"))
        assertEquals("web_search", call?.optJSONObject("function")?.optString("name"))
        assertEquals(
            "{\"query\":\"android\"}",
            call?.optJSONObject("function")?.optString("arguments")
        )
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
