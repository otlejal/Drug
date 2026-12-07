package com.example.hellocompose.runs

import org.junit.Assert.assertEquals
import org.junit.Test

class RunRecordTest {

    private fun record(
        prompt: Int = 0,
        completion: Int = 0,
        reported: Boolean = true,
        steps: List<RunStep> = emptyList()
    ) = RunRecord(
        goal = "проверка",
        status = "DONE",
        startedAt = 1_000L,
        finishedAt = 3_500L,
        promptTokens = prompt,
        completionTokens = completion,
        totalTokens = prompt + completion,
        usageReported = reported,
        steps = steps
    )

    @Test
    fun computesCostFromMillionTokenRates() {
        val run = record(prompt = 1_000_000, completion = 1_000_000)
        assertEquals(1.50, run.costUsd(0.30, 1.20), 0.000001)
    }

    @Test
    fun costIsZeroWhenUsageWasNotReported() {
        val run = record(prompt = 5_000, completion = 1_000, reported = false)
        assertEquals(0.0, run.costUsd(0.30, 1.20), 0.000001)
    }

    @Test
    fun usesModelPriceStoredInRun() {
        val run = record(prompt = 1_000_000, completion = 1_000_000).copy(
            inputPricePerMillion = "3.00",
            outputPricePerMillion = "15.00"
        )
        assertEquals(18.0, run.costUsd(0.30, 1.20), 0.000001)
    }

    @Test
    fun countsToolCallsAndFailedSteps() {
        val run = record(
            steps = listOf(
                RunStep("GOAL", "Цель", "", "", 0, true),
                RunStep("TOOL", "web_search", "ok", "{}", 120, true),
                RunStep("TOOL", "fetch_url", "Ошибка: timeout", "{}", 300, false)
            )
        )
        assertEquals(2, run.toolCalls)
        assertEquals(1, run.failedSteps)
        assertEquals(2_500L, run.durationMs)
    }
}
