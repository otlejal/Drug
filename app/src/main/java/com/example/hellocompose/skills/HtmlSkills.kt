package com.example.hellocompose.skills

import com.example.hellocompose.chat.HtmlArtifacts
import com.example.hellocompose.device.DeviceControl
import org.json.JSONArray
import org.json.JSONObject

private fun htmlSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

/**
 * Показать HTML-карточку прямо в чате.
 *
 * Модель генерирует готовый HTML с inline CSS (таблицы, карточки, заголовки),
 * приложение сохраняет его и рисует в WebView без JavaScript и сети.
 */
class ShowHtmlSkill : Skill {
    override val name = "show_html"
    override val category = "Интерфейс"
    override val description =
        "Показать красивый HTML-блок прямо в чате: сводка, таблица, карточки, сравнение. " +
            "Передай готовый HTML с inline CSS и JavaScript. JS разрешён для интерактивности " +
            "(кнопки, вкладки, счётчики), но без внешних библиотек, сети и iframe. " +
            "Используй, когда просят оформить ответ наглядно. " +
            "Для интерактивного виджета (калькулятор, дашборд, игра) передай expand=true — " +
            "карточка сразу откроется на весь экран."
    override val parameters = htmlSchema("html") {
        put("html", JSONObject().put("type", "string").put("description", "Готовый HTML"))
        put("title", JSONObject().put("type", "string").put("description", "Заголовок карточки"))
        put(
            "expand",
            JSONObject().put("type", "boolean")
                .put(
                    "description",
                    "Открыть карточку сразу на весь экран. Для интерактивных виджетов."
                )
        )
    }

    override fun execute(args: JSONObject): String {
        val html = args.optString("html")
        if (html.isBlank()) return "Ошибка: пустой HTML"
        if (html.length > 150_000) return "Ошибка: HTML больше 150 КБ"
        val artifact = runCatching {
            HtmlArtifacts.save(DeviceControl.context(), html, args.optString("title"))
        }.getOrElse { return "Ошибка HTML: ${it.message}" }
            .copy(expand = args.optBoolean("expand", false))
        return "${HtmlArtifacts.marker(artifact)}\n" +
            if (artifact.expand) "HTML открыт на весь экран." else "HTML показан в чате."
    }
}
