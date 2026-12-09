package com.example.hellocompose.chat

import android.content.Context
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/** HTML-блок, который агент показал прямо в чате. */
data class HtmlArtifact(
    /** Путь относительно filesDir, например html/<uuid>.html. */
    val path: String,
    val title: String,
    /** Развернуть карточку на весь экран сразу после показа. */
    val expand: Boolean = false
)

/**
 * Сохранение и безопасная отрисовка HTML-ответов агента.
 *
 * JavaScript разрешён для интерактивности, но страница заперта: CSP без сети,
 * file/content access выключены, blockNetworkLoads, без моста в приложение.
 */
object HtmlArtifacts {

    private const val DIR = "html"
    private const val MAX_CHARS = 150_000
    private const val MAX_FILES = 50
    private const val MARKER_PREFIX = "[[html:"
    private val MARKER = Regex("""\[\[html:([^]]+)]]""")
    private val TITLE = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.IGNORE_CASE)

    /**
     * Разрешаем только inline-код и data-ресурсы. Сеть, формы, iframe и
     * навигация запрещены, поэтому JS не может отправить запрос через fetch/XHR.
     *
     * Если пользователь включил «HTML: загрузка из интернета», добавляем
     * картинки, шрифты, медиа и стили по http/https. Внешние скрипты и
     * connect-src остаются запрещены; помним, что картинка с параметром
     * в URL всё равно может быть каналом утечки — это осознанный выбор.
     */
    internal fun csp(allowNetwork: Boolean): String {
        val remote = if (allowNetwork) " https: http:" else ""
        return "<meta http-equiv=\"Content-Security-Policy\" content=\"" +
            "default-src 'none'; " +
            "script-src 'unsafe-inline'; " +
            "style-src 'unsafe-inline'$remote; " +
            "img-src data:$remote; " +
            "font-src data:$remote; " +
            "media-src data:$remote; " +
            "connect-src 'none'; " +
            "frame-src 'none'; " +
            "object-src 'none'; " +
            "base-uri 'none'; " +
            "form-action 'none';\">"
    }

    fun save(context: Context, rawHtml: String, rawTitle: String): HtmlArtifact {
        require(rawHtml.isNotBlank()) { "пустой HTML" }
        require(rawHtml.length <= MAX_CHARS) { "HTML больше ${MAX_CHARS / 1000} КБ" }

        val html = sanitize(rawHtml)
        val title = rawTitle.trim()
            .replace(Regex("\\s+"), " ")
            .take(80)
            .ifBlank {
                TITLE.find(rawHtml)?.groupValues?.get(1)?.trim()?.take(80)
                    ?.takeIf { it.isNotBlank() }
                    ?: "HTML"
            }

        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.html")
        file.writeText(html)
        prune(dir)
        return HtmlArtifact(path = "$DIR/${file.name}", title = title)
    }

    fun read(context: Context, path: String): String? {
        if (!safePath(path)) return null
        val file = File(context.filesDir, path)
        if (!file.isFile) return null
        return runCatching { file.readText() }
            .onFailure { Timber.w(it, "Cannot read HTML artifact") }
            .getOrNull()
    }

    /** Разбирает служебную метку из результата инструмента. */
    fun parseMarker(text: String): Pair<HtmlArtifact?, String> {
        val match = MARKER.find(text) ?: return null to text
        val payload = match.groupValues[1]
        val parts = payload.split('|')
        val path = parts.getOrNull(0).orEmpty()
        val title = runCatching {
            URLDecoder.decode(parts.getOrNull(1).orEmpty(), "UTF-8")
        }.getOrDefault("HTML")
        val expand = parts.getOrNull(2) == "1"
        val clean = text.removeRange(match.range).trim()
        if (!safePath(path)) return null to text
        return HtmlArtifact(path, title.ifBlank { "HTML" }, expand) to clean
    }

    /** Метка, которую AgentRunner вырезает из ответа инструмента. */
    fun marker(artifact: HtmlArtifact): String {
        val title = URLEncoder.encode(artifact.title, "UTF-8")
        val expand = if (artifact.expand) "1" else "0"
        return "$MARKER_PREFIX${artifact.path}|$title|$expand]]"
    }

    fun sanitize(html: String): String {
        var result = html
        // JS оставляем ради интерактивности; убираем только встраиваемые
        // документы, автопереходы и смену базового URL.
        result = result.replace(Regex("(?is)<iframe\\b[^>]*>.*?</iframe>"), "")
        result = result.replace(Regex("(?is)<(iframe|object|embed|applet)\\b[^>]*/?>"), "")
        result = result.replace(
            Regex("(?is)<meta\\b[^>]*http-equiv\\s*=\\s*(['\"]?)refresh\\1[^>]*>"),
            ""
        )
        result = result.replace(Regex("(?is)<base\\b[^>]*>"), "")
        return result
    }

    /** Добавляет базовые стили под тему приложения, не ломая CSS модели. */
    fun withBaseStyle(
        html: String,
        dark: Boolean,
        accentHex: String,
        allowNetwork: Boolean = false
    ): String {
        val text = if (dark) "#EDEDED" else "#1A1A1A"
        val muted = if (dark) "#B9B9C3" else "#5B5B66"
        val border = if (dark) "rgba(255,255,255,0.16)" else "rgba(0,0,0,0.14)"
        val th = if (dark) "rgba(255,255,255,0.07)" else "rgba(0,0,0,0.05)"
        val accent = accentHex.ifBlank { if (dark) "#FFA000" else "#E07000" }
        val style = """
            <style>
              html,body{margin:0;padding:12px;background:transparent;color:$text;
                font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;
                font-size:14px;line-height:1.45;}
              h1{font-size:22px;margin:0 0 8px;line-height:1.25}
              h2{font-size:18px;margin:14px 0 6px;line-height:1.3}
              h3{font-size:15px;margin:10px 0 4px}
              p{margin:6px 0}
              ul,ol{margin:6px 0 6px 20px;padding:0}
              li{margin:3px 0}
              table{border-collapse:collapse;width:100%;margin:8px 0;font-size:13px}
              th,td{border:1px solid $border;padding:6px 8px;text-align:left;vertical-align:top}
              th{background:$th}
              code{font-family:monospace;background:$th;padding:1px 4px;border-radius:4px}
              pre{background:$th;padding:8px;border-radius:8px;overflow-x:auto}
              a{color:$accent}
              img{max-width:100%;height:auto;border-radius:8px}
              small,.muted{color:$muted}
            </style>
        """.trimIndent()

        val head = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            csp(allowNetwork) + style
        return when {
            html.contains("<head", ignoreCase = true) ->
                html.replaceFirst(Regex("(?i)<head[^>]*>"), "<head>$head")
            html.contains("</head>", ignoreCase = true) ->
                html.replaceFirst(Regex("(?i)</head>"), head + "</head>")
            html.contains("<html", ignoreCase = true) ->
                html.replaceFirst(Regex("(?i)<html[^>]*>"), "<html><head>$head</head>")
            else -> "<!DOCTYPE html><html><head>$head</head><body>$html</body></html>"
        }
    }

    private fun safePath(path: String): Boolean =
        path.startsWith("$DIR/") && !path.contains("..") && !path.contains('\\')

    private fun prune(dir: File) {
        val files = dir.listFiles { file -> file.isFile && file.extension == "html" }
            ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_FILES)
            .forEach { runCatching { it.delete() } }
    }
}
