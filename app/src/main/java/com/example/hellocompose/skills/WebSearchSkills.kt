package com.example.hellocompose.skills

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

private fun searchSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun searchString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private data class WebResult(val title: String, val url: String, val snippet: String)

/**
 * Поиск без API-ключа через HTML-версию DuckDuckGo.
 * Возвращает только сниппеты; полный текст читает fetch_url.
 */
class WebSearchSkill(
    private val endpoint: String = "https://html.duckduckgo.com/html/",
    private val allowPrivateResults: Boolean = false
) : Skill {
    override val name = "web_search"
    override val category = "Интернет"
    override val description =
        "Найти информацию в интернете. Возвращает заголовки, ссылки и сниппеты. " +
            "Для подробностей открой подходящую ссылку через fetch_url."
    override val parameters = searchSchema("query") {
        put("query", searchString("Поисковый запрос"))
        put(
            "limit",
            JSONObject()
                .put("type", "integer")
                .put("description", "Сколько результатов вернуть (1–10)")
        )
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("query").trim()
        if (query.isBlank()) return "Ошибка: пустой поисковый запрос"
        val limit = args.optInt("limit", 5).coerceIn(1, 10)
        val cacheKey = "$endpoint|$query|$limit"
        WebSearchCache.get(cacheKey)?.let { return it }

        val url = buildString {
            append(endpoint.trimEnd('/'))
            append("/?q=")
            append(URLEncoder.encode(query, "UTF-8"))
            append("&kl=")
            append(if (Locale.getDefault().language == "ru") "ru-ru" else "wt-wt")
        }

        return runCatching {
            val doc = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                .timeout(15_000)
                .maxBodySize(2_000_000)
                .get()
            val results = doc.select("div.result")
                .mapNotNull { element ->
                    val anchor = element.selectFirst("a.result__a") ?: return@mapNotNull null
                    val title = anchor.text().trim()
                    val link = decodeDuckDuckGo(anchor.attr("href"))
                    if (title.isBlank() || link.isBlank()) return@mapNotNull null
                    if (!allowPrivateResults && !safeUrl(link)) return@mapNotNull null
                    val snippet = element.selectFirst(".result__snippet")
                        ?.text()
                        ?.trim()
                        .orEmpty()
                    WebResult(title, link, snippet)
                }
                .distinctBy { it.url }
                .take(limit)

            if (results.isEmpty()) {
                "Ничего не найдено. Возможно, поиск временно недоступен."
            } else {
                buildString {
                    append("Результаты поиска «").append(query).append("»:\n\n")
                    results.forEachIndexed { index, result ->
                        append(index + 1).append(". ").append(result.title).append('\n')
                        append(result.url).append('\n')
                        if (result.snippet.isNotBlank()) append(result.snippet).append('\n')
                        append('\n')
                    }
                }.trim()
            }
        }.getOrElse {
            "Ошибка поиска: ${it.message}. Попробуй позже или открой известный URL через fetch_url."
        }.also {
            if (it.startsWith("Результаты поиска")) WebSearchCache.put(cacheKey, it)
        }
    }

    private fun decodeDuckDuckGo(href: String): String {
        val fixed = if (href.startsWith("//")) "https:$href" else href
        val uri = runCatching { URI(fixed) }.getOrNull() ?: return fixed
        val query = uri.rawQuery ?: return fixed
        val redirect = query.split('&').firstOrNull { it.startsWith("uddg=") }
            ?: return fixed
        return runCatching {
            URLDecoder.decode(redirect.substringAfter('='), "UTF-8")
        }.getOrDefault(fixed)
    }

    private fun safeUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        if (uri.scheme != "http" && uri.scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank() || host == "localhost" || host == "::1" || host == "0.0.0.0") return false
        if (host.endsWith(".local")) return false
        if (host.startsWith("127.") || host.startsWith("10.") ||
            host.startsWith("192.168.") || host.startsWith("0.")
        ) return false
        return !host.matches(Regex("^172\\.(1[6-9]|2\\d|3[01])\\..*"))
    }
}

private object WebSearchCache {
    private const val TTL_MS = 10 * 60_000L
    private const val MAX = 50
    private data class Entry(val at: Long, val text: String)
    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized
    fun get(key: String): String? {
        val entry = entries[key] ?: return null
        if (System.currentTimeMillis() - entry.at > TTL_MS) {
            entries.remove(key)
            return null
        }
        return entry.text
    }

    @Synchronized
    fun put(key: String, text: String) {
        entries[key] = Entry(System.currentTimeMillis(), text)
        while (entries.size > MAX) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
    }
}
