package com.example.hellocompose.skills

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URL

private fun webSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun webString(description: String) =
    JSONObject().put("type", "string").put("description", description)

/**
 * fetch_url читает страницу и возвращает очищенный текст.
 * Локальные адреса блокируются, чтобы модель не ходила в LAN.
 */
class FetchUrlSkill(
    private val allowPrivate: Boolean = false
) : Skill {
    override val name = "fetch_url"
    override val category = "Интернет"
    override val description =
        "Открыть веб-страницу по http/https и вернуть её заголовок и текст. " +
            "Используй, когда пользователь дал ссылку или просит прочитать страницу."
    override val parameters = webSchema("url") {
        put("url", webString("Полный URL, например https://example.com"))
    }

    override fun execute(args: JSONObject): String {
        val raw = args.optString("url").trim()
        if (raw.isEmpty()) return "Ошибка: пустой URL"
        val url = safeUrl(raw) ?: return "Ошибка: нужен http/https URL без локального адреса"
        return runCatching {
            val doc = Jsoup.connect(url.toString())
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                .timeout(15_000)
                .maxBodySize(2_000_000)
                .get()
            if (!allowPrivate) {
                val finalUrl = doc.location().orEmpty()
                if (finalUrl.isNotEmpty() && safeUrl(finalUrl) == null) {
                    return "Ошибка: страница перенаправила на локальный адрес"
                }
            }
            doc.select("script, style, noscript, svg, iframe").remove()
            val title = doc.title().trim()
            val text = doc.body()?.text()?.trim().orEmpty().take(8_000)
            buildString {
                if (title.isNotEmpty()) append("Заголовок: ").append(title).append("\n")
                append("URL: ").append(doc.location().ifBlank { url.toString() }).append("\n\n")
                append(text.ifBlank { "На странице нет текста." })
            }
        }.getOrElse { "Ошибка загрузки: ${it.message}" }
    }

    private fun safeUrl(raw: String): URL? {
        val url = runCatching { URL(raw) }.getOrNull() ?: return null
        if (url.protocol != "http" && url.protocol != "https") return null
        if (allowPrivate) return url
        val host = url.host.lowercase()
        if (host.isBlank()) return null
        if (host == "localhost" || host == "::1" || host == "0.0.0.0") return null
        if (host.endsWith(".local")) return null
        if (host.startsWith("127.") || host.startsWith("10.") ||
            host.startsWith("192.168.") || host.startsWith("0.")
        ) {
            return null
        }
        if (host.matches(Regex("^172\\.(1[6-9]|2\\d|3[01])\\..*"))) return null
        return url
    }
}
