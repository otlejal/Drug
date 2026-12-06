package com.example.hellocompose.data

import org.json.JSONObject

/**
 * Настраиваемое поведение агента. В отличие от фиксированных правил
 * безопасности, эти параметры может менять пользователь или агент
 * (с подтверждением).
 */
data class AgentProfile(
    /** "vy" | "ty". */
    val address: String = "vy",
    /** "full" | "short". */
    val answerLength: String = "full",
    /** "always" | "on_request" | "off". */
    val htmlSummaries: String = "always",
    /** "critical" | "always" | "never". */
    val clarify: String = "critical",
    /** Показывать ли few-shot примеры в промпте. */
    val useExamples: Boolean = false,
    /** Дополнительные пожелания; идут до фиксированных правил. */
    val extraInstructions: String = ""
) {
    fun toJson(): String = JSONObject()
        .put("address", address)
        .put("answerLength", answerLength)
        .put("htmlSummaries", htmlSummaries)
        .put("clarify", clarify)
        .put("useExamples", useExamples)
        .put("extraInstructions", extraInstructions)
        .toString()

    companion object {
        val DEFAULT = AgentProfile()

        fun fromJson(raw: String?): AgentProfile {
            if (raw.isNullOrBlank()) return DEFAULT
            return runCatching {
                val o = JSONObject(raw)
                AgentProfile(
                    address = o.optString("address", "vy").takeIf { it == "ty" } ?: "vy",
                    answerLength = o.optString("answerLength", "full")
                        .takeIf { it == "short" } ?: "full",
                    htmlSummaries = o.optString("htmlSummaries", "always")
                        .takeIf { it in setOf("always", "on_request", "off") } ?: "always",
                    clarify = o.optString("clarify", "critical")
                        .takeIf { it in setOf("critical", "always", "never") } ?: "critical",
                    useExamples = o.optBoolean("useExamples", false),
                    extraInstructions = o.optString("extraInstructions").take(4_000)
                )
            }.getOrDefault(DEFAULT)
        }
    }
}

fun JarvisSettings.agentProfile(): AgentProfile = AgentProfile.fromJson(agentProfile)

fun JarvisSettings.withAgentProfile(profile: AgentProfile): JarvisSettings =
    copy(agentProfile = profile.toJson())
