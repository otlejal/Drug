package com.example.hellocompose.chat

import kotlin.math.exp
import kotlin.math.ln

/**
 * Поиск по прошлым диалогам без внешних эмбеддингов.
 *
 * Локальный гибрид: нормализация, лёгкий русский стемминг, синонимы предметной
 * области, IDF-взвешивание, бонус за точную фразу, косинус локальных векторов
 * ([HistoryVectors]) и свежесть. Этого достаточно, чтобы агент находил «что я
 * говорил про отпуск», даже если в сообщении было «поездка», «билеты» или
 * слово написано с опечаткой. Векторы считаются на хешах n-грамм, поэтому нет
 * ни скачивания моделей, ни сетевых запросов.
 */
object HistorySearch {

    /** Вес векторной близости в итоговой оценке. */
    private const val VECTOR_WEIGHT = 3.0

    data class Doc(
        val branchId: String,
        val branchTitle: String,
        val role: String,
        val ts: Long,
        val text: String
    )

    data class Hit(
        val branchId: String,
        val branchTitle: String,
        val role: String,
        val ts: Long,
        val snippet: String,
        val score: Double
    )

    private val stopWords = setOf(
        "и", "в", "во", "на", "с", "со", "по", "что", "как", "это", "я", "мы",
        "он", "она", "они", "а", "но", "или", "не", "у", "из", "от", "до", "за",
        "для", "о", "об", "при", "же", "бы", "ли", "то", "все", "еще", "уже",
        "был", "была", "было", "были", "есть", "мне", "меня", "мой", "моя",
        "мое", "мои", "ты", "вы", "вас", "нам", "так", "там", "тут", "когда",
        "где", "чем", "кто", "чтобы", "если", "then", "the", "and", "for", "про", "обо"
    )

    private val suffixes = listOf(
        "иями", "ями", "ами", "ого", "его", "ому", "ему", "ыми", "ими",
        "ая", "яя", "ое", "ее", "ые", "ие", "ой", "ый", "ий", "ов", "ев",
        "ам", "ям", "ах", "ях", "ом", "ем", "ую", "юю", "ия", "ии", "ей",
        "ем", "а", "я", "о", "е", "у", "ю", "ы", "и", "ь"
    ).sortedByDescending { it.length }

    private val synonymGroups = listOf(
        "задача,задачи,задачу,задач,дело,дела,дел,задание,заданий,todo,сделать,сделай,выполнить,план,планы",
        "напоминание,напоминания,напомни,напомнить,напоминать,будильник,таймер,привычка,привычки",
        "расписание,расписания,график,ежедневно,каждый,утро,утром,сводка,сводку,регулярно",
        "заметка,заметки,заметку,запись,записать,запиши,мысль,идея",
        "покупка,покупки,купить,магазин,продукты,молоко,хлеб,заказ",
        "встреча,встречи,созвон,звонок,календарь,событие,созвониться",
        "работа,работы,проект,проекта,дедлайн,офис,коллега,заказчик,клиент",
        "здоровье,врач,врача,лекарство,таблетки,спорт,тренировка,анализы",
        "дом,квартира,ремонт,уборка,мусор,стирка,посуда",
        "деньги,финансы,бюджет,счет,оплата,платеж,расход,доход",
        "еда,обед,ужин,завтрак,рецепт,готовить,кафе,ресторан",
        "поездка,отпуск,билет,рейс,отель,поезд,самолет,путешествие",
        "учеба,учебы,экзамен,курс,лекция,универ,школа,задание",
        "машина,авто,автомобиль,сервис,то,бензин,парковка"
    ).map { group ->
        group.split(',').map { normalizeWord(it) }.filter { it.isNotBlank() }
    }

    /** сырое слово -> все стемы его синонимической группы. */
    private val synonymStems: Map<String, Set<String>> = buildMap<String, MutableSet<String>> {
        synonymGroups.forEach { group ->
            val stems = group.map { stem(it) }.toSet()
            group.forEach { word ->
                getOrPut(word) { mutableSetOf() }.addAll(stems)
            }
        }
    }

    fun searchLocal(query: String, limit: Int = 5): List<Hit> {
        val docs = ChatRepository.branches.value
            .flatMap { branch ->
                branch.messages
                    .filter { it.text.isNotBlank() }
                    .map { message ->
                        Doc(
                            branchId = branch.id,
                            branchTitle = branch.title,
                            role = message.role,
                            ts = message.ts,
                            text = message.text
                        )
                    }
            }
            .sortedByDescending { it.ts }
            .take(4_000)
        return search(query, docs, System.currentTimeMillis(), limit)
    }

