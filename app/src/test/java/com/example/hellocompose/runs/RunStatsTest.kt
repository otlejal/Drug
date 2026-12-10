package com.example.hellocompose.runs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunStatsTest {

    private fun run(
        id: String,
        status: String,
        error: String = "",
        steps: List<RunStep> = emptyList()
    ) = RunRecord(
        id = id,
        goal = "цель",
        status = status,
        startedAt = 0L,
        finishedAt = 0L,
        error = error,
        steps = steps
    )

    private fun tool(title: String, ok: Boolean) = RunStep(
        kind = "TOOL",
        title = title,
        detail = "",
        args = "",
        durationMs = 0L,
        ok = ok
    )

    @Test
    fun countsStatusesAndRates() {
        val stats = RunStats.compute(
            listOf(
                run("1", "DONE"),
                run("2", "DONE"),
                run("3", "FAILED"),
                run("4", "BUDGET"),
                run("5", "CANCELLED")
            )
        )
        assertEquals(5, stats.total)
        assertEquals(2, stats.done)
        assertEquals(1, stats.failed)
        assertEquals(0.4, stats.successRate, 0.0001)
        assertEquals(0.4, stats.problemRate, 0.0001)
        assertTrue(stats.hasProblems)
    }

    @Test
    fun groupsFailingTools() {
        val stats = RunStats.compute(
            listOf(
                run(
                    "1", "FAILED", steps = listOf(
                        tool("web_search", ok = false),
                        tool("read_file", ok = true)
                    )
                ),
                run("2", "FAILED", steps = listOf(tool("web_search", ok = false))),
                run("3", "DONE", steps = listOf(tool("web_search", ok = true)))
            )
        )
        assertEquals(2, stats.failedSteps)
        assertEquals(listOf(ToolFailure("web_search", 2)), stats.toolFailures)
    }

    @Test
    fun groupsRepeatedErrors() {
        val stats = RunStats.compute(
            listOf(
                run("1", "FAILED", error = "HTTP 500"),
                run("2", "FAILED", error = "HTTP 500"),
                run("3", "FAILED", error = "Таймаут"),
                run("4", "FAILED", error = "")
            )
        )
        assertEquals("HTTP 500", stats.errors.first().message)
        assertEquals(2, stats.errors.first().count)
        assertTrue(stats.errors.any { it.message == "Ошибка без текста" })
    }

    @Test
    fun failedStepBecomesErrorWhenTextIsMissing() {
        val stats = RunStats.compute(
            listOf(run("1", "FAILED", steps = listOf(tool("ssh_exec", ok = false))))
        )
        assertEquals("Инструмент: ssh_exec", stats.errors.first().message)
    }

    @Test
    fun emptyJournalIsNeutral() {
        val stats = RunStats.compute(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.successRate, 0.0001)
        assertFalse(stats.hasProblems)
    }
}
