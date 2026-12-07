package com.example.hellocompose.chat

/**
 * Локальные векторы для поиска по истории.
 *
 * Каждое слово превращается в набор символьных n-грамм (вектор признаков), а
 * близость двух текстов — это взвешенное по длине слов совпадение n-грамм
 * (Dice) с лучшим словом документа. Так находятся словоформы и опечатки
 * («атпуск» → «отпуск», «отпускной» → «отпуск») без скачивания моделей,
 * без внешних API и без расхода токенов. Наборы n-грамм кэшируются по слову.
 */
object HistoryVectors {

    /** Ниже этой близости совпадение считаем случайным. */
    const val MIN_SIMILARITY = 0.30

    private const val GRAM_SIZE = 3
    private const val MAX_CACHED = 8192

    private val gramCache = object : LinkedHashMap<String, Set<String>>(1024, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Set<String>>
        ): Boolean = size > MAX_CACHED
    }

    /** Близость текстов от 0 до 1. */
    fun similarity(first: String, second: String): Double {
        val queryTokens = tokens(first)
        val documentTokens = tokens(second)
        if (queryTokens.isEmpty() || documentTokens.isEmpty()) return 0.0

        var weighted = 0.0
        var total = 0.0
        queryTokens.forEach { queryToken ->
            var best = 0.0
            documentTokens.forEach { documentToken ->
                val score = dice(tokenGrams(queryToken), tokenGrams(documentToken))
                if (score > best) best = score
            }
            val weight = queryToken.length.toDouble()
            weighted += best * weight
            total += weight
        }
        return if (total == 0.0) 0.0 else (weighted / total).coerceIn(0.0, 1.0)
    }

    fun clearCache() {
        synchronized(gramCache) { gramCache.clear() }
    }

    private fun tokenGrams(token: String): Set<String> {
        synchronized(gramCache) { gramCache[token] }?.let { return it }
        val bounded = "#$token#"
        val grams = LinkedHashSet<String>()
        if (bounded.length <= GRAM_SIZE) {
            grams += bounded
        } else {
            for (i in 0..bounded.length - GRAM_SIZE) {
                grams += bounded.substring(i, i + GRAM_SIZE)
            }
        }
        synchronized(gramCache) { gramCache[token] = grams }
        return grams
    }

    /** Dice-коэффициент по двум наборам n-грамм. */
    private fun dice(first: Set<String>, second: Set<String>): Double {
        if (first.isEmpty() || second.isEmpty()) return 0.0
        val small = if (first.size <= second.size) first else second
        val big = if (small === first) second else first
        var shared = 0
        small.forEach { if (it in big) shared++ }
        return 2.0 * shared / (first.size + second.size)
    }

    private fun tokens(text: String): List<String> =
        text.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^a-zа-я0-9]+"), " ")
            .split(' ')
            .asSequence()
            .filter { it.length >= 2 }
            .toList()
}
