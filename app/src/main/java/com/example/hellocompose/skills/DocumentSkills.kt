package com.example.hellocompose.skills

import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.documents.DocumentAttachment
import com.example.hellocompose.documents.DocumentRepository
import org.json.JSONArray
import org.json.JSONObject

private fun documentSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun documentString(description: String) =
    JSONObject().put("type", "string").put("description", description)

/**
 * Чтение приложенного документа. Агент вызывает инструмент, когда в сообщении
 * есть PDF/TXT, и получает текст порциями.
 */
class ReadDocumentSkill : Skill {
    override val name = "read_document"
    override val category = "Документы"
    override val description =
        "Прочитать приложенный PDF или TXT. Если в сообщении есть документ, " +
            "СНАЧАЛА вызови этот инструмент и не выдумывай содержимое. " +
            "Можно читать частями через offset."
    override val parameters = documentSchema {
        put("query", documentString("Название или id документа; пусто — последний загруженный"))
        put(
            "offset",
            JSONObject().put("type", "integer").put("description", "С какого символа читать")
        )
        put(
            "limit",
            JSONObject().put("type", "integer").put("description", "Сколько символов (до 30000)")
        )
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        val all = DocumentRepository.documents.value
        if (all.isEmpty()) return "Документов нет. Прикрепите PDF или TXT в чате."

        val query = args.optString("query").trim()
        val matches: List<DocumentAttachment> = if (query.isBlank()) {
            listOfNotNull(DocumentRepository.latest())
        } else {
            all.filter {
                it.id == query || it.name.contains(query, ignoreCase = true)
            }
        }
        if (matches.isEmpty()) {
            return "Документ не найден. Доступны: " +
                all.take(10).joinToString("; ") { it.name }
        }
        if (matches.size > 1) {
            return "Подходят несколько документов: " +
                matches.take(10).joinToString("; ") { it.name } + ". Уточните название."
        }

        val document = matches.first()
        if (document.chars <= 0) {
            return "В документе «${document.name}» нет текстового слоя. " +
                "Похоже, это скан или картинка — OCR пока не поддерживается."
        }

        val offset = args.optInt("offset", 0).coerceAtLeast(0)
        val limit = args.optInt("limit", 20_000).coerceIn(1_000, 30_000)
        if (offset >= document.chars) {
            return "Документ «${document.name}»: offset $offset больше длины " +
                "${document.chars} символов."
        }
        val text = DocumentRepository.readText(context, document, offset, limit)
            ?: return "Не удалось прочитать текст документа «${document.name}»."

        val end = offset + text.length
        return buildString {
            append("Документ «").append(document.name).append("» — ")
            append(document.chars).append(" символов, ")
            append(document.pages).append(" стр.\n")
            append("Фрагмент ").append(offset).append("–").append(end).append(":\n")
            append("---\n")
            append(text)
            append("\n---")
            if (end < document.chars) {
                append("\nПродолжение: вызови read_document с offset=").append(end).append(".")
            }
        }
    }
}
