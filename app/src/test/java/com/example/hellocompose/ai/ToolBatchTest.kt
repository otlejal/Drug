package com.example.hellocompose.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolBatchTest {

    @Test
    fun runsIndependentCallsInParallel() = runBlocking {
        val started = System.currentTimeMillis()
        val result = ToolBatch.run(listOf(1, 2, 3), parallel = true) {
            delay(250)
            it * 2
        }
        val elapsed = System.currentTimeMillis() - started

        assertEquals(listOf(2, 4, 6), result)
        assertTrue("параллельно должно быть быстрее 750 мс, а было $elapsed", elapsed < 600)
    }

    @Test
    fun sequentialModeKeepsOrder() = runBlocking {
        val order = mutableListOf<Int>()
        val result = ToolBatch.run(listOf(1, 2, 3), parallel = false) {
            order += it
            it
        }

        assertEquals(listOf(1, 2, 3), result)
        assertEquals(listOf(1, 2, 3), order)
    }

    @Test
    fun parallelResultsKeepCallOrder() = runBlocking {
        val delays = listOf(120L, 10L, 60L)
        val result = ToolBatch.run(delays, parallel = true) { item ->
            delay(item)
            item
        }

        assertEquals(delays, result)
    }

    @Test
    fun singleCallIsNeverBatched() = runBlocking {
        val result = ToolBatch.run(listOf("one"), parallel = true) { it }
        assertEquals(listOf("one"), result)
    }

    @Test
    fun detectsSafeParallelCalls() {
        assertTrue(AgentRunner.parallelEligible("device_info", "allow"))
        assertTrue(AgentRunner.parallelEligible("list_tasks", "allow"))
        assertFalse("запись меняет состояние", AgentRunner.parallelEligible("add_task", "allow"))
        assertFalse("подтверждение требует диалога", AgentRunner.parallelEligible("fetch_url", "ask"))
        assertFalse("MCP держит одну сессию", AgentRunner.parallelEligible("mcp__srv__tool", "allow"))
        assertFalse("озвучка меняет UI", AgentRunner.parallelEligible("speak", "allow"))
        assertFalse("HTML меняет UI", AgentRunner.parallelEligible("show_html", "allow"))
    }
}
