package com.example.hellocompose.ai

import com.example.hellocompose.data.AiModel
import com.example.hellocompose.data.AiProtocol
import com.example.hellocompose.data.AiProvider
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

    @Test
    fun retriesRateLimitThenSucceeds() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(429).setHeader("Retry-After", "0")
                .setBody("""{"error":"rate limit"}""")
        )
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"готов"}}]}"""))

        val client = AiClient(FakeRepository(settings()), retryDelaysMs = longArrayOf(1, 1, 1))
        val answer = client.ask("привет")

        assertEquals("готов", answer)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun retriesServerErrorThenSucceeds() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"overloaded"}"""))
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"ok"}}]}"""))

        val client = AiClient(FakeRepository(settings()), retryDelaysMs = longArrayOf(1, 1, 1))
        assertEquals("ok", client.ask("привет"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun givesUpAfterRetries() = runBlocking {
        repeat(4) {
            server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"boom"}"""))
        }
        val client = AiClient(FakeRepository(settings()), retryDelaysMs = longArrayOf(1, 1, 1))
        val error = runCatching { client.ask("привет") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun doesNotRetryUnauthorized() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"bad key"}"""))
        val client = AiClient(FakeRepository(settings()), retryDelaysMs = longArrayOf(1, 1, 1))
        runCatching { client.ask("привет") }
        assertEquals(1, server.requestCount)
    }

    private fun anthropicSettings() = JarvisSettings(
        providers = listOf(
            AiProvider(
                id = "anthropic",
                name = "Anthropic",
                protocol = AiProtocol.ANTHROPIC,
                baseUrl = server.url("/").toString().trimEnd('/'),
                apiKey = "anthropic-key",
                models = listOf(AiModel("claude-sonnet-4-5", "Sonnet", "3.00", "15.00"))
            )
        ),
        activeProviderId = "anthropic",
        activeModel = "claude-sonnet-4-5"
    )

    @Test
    fun anthropicSendsMessagesApiRequest() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"content":[{"type":"text","text":"Готов."}],
                   "usage":{"input_tokens":5,"output_tokens":2}}"""
            )
        )

        val answer = AiClient(FakeRepository(anthropicSettings())).ask("проверка")

        assertEquals("Готов.", answer)
        val request = server.takeRequest()
        assertEquals("/v1/messages", request.path)
        assertEquals("anthropic-key", request.getHeader("x-api-key"))
        assertEquals("2023-06-01", request.getHeader("anthropic-version"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"model\":\"claude-sonnet-4-5\""))
        assertTrue(body.contains("\"system\""))
        assertTrue(body.contains("\"messages\""))
    }

    @Test
    fun anthropicParsesToolUse() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"content":[{"type":"tool_use","id":"toolu_1","name":"web_search",
                   "input":{"query":"android"}}],
                   "usage":{"input_tokens":8,"output_tokens":4}}"""
            )
        )

        val client = AiClient(FakeRepository(anthropicSettings()))
        val result = client.chat(anthropicSettings(), messages())
        val call = client.firstMessage(result).optJSONArray("tool_calls")?.getJSONObject(0)

        assertEquals("toolu_1", call?.optString("id"))
        assertEquals("web_search", call?.optJSONObject("function")?.optString("name"))
        assertEquals(
            "{\"query\":\"android\"}",
            call?.optJSONObject("function")?.optString("arguments")
        )
        assertEquals(12, result.optJSONObject("usage")?.optInt("total_tokens"))
    }

    @Test
    fun anthropicStreamsTextAndUsage() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
                    event: message_start
                    data: {"type":"message_start","message":{"usage":{"input_tokens":9}}}

                    event: content_block_start
                    data: {"type":"content_block_start","index":0,"content_block":{"type":"text"}}

                    event: content_block_delta
                    data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"При"}}

                    event: content_block_delta
                    data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"вет"}}

                    event: message_delta
                    data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":2}}

                    event: message_stop
                    data: {"type":"message_stop"}

                    """.trimIndent()
                )
        )

        val client = AiClient(FakeRepository(anthropicSettings()))
        val deltas = mutableListOf<String>()
        val result = client.chatStream(anthropicSettings(), messages()) { deltas += it }

        assertEquals(listOf("При", "вет"), deltas)
        assertEquals("Привет", client.firstMessage(result).optString("content"))
        assertEquals(11, result.optJSONObject("usage")?.optInt("total_tokens"))
    }

    @Test
    fun anthropicStreamAssemblesToolInput() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
                    data: {"type":"message_start","message":{"usage":{"input_tokens":3}}}

                    data: {"type":"content_block_start","index":0,"content_block":{"type":"tool_use","id":"toolu_2","name":"web_search"}}

                    data: {"type":"content_block_delta","index":0,"delta":{"type":"input_json_delta","partial_json":"{\"query\":"}}

                    data: {"type":"content_block_delta","index":0,"delta":{"type":"input_json_delta","partial_json":"\"android\"}"}}

                    data: {"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":6}}

                    data: {"type":"message_stop"}

                    """.trimIndent()
                )
        )

        val client = AiClient(FakeRepository(anthropicSettings()))
        val result = client.chatStream(anthropicSettings(), messages()) { }
        val call = client.firstMessage(result).optJSONArray("tool_calls")?.getJSONObject(0)

        assertEquals("toolu_2", call?.optString("id"))
        assertEquals("web_search", call?.optJSONObject("function")?.optString("name"))
        assertEquals(
            "{\"query\":\"android\"}",
            call?.optJSONObject("function")?.optString("arguments")
        )
    }
}
