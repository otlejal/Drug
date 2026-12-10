package com.example.hellocompose.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentBudgetTest {

    @Test
    fun zeroMeansUnlimited() {
        assertEquals(Int.MAX_VALUE, AgentBudget.steps(0))
        assertEquals(Int.MAX_VALUE, AgentBudget.seconds(0))
        assertEquals(Int.MAX_VALUE, AgentBudget.toolCalls(0))
    }

    @Test
    fun negativeAlsoMeansUnlimited() {
        assertEquals(Int.MAX_VALUE, AgentBudget.steps(-5))
        assertEquals(Int.MAX_VALUE, AgentBudget.seconds(-1))
        assertEquals(Int.MAX_VALUE, AgentBudget.toolCalls(-10))
    }

    @Test
    fun valuesAreClampedToSaneRange() {
        assertEquals(1, AgentBudget.steps(1))
        assertEquals(8, AgentBudget.steps(8))
        assertEquals(1_000, AgentBudget.steps(10_000))
        assertEquals(10, AgentBudget.seconds(1))
        assertEquals(300, AgentBudget.seconds(300))
        assertEquals(86_400, AgentBudget.seconds(999_999))
        assertEquals(1, AgentBudget.toolCalls(1))
        assertEquals(12, AgentBudget.toolCalls(12))
        assertEquals(10_000, AgentBudget.toolCalls(999_999))
    }
}
