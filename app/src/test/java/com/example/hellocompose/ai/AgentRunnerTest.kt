package com.example.hellocompose.ai

import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.memory.MemoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AgentRunnerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        MemoryRepository.clear()
    }

    @After
    fun tearDown() {
        MemoryRepository.clear()
        server.shutdown()
    }

    private fun settings() = JarvisSettings(
        baseUrl = server.url("/").toString().trimEnd('/'),
        apiKey = "test-key",
        model = "deepseek-chat"
    )

    private fun toolCallResponse(name: String, args: String = "{}"): String =
        """{"choices":[{"message":{"role":"assistant","content":null,"tool_calls":[
            {"id":"call_1","type":"function","function":{"name":"$name","arguments":"$args"}}
        ]}}]}"""

    private fun multiToolCallResponse(first: String, second: String): String =
        """{"choices":[{"message":{"role":"assistant","content":null,"tool_calls":[
            {"id":"call_1","type":"function","function":{"name":"$first","arguments":"{}"}},
            {"id":"call_2","type":"function","function":{"name":"$second","arguments":"{}"}}
        ]}}]}"""

    private fun answerResponse(text: String): String =
        """{"choices":[{"message":{"role":"assistant","content":"$text"}}]}"""

    private fun answerWithUsage(
        text: String,
        prompt: Int = 10,
        completion: Int = 20
    ): String =
        """{"choices":[{"message":{"role":"assistant","content":"$text"}}],
            "usage":{"prompt_tokens":$prompt,"completion_tokens":$completion,
            "total_tokens":${prompt + completion}}}"""

    @Test
    fun runsToolAndReturnsAnswer() = runBlocking {
        server.enqueue(MockResponse().setBody(toolCallResponse("device_info")))
        server.enqueue(MockResponse().setBody(answerResponse("Готово")))

        val result = AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "какое у меня устройство"
        )

        assertEquals(AgentTrace.STATUS_DONE, result.status)
        assertEquals("Готово", result.text)
        assertTrue(result.steps.any { it.kind == AgentRunner.Step.Kind.TOOL && it.title == "device_info" })
        assertEquals(2, server.requestCount)

        val firstBody = server.takeRequest().body.readUtf8()
        val secondBody = server.takeRequest().body.readUtf8()
        assertTrue(firstBody.contains("\"tools\""))
        assertTrue(firstBody.contains("device_info"))
        // После вызова инструмента модель получает его результат.
        assertTrue(secondBody.contains("\"role\":\"tool\""))
    }

    @Test
    fun hidesNetworkToolsWhenDisabled() = runBlocking {
        server.enqueue(MockResponse().setBody(answerResponse("Ок")))

        val result = AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings().copy(securityAllowNetwork = false),
            question = "просто ответь"
        )

        assertEquals(AgentTrace.STATUS_DONE, result.status)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"write_file\""))
        assertTrue(!body.contains("\"fetch_url\""))
        assertTrue(!body.contains("\"ssh_exec\""))
        assertTrue(!body.contains("\"web_search\""))
    }

    @Test
    fun finalizesWhenStepBudgetRunsOut() = runBlocking {
        server.enqueue(MockResponse().setBody(toolCallResponse("device_info")))
        server.enqueue(MockResponse().setBody(toolCallResponse("device_info")))
        server.enqueue(MockResponse().setBody(answerResponse("Сделано частично")))

        val result = AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "делай много всего",
            budget = AgentRunner.Budget(maxSteps = 2, maxSeconds = 30, maxToolCalls = 10)
        )

        assertEquals(AgentTrace.STATUS_BUDGET, result.status)
        assertEquals("Сделано частично", result.text)
        assertEquals(3, server.requestCount)

        // Финальный запрос идёт без инструментов и просит отчёт.
        server.takeRequest()
        server.takeRequest()
        val finalBody = server.takeRequest().body.readUtf8()
        assertTrue(finalBody.contains("Исчерпан лимит"))
        assertTrue(!finalBody.contains("\"tools\""))
    }

    @Test
    fun cancelsInFlightRequest() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody(answerResponse("поздно"))
                .setBodyDelay(2, TimeUnit.SECONDS)
        )

        val job = launch(Dispatchers.IO) {
            AgentRunner.run(
                client = AiClient(FakeRepository(settings())),
                settings = settings(),
                question = "долгий запрос"
            )
        }
        delay(500)

        val started = System.currentTimeMillis()
        job.cancelAndJoin()
        val elapsed = System.currentTimeMillis() - started

        assertTrue("отмена заняла $elapsed мс", elapsed < 3_000)

        // Дать MockWebServer закончить отложенный ответ, иначе shutdown в tearDown зависает.
        delay(2_500)
    }

    @Test
    fun injectsMemoryAndAgentRulesIntoSystemPrompt() = runBlocking {
        MemoryRepository.add("живёт в Москве")
        server.enqueue(MockResponse().setBody(answerResponse("Хорошо")))

        AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "куда мне поехать"
        )

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("живёт в Москве"))
        assertTrue(body.contains("агент приложения"))
        assertTrue(body.contains("Правила работы"))
    }

    @Test
    fun executesMultipleToolCallsFromOneResponse() = runBlocking {
        server.enqueue(MockResponse().setBody(multiToolCallResponse("device_info", "list_facts")))
        server.enqueue(MockResponse().setBody(answerResponse("Оба готовы")))

        val result = AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "покажи устройство и факты"
        )

        assertEquals(AgentTrace.STATUS_DONE, result.status)
        assertEquals(2, result.steps.count { it.kind == AgentRunner.Step.Kind.TOOL })

        server.takeRequest()
        val secondBody = server.takeRequest().body.readUtf8()
        assertTrue(secondBody.contains("\"tool_call_id\":\"call_1\""))
        assertTrue(secondBody.contains("\"tool_call_id\":\"call_2\""))
    }

    @Test
    fun filtersToolsForSubagent() = runBlocking {
        server.enqueue(MockResponse().setBody(answerResponse("Готово")))

        AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "только факты",
            allowedTools = setOf("list_facts", "search_history"),
            source = "subagent",
            trackPending = false
        )

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"list_facts\""))
        assertTrue(body.contains("\"search_history\""))
        assertFalse("запись недоступна подзадаче", body.contains("\"add_task\""))
        assertFalse("сеть не входит в белый список", body.contains("\"web_search\""))
        assertFalse(body.contains("\"mcp__"))
    }

    @Test
    fun reportsTokenUsageAndGenerationTime() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody(answerWithUsage("Готово", prompt = 12, completion = 34))
                .setBodyDelay(80, TimeUnit.MILLISECONDS)
        )

        val result = AgentRunner.run(
            client = AiClient(FakeRepository(settings())),
            settings = settings(),
            question = "сколько токенов"
        )

        assertEquals(12, result.promptTokens)
        assertEquals(34, result.completionTokens)
        assertTrue("время генерации ${result.generationMs} мс", result.generationMs >= 50)
    }
}
