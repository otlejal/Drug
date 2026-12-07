package com.example.hellocompose.skills

import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * Registry of local skills exposed to the model as function-calling tools.
 */
object SkillRegistry {

    private val skills: List<Skill> = listOf(
        AddNoteSkill(),
        ListNotesSkill(),
        AddTaskSkill(),
        ListTasksSkill(),
        CompleteTaskSkill(),
        RememberFactSkill(),
        ListFactsSkill(),
        ForgetFactSkill(),
        RememberEntitySkill(),
        ListEntitiesSkill(),
        LinkEntitiesSkill(),
        ForgetEntitySkill(),
        SearchHistorySkill(),
        SetReminderSkill(),
        SetTimerSkill(),
        ListRemindersSkill(),
        CancelReminderSkill(),
        SnoozeReminderSkill(),
        CreateScheduleSkill(),
        ListSchedulesSkill(),
        UpdateScheduleSkill(),
        DeleteScheduleSkill(),
        RunScheduleNowSkill(),
        ShowHtmlSkill(),
        ReadDocumentSkill(),
        GetAgentProfileSkill(),
        UpdateAgentProfileSkill(),
        ResetAgentProfileSkill(),
        FetchUrlSkill(),
        WebSearchSkill(),
        OpenAppSkill(),
        OpenUrlSkill(),
        SetAlarmSkill(),
        SetVolumeSkill(),
        TorchSkill(),
        SpeakSkill(),
        CalendarListEventsSkill(),
        CalendarCreateEventSkill(),
        ContactsSearchSkill(),
        CallContactSkill(),
        SendSmsSkill(),
        ShareTextSkill(),
        CopyClipboardSkill(),
        MediaControlSkill(),
        DeviceInfoSkill(),
        WriteFileSkill(),
        ListFilesSkill(),
        ReadFileSkill(),
        SshListSkill(),
        SshExecSkill(),
        SshUploadSkill(),
        SshDownloadSkill(),
        ListPhoneFilesSkill(),
        ReadPhoneFileSkill(),
        WritePhoneFileSkill(),
        DeletePhoneFileSkill(),
        CreateToolSkill(),
        DeleteToolSkill(),
        ListCustomToolsSkill(),
        RunSubagentSkill(),
        RunParallelBranchesSkill(),
        PythonSkill()
    )

    fun all(): List<Skill> = skills

    fun names(): Set<String> = skills.mapTo(mutableSetOf()) { it.name }

    fun categories(): Map<String, List<Skill>> = skills.groupBy { it.category }

    fun definitions(include: (Skill) -> Boolean = { true }): JSONArray = JSONArray().apply {
        skills.filter(include).forEach { skill ->
            put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", skill.name)
                            .put("description", skill.description)
                            .put("parameters", skill.parameters)
                    )
            )
        }
    }

    fun has(name: String): Boolean = skills.any { it.name == name }

    fun execute(name: String, args: JSONObject): String {
        val skill = skills.firstOrNull { it.name == name }
            ?: return "Неизвестный навык: $name"
        return runCatching { skill.execute(args) }
            .onFailure { Timber.e(it, "Skill %s failed", name) }
            .getOrElse { "Ошибка навыка: ${it.message}" }
    }
}
