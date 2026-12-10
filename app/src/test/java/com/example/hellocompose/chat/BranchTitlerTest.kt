package com.example.hellocompose.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchTitlerTest {

    @Test
    fun stripsQuotesPrefixAndTrailingPunctuation() {
        assertEquals(
            "Покупка билетов в Сочи",
            BranchTitler.clean("«Покупка билетов в Сочи». ")
        )
        assertEquals(
            "Настройка сервера",
            BranchTitler.clean("Тема: Настройка сервера")
        )
        assertEquals(
            "Планирование отпуска",
            BranchTitler.clean("название — Планирование отпуска")
        )
    }

    @Test
    fun limitsWordsAndLength() {
        val long = "один два три четыре пять шесть семь восемь девять десять"
        assertEquals("один два три четыре пять шесть", BranchTitler.clean(long))
        assertTrue(BranchTitler.clean("а".repeat(120)).length <= BranchTitler.MAX_TITLE)
    }

    @Test
    fun takesFirstLineOnly() {
        assertEquals("Короткая тема", BranchTitler.clean("Короткая тема\nвторая строка"))
    }

    @Test
    fun blankGivesEmpty() {
        assertEquals("", BranchTitler.clean("   "))
        assertEquals("", BranchTitler.clean("..."))
    }
}
