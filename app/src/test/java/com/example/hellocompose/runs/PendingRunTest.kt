package com.example.hellocompose.runs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingRunTest {

    private val pending = PendingRun(
        id = "run-1",
        goal = "Собери отчёт по задачам",
        branchId = "branch-7",
        startedAt = 1_700_000_000_000L,
        source = "chat",
        provider = "DeepSeek",
        model = "deepseek-chat",
        steps = listOf(
            RunStep(
                kind = "TOOL",
                title = "list_tasks",
                detail = "3 задачи",
                args = "{}",
                durationMs = 42,
                ok = true,
                links = listOf("https://example.com")
            ),
            RunStep(
                kind = "PLAN",
                title = "Мысль",
                detail = "Сделаю сводку",
                args = "",
                durationMs = 0,
                ok = true
            )
        )
    )

    @Test
    fun roundTripsThroughJson() {
        val decoded = PendingRunStore.decode(PendingRunStore.encode(pending))

        assertEquals(pending, decoded)
        assertEquals(2, decoded?.steps?.size)
        assertEquals(listOf("https://example.com"), decoded?.steps?.first()?.links)
    }

    @Test
    fun keepsNullBranch() {
        val decoded = PendingRunStore.decode(
            PendingRunStore.encode(pending.copy(branchId = null))
        )
        assertNull(decoded?.branchId)
        assertEquals("voice", decoded?.copy(source = "voice")?.source)
    }

    @Test
    fun rejectsBrokenJson() {
        assertNull(PendingRunStore.decode(""))
        assertNull(PendingRunStore.decode("not json"))
        assertNull(PendingRunStore.decode("""{"goal":"без id"}"""))
        assertNull(PendingRunStore.decode("""{"id":"x","goal":""}"""))
    }

    @Test
    fun keepsStepsForResume() {
        val raw = PendingRunStore.encode(pending)
        assertTrue(raw.contains("list_tasks"))
        val decoded = PendingRunStore.decode(raw)
        assertTrue(decoded!!.steps.any { it.kind == "TOOL" && it.title == "list_tasks" })
    }
}
