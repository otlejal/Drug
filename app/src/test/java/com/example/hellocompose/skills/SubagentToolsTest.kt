package com.example.hellocompose.skills

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubagentToolsTest {

    @Test
    fun defaultsToSafeTools() {
        assertEquals(SubagentTools.SAFE, SubagentTools.select(null))
        assertEquals(SubagentTools.SAFE, SubagentTools.select(JSONArray()))
    }

    @Test
    fun intersectsRequestedToolsWithSafeList() {
        val requested = JSONArray()
            .put("list_tasks")
            .put("add_task")
            .put("fetch_url")
            .put("ssh_exec")
            .put("run_subagent")
        val selected = SubagentTools.select(requested)
        assertEquals(setOf("list_tasks", "fetch_url"), selected)
    }

    @Test
    fun fallsBackToSafeListWhenNothingAllowed() {
        val requested = JSONArray().put("add_task").put("unknown")
        assertEquals(SubagentTools.SAFE, SubagentTools.select(requested))
    }

    @Test
    fun blocksNestedSubagents() {
        assertTrue(SubagentGuard.enter())
        assertFalse("вложенная подзадача запрещена", SubagentGuard.enter())
        SubagentGuard.exit()
        assertTrue("после выхода снова можно", SubagentGuard.enter())
        SubagentGuard.exit()
    }
}
