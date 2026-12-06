package com.example.hellocompose.ai

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentTraceTest {

    @After
    fun tearDown() {
        AgentTrace.clearAll()
    }

    @Test
    fun accumulatesStreamingTextAndClearsIt() {
        AgentTrace.start("branch", "цель")
        AgentTrace.appendStream("branch", "При")
        AgentTrace.appendStream("branch", "вет")
        assertEquals("Привет", AgentTrace.runs.value["branch"]?.streamText)

        AgentTrace.clearStream("branch")
        assertEquals("", AgentTrace.runs.value["branch"]?.streamText)
    }

    @Test
    fun ignoresStreamAfterFinish() {
        AgentTrace.start("branch", "цель")
        AgentTrace.finish("branch", AgentTrace.STATUS_DONE, "готово")
        AgentTrace.appendStream("branch", "ещё")

        assertEquals("", AgentTrace.runs.value["branch"]?.streamText)
        assertEquals(AgentTrace.STATUS_DONE, AgentTrace.runs.value["branch"]?.status)
    }
}
