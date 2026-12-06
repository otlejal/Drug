package com.example.hellocompose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentProfileTest {

    @Test
    fun defaultProfileMatchesAgreedBehavior() {
        val profile = AgentProfile.DEFAULT
        assertEquals("vy", profile.address)
        assertEquals("full", profile.answerLength)
        assertEquals("always", profile.htmlSummaries)
        assertEquals("critical", profile.clarify)
        assertFalse(profile.useExamples)
    }

    @Test
    fun jsonRoundTrip() {
        val profile = AgentProfile(
            address = "ty",
            answerLength = "short",
            htmlSummaries = "on_request",
            clarify = "always",
            useExamples = true,
            extraInstructions = "Будь короче."
        )
        assertEquals(profile, AgentProfile.fromJson(profile.toJson()))
    }

    @Test
    fun invalidValuesFallBackToDefaults() {
        val profile = AgentProfile.fromJson(
            """{"address":"xx","answerLength":"huge","htmlSummaries":"bad",
               "clarify":"sometimes","useExamples":true}"""
        )
        assertEquals("vy", profile.address)
        assertEquals("full", profile.answerLength)
        assertEquals("always", profile.htmlSummaries)
        assertEquals("critical", profile.clarify)
        assertTrue(profile.useExamples)
    }

    @Test
    fun settingsExtensionUpdatesJson() {
        val settings = JarvisSettings().withAgentProfile(AgentProfile(address = "ty"))
        assertEquals("ty", settings.agentProfile().address)
        assertEquals("full", settings.agentProfile().answerLength)
    }
}
