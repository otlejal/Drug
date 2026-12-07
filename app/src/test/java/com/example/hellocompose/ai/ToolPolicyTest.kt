package com.example.hellocompose.ai

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolPolicyTest {

    @After
    fun reset() {
        ToolPolicy.load("")
    }

    @Test
    fun mcpToolsAskByDefault() {
        ToolPolicy.load("")
        assertEquals("ask", ToolPolicy.mode("mcp__server__delete_everything"))
        assertEquals("ask", ToolPolicy.mode("update_agent_profile"))
        assertEquals("allow", ToolPolicy.mode("web_search"))
        assertEquals("allow", ToolPolicy.mode("write_file"))
    }

    @Test
    fun explicitChoiceOverridesDefault() {
        ToolPolicy.load("")
        ToolPolicy.set("mcp__server__read", "allow")
        ToolPolicy.set("mcp__server__write", "off")
        assertEquals("allow", ToolPolicy.mode("mcp__server__read"))
        assertEquals("off", ToolPolicy.mode("mcp__server__write"))
    }

    @Test
    fun loadRestoresSavedModes() {
        ToolPolicy.load("""{"mcp__s__tool":"off","web_search":"ask"}""")
        assertEquals("off", ToolPolicy.mode("mcp__s__tool"))
        assertEquals("ask", ToolPolicy.mode("web_search"))
        assertEquals("ask", ToolPolicy.mode("mcp__other__tool"))
    }
}
