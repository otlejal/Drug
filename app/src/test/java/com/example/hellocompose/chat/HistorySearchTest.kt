package com.example.hellocompose.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySearchTest {

    private val now = 1_800_000_000_000L

    private fun doc(
        id: String,
        title: String,
        text: String,
        ts: Long = now - 86_400_000L,
        role: String = "user"
    ) = HistorySearch.Doc(id, title, role, ts, text)

    @Test
    fun findsExactMessage() {
        val hits = HistorySearch.search(
            "отпуск",
            listOf(
                doc("a", "Планы", "Планирую отпуск в Сочи в июне"),
                doc("b", "Работа", "Созвон с клиентом завтра")
            ),
            now
        )
        assertEquals(1, hits.size)
        assertEquals("a", hits.first().branchId)
        assertTrue(hits.first().snippet.contains("отпуск"))
    }

    @Test
    fun findsSynonymForTasks() {
        val hits = HistorySearch.search(
            "дела",
            listOf(
                doc("a", "Утро", "Не забыть задачи на завтра: отчёт и звонок"),
                doc("b", "Кино", "Посмотреть новый фильм")
            ),
            now
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("a", hits.first().branchId)
    }

    @Test
    fun findsByStemAndSynonymForReminders() {
        val hits = HistorySearch.search(
            "напоминания",
            listOf(
                doc("a", "Вечер", "Напомни позвонить маме в 19:00"),
                doc("b", "Покупки", "Купить молоко и хлеб")
            ),
            now
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("a", hits.first().branchId)
    }

    @Test
    fun exactPhraseRanksAboveSeparateWords() {
        val hits = HistorySearch.search(
            "билеты сочи",
            listOf(
                doc("a", "Поездка", "Купил билеты в Сочи на июнь", ts = now - 10_000),
                doc("b", "Разное", "Билеты на автобус. Сочи был в прошлом году.", ts = now)
            ),
            now
        )
        assertEquals("a", hits.first().branchId)
    }

    @Test
    fun emptyQueryReturnsNothing() {
        assertTrue(HistorySearch.search("", listOf(doc("a", "x", "текст")), now).isEmpty())
        assertTrue(HistorySearch.search("   ", listOf(doc("a", "x", "текст")), now).isEmpty())
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertTrue(
            HistorySearch.search(
                "квантовая физика",
                listOf(doc("a", "Дом", "Помыть посуду и полить цветы")),
                now
            ).isEmpty()
        )
    }

    @Test
    fun limitsHitsAndDoesNotFloodOneBranch() {
        val docs = buildList {
            repeat(4) { add(doc("a", "Работа", "Задача номер $it про отчёт", ts = now - it * 1000L)) }
            add(doc("b", "Дом", "Задача про уборку", ts = now - 5000))
            add(doc("c", "Отпуск", "Задача про билеты", ts = now - 6000))
        }
        val hits = HistorySearch.search("задача", docs, now, limit = 5)
        assertTrue(hits.size <= 5)
        assertTrue(hits.count { it.branchId == "a" } <= 2)
        assertFalse(hits.isEmpty())
    }

    @Test
    fun titleMatchAddsRelevance() {
        val hits = HistorySearch.search(
            "отпуск",
            listOf(
                doc("a", "Отпуск 2026", "Обсудили даты", ts = now - 30L * 86_400_000L),
                doc("b", "Разное", "Отпуск упомянули вскользь", ts = now)
            ),
            now
        )
        assertEquals("a", hits.first().branchId)
    }

    @Test
    fun vectorSimilarityFindsTypo() {
        val hits = HistorySearch.search(
            "атпуск",
            listOf(
                doc("a", "Планы", "Собираюсь в отпуск в июне"),
                doc("b", "Кино", "Посмотреть новый фильм")
            ),
            now
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("a", hits.first().branchId)
    }

    @Test
    fun vectorSimilarityIgnoresUnrelatedText() {
        assertTrue(
            HistoryVectors.similarity("квантовая физика", "помыть посуду и полить цветы") <
                HistoryVectors.MIN_SIMILARITY
        )
    }

    @Test
    fun identicalTextsHaveFullSimilarity() {
        assertEquals(1.0, HistoryVectors.similarity("отпуск в сочи", "отпуск в сочи"), 0.001)
    }

    @Test
    fun vectorSimilarityHandlesWordForms() {
        assertTrue(
            HistoryVectors.similarity("отпускной сезон", "отпуск в июне") >=
                HistoryVectors.MIN_SIMILARITY
        )
    }
}