    fun search(
        query: String,
        docs: List<Doc>,
        now: Long = System.currentTimeMillis(),
        limit: Int = 5
    ): List<Hit> {
        val queryRaw = rawTokens(query)
        if (queryRaw.isEmpty() || docs.isEmpty()) return emptyList()

        val docTokens = docs.map { tokenize(it.text + " " + it.branchTitle) }
        val documentFrequency = mutableMapOf<String, Int>()
        docTokens.forEach { tokens ->
            tokens.toSet().forEach { term ->
                documentFrequency[term] = (documentFrequency[term] ?: 0) + 1
            }
        }
        val total = docs.size.toDouble()
        fun idf(term: String): Double =
            ln(1.0 + total / (1.0 + (documentFrequency[term] ?: 0)))

        val expanded = mutableMapOf<String, Double>()
        queryRaw.forEach { raw ->
            expanded[stem(raw)] = 1.0
            synonymStems[raw].orEmpty().forEach { synonym ->
                expanded[synonym] = maxOf(expanded[synonym] ?: 0.0, 0.65)
            }
        }

        val normalizedQuery = normalize(query)
        val hits = buildList {
            docs.forEachIndexed { index, doc ->
                val tokens = docTokens[index]
                if (tokens.isEmpty()) return@forEachIndexed
                val counts = tokens.groupingBy { it }.eachCount()
                var score = 0.0
                expanded.forEach { (term, weight) ->
                    val count = counts[term] ?: 0
                    if (count > 0) {
                        score += weight * idf(term) * (1.0 + ln(1.0 + count))
                    }
                }
                // Локальные векторы: ловят словоформы и опечатки, которых нет в стемах.
                val similarity = HistoryVectors.similarity(query, doc.text + " " + doc.branchTitle)
                if (similarity >= HistoryVectors.MIN_SIMILARITY) {
                    score += VECTOR_WEIGHT * similarity
                }
                val normalizedText = normalize(doc.text + " " + doc.branchTitle)
                if (normalizedQuery.length >= 3 && normalizedText.contains(normalizedQuery)) {
                    score += 4.0
                }
                val queryStems = queryRaw.map { stem(it) }
                if (queryStems.size >= 2 && tokens.joinToString(" ").contains(queryStems.joinToString(" "))) {
                    score += 4.0
                }
                val normalizedTitle = normalizeWord(doc.branchTitle)
                if (queryRaw.any { normalizedTitle.contains(it) }) {
                    score += 1.5
                }
                if (score <= 0.0) return@forEachIndexed
                val ageDays = ((now - doc.ts).coerceAtLeast(0L) / 86_400_000.0)
                score *= 1.0 + 0.15 * exp(-ageDays / 45.0)
                add(
                    Hit(
                        branchId = doc.branchId,
                        branchTitle = doc.branchTitle,
                        role = doc.role,
                        ts = doc.ts,
                        snippet = snippet(doc.text, queryRaw),
                        score = score
                    )
                )
            }
        }.sortedWith(compareByDescending<Hit> { it.score }.thenByDescending { it.ts })

        // Не отдаём агенту пять кусков из одной ветки.
        val perBranch = mutableMapOf<String, Int>()
        return hits.filter { hit ->
            val count = perBranch[hit.branchId] ?: 0
            if (count >= 2) return@filter false
            perBranch[hit.branchId] = count + 1
            true
        }.take(limit.coerceIn(1, 10))
    }

    private fun snippet(text: String, queryTokens: List<String>): String {
        val lower = text.lowercase()
        val first = queryTokens
            .map { lower.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull() ?: 0
        val start = (first - 80).coerceAtLeast(0)
        val end = (first + 170).coerceAtMost(text.length)
        var result = text.substring(start, end).replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (start > 0) result = "…$result"
        if (end < text.length) result = "$result…"
        return result
    }

    private fun rawTokens(text: String): List<String> =
        normalize(text)
            .split(' ')
            .asSequence()
            .filter { it.length >= 2 && it !in stopWords }
            .toList()

    private fun tokenize(text: String): List<String> =
        rawTokens(text)
            .asSequence()
            .map { stem(it) }
            .filter { it.length >= 2 }
            .toList()

    private fun stem(word: String): String {
        if (word.length <= 4) return word
        for (suffix in suffixes) {
            if (word.endsWith(suffix) && word.length - suffix.length >= 3) {
                return word.dropLast(suffix.length)
            }
        }
        return word
    }

    private fun normalizeWord(word: String): String =
        word.lowercase().replace('ё', 'е').trim()

    private fun normalize(text: String): String =
        normalizeWord(text).replace(Regex("[^a-zа-я0-9]+"), " ").trim()
}
