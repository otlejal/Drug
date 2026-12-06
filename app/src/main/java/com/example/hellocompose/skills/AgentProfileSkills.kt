package com.example.hellocompose.skills

import com.example.hellocompose.data.AgentProfile
import com.example.hellocompose.data.AgentProfileHistory
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.data.agentProfile
import com.example.hellocompose.data.withAgentProfile
import com.example.hellocompose.device.DeviceControl
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

private fun profileSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun profileString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun profileBool(description: String) =
    JSONObject().put("type", "boolean").put("description", description)

private fun describeProfile(profile: AgentProfile): String = buildString {
    append("Обращение: ").append(if (profile.address == "ty") "на «ты»" else "на «вы»")
    append("; длина: ").append(if (profile.answerLength == "short") "краткая" else "полная")
    append("; HTML-сводки: ").append(
        when (profile.htmlSummaries) {
            "off" -> "выключены"
            "on_request" -> "по просьбе"
            else -> "всегда"
        }
    )
    append("; уточнения: ").append(
        when (profile.clarify) {
            "always" -> "всегда"
            "never" -> "не спрашивать"
            else -> "только критичные"
        }
    )
    append("; примеры: ").append(if (profile.useExamples) "вкл" else "выкл")
    if (profile.extraInstructions.isNotBlank()) {
        append("; доп. инструкции: ").append(profile.extraInstructions.take(160))
    }
}

private fun loadSettings() = runBlocking {
    SettingsRepository(DeviceControl.context()).current()
}

private fun saveSettings(settings: com.example.hellocompose.data.JarvisSettings) = runBlocking {
    SettingsRepository(DeviceControl.context()).save(settings)
}

class GetAgentProfileSkill : Skill {
    override val name = "get_agent_profile"
    override val category = "Поведение"
    override val description = "Показать текущие настройки поведения агента."
    override val parameters = profileSchema()

    override fun execute(args: JSONObject): String = describeProfile(loadSettings().agentProfile())
}

class UpdateAgentProfileSkill : Skill {
    override val name = "update_agent_profile"
    override val category = "Поведение"
    override val description =
        "Изменить поведение агента: обращение, длину ответа, HTML-сводки, уточнения, " +
            "примеры или дополнительные инструкции. Используй только по явной просьбе " +
            "пользователя. Каждый вызов требует нового подтверждения; предыдущее " +
            "подтверждение не считается."
    override val parameters = profileSchema {
        put("address", profileString("vy — на «вы» | ty — на «ты»"))
        put("answerLength", profileString("full — полный | short — краткий"))
        put("htmlSummaries", profileString("always | on_request | off"))
        put("clarify", profileString("critical | always | never"))
        put("useExamples", profileBool("Показывать few-shot примеры в промпте"))
        put("extraInstructions", profileString("Дополнительные пожелания к стилю и поведению"))
        put("reason", profileString("Почему меняем поведение"))
    }

    override fun execute(args: JSONObject): String {
        val settings = loadSettings()
        val before = settings.agentProfile()
        var after = before

        args.optString("address").trim().takeIf { it.isNotBlank() }?.let { value ->
            if (value !in setOf("vy", "ty")) return "Ошибка: address должен быть vy или ty"
            after = after.copy(address = value)
        }
        args.optString("answerLength").trim().takeIf { it.isNotBlank() }?.let { value ->
            if (value !in setOf("full", "short")) {
                return "Ошибка: answerLength должен быть full или short"
            }
            after = after.copy(answerLength = value)
        }
        args.optString("htmlSummaries").trim().takeIf { it.isNotBlank() }?.let { value ->
            if (value !in setOf("always", "on_request", "off")) {
                return "Ошибка: htmlSummaries должен быть always, on_request или off"
            }
            after = after.copy(htmlSummaries = value)
        }
        args.optString("clarify").trim().takeIf { it.isNotBlank() }?.let { value ->
            if (value !in setOf("critical", "always", "never")) {
                return "Ошибка: clarify должен быть critical, always или never"
            }
            after = after.copy(clarify = value)
        }
        if (args.has("useExamples")) {
            after = after.copy(useExamples = args.optBoolean("useExamples"))
        }
        if (args.has("extraInstructions")) {
            after = after.copy(
                extraInstructions = args.optString("extraInstructions").trim().take(4_000)
            )
        }

        if (after == before) return "Настройки поведения не изменились."
        saveSettings(settings.withAgentProfile(after))
        AgentProfileHistory.record(
            before = before,
            after = after,
            by = "agent",
            reason = args.optString("reason").ifBlank { "Изменение поведения агентом" }
        )
        return "Поведение обновлено: ${describeProfile(after)}"
    }
}

class ResetAgentProfileSkill : Skill {
    override val name = "reset_agent_profile"
    override val category = "Поведение"
    override val description =
        "Вернуть заводские настройки поведения агента. Используй только по явной просьбе."
    override val parameters = profileSchema {
        put("reason", profileString("Почему сбрасываем"))
    }

    override fun execute(args: JSONObject): String {
        val settings = loadSettings()
        val before = settings.agentProfile()
        val after = AgentProfile.DEFAULT
        if (before == after) return "Поведение уже заводское."
        saveSettings(settings.withAgentProfile(after))
        AgentProfileHistory.record(
            before = before,
            after = after,
            by = "agent",
            reason = args.optString("reason").ifBlank { "Сброс поведения агентом" }
        )
        return "Поведение сброшено: ${describeProfile(after)}"
    }
}
