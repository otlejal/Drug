package com.example.hellocompose.skills

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.InetAddress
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
        var url = safeUrl(raw) ?: return "Ошибка: нужен http/https URL без локального адреса"
        var hops = 0
        while (true) {
            val response = runCatching {
                Jsoup.connect(url.toString())
                    .userAgent(USER_AGENT)
                    .timeout(15_000)
                    .maxBodySize(2_000_000)
                    .followRedirects(false)
                    .ignoreHttpErrors(true)
                    .execute()
            }.getOrElse { return "Ошибка загрузки: ${it.message}" }

            val code = response.statusCode()
            if (code in 300..399) {
                if (hops >= MAX_REDIRECTS) return "Ошибка: слишком много редиректов"
                val location = response.header("Location")
                    ?: return "Ошибка: редирект без адреса"
                val next = runCatching { URL(url, location) }.getOrNull()
                    ?: return "Ошибка: некорректный адрес редиректа"
                url = safeUrl(next.toString())
                    ?: return "Ошибка: редирект на локальный адрес"
                hops += 1
                continue
            }
            if (code !in 200..299) return "Ошибка загрузки: HTTP $code"

            val doc = runCatching { response.parse() }
                .getOrElse { return "Ошибка загрузки: ${it.message}" }
            doc.select("script, style, noscript, svg, iframe").remove()
            val title = doc.title().trim()
            val text = doc.body()?.text()?.trim().orEmpty().take(8_000)
            return buildString {
                if (title.isNotEmpty()) append("Заголовок: ").append(title).append("\n")
                append("URL: ").append(url.toString()).append("\n\n")
                append(text.ifBlank { "На странице нет текста." })
            }
        }
    }

    /**
     * Проверяем и имя, и все адреса, в которые оно резолвится: имя может
     * указывать на домашнюю сеть, а числовые формы IP — обходить строковые проверки.
     */
    private fun safeUrl(raw: String): URL? {
        val url = runCatching { URL(raw) }.getOrNull() ?: return null
        if (url.protocol != "http" && url.protocol != "https") return null
        if (allowPrivate) return url
        val host = url.host.lowercase().trimEnd('.')
        if (host.isBlank()) return null
        if (host == "localhost" || host.endsWith(".local")) return null
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return null
        if (addresses.isEmpty()) return null
        if (addresses.any { !isPublicAddress(it) }) return null
        return url
    }

    internal fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }
        val bytes = address.address
        return if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xff
            val b = bytes[1].toInt() and 0xff
            val c = bytes[2].toInt() and 0xff
            when {
                a == 0 || a == 10 || a == 127 -> false
                a == 169 && b == 254 -> false
                a == 172 && b in 16..31 -> false
                a == 192 && b == 168 -> false
                a == 100 && b in 64..127 -> false
                a == 192 && b == 0 && c == 0 -> false
                a >= 224 -> false
                else -> true
            }
        } else {
            val b0 = bytes[0].toInt() and 0xff
            val b1 = bytes[1].toInt() and 0xff
            when {
                b0 == 0xfc || b0 == 0xfd -> false
                b0 == 0xfe && (b1 and 0xc0) == 0x80 -> false
                bytes.all { it == 0.toByte() } -> false
                else -> true
            }
        }
    }

    private companion object {
        const val MAX_REDIRECTS = 4
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
    }
}
