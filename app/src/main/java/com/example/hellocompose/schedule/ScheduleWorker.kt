package com.example.hellocompose.schedule

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.hellocompose.ai.AgentRunner
import com.example.hellocompose.ai.AgentTrace
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.ai.ConversationCompactor
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.chat.HtmlArtifact
import com.example.hellocompose.chat.MessageStep
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.prompts.PromptPresetStore
import com.example.hellocompose.memory.FactAutoCapture
import com.example.hellocompose.security.SecretRedactor
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * Один запуск агента по расписанию.
 *
 * Результат сохраняется в отдельную ветку диалога и показывается уведомлением,
 * затем планируется следующий запуск. Ошибка не роняет расписание.
 */
class ScheduleWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.success()
        val app = applicationContext
        AgentScheduleRepository.init(app)
        ChatRepository.init(app)

        val schedule = AgentScheduleRepository.find(id) ?: return Result.success()
        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!schedule.enabled && !force) {
            ScheduleScheduler.scheduleNext(app, schedule)
            return Result.success()
        }

        val branchId = schedule.branchId
            .takeIf { ChatRepository.branch(it) != null }
            ?: ChatRepository.createBranch(schedule.title).id

        // Старые версии называли ветку первым сообщением — возвращаем имя расписания.
        ChatRepository.branch(branchId)?.let { branch ->
            if (branch.title == schedule.prompt.take(60)) {
                ChatRepository.renameBranch(branchId, schedule.title)
            }
        }

        var status = AgentTrace.STATUS_FAILED
        var answer = ""

        try {
            val globalSettings = SettingsRepository(app).current()
            val settings = PromptPresetStore.withPrompt(
                globalSettings.forSelection(schedule.providerId, schedule.model),
                null
            )
            if (settings.resolvedApiKey.isBlank()) {
                answer = "Не задан API-ключ. Открой настройки приложения и добавь ключ."
            } else {
                val history = ChatRepository.history(branchId)
                val result = AgentRunner.run(
                    client = AiClient(),
                    settings = settings,
                    question = schedule.prompt,
                    history = history.messages,
                    summary = history.summary,
                    allowAsk = false,
                    traceKey = branchId,
                    source = "schedule",
                    branchId = branchId
                )
                status = result.status
                answer = result.text
                saveExchange(branchId, schedule.prompt, answer, result.steps, status, result.html)
                runCatching {
                    FactAutoCapture.capture(AiClient(), settings, schedule.prompt, result.text)
                }
                runCatching {
                    ConversationCompactor.maybeCompact(AiClient(), settings, branchId)
                }.onFailure { Timber.w(it, "Schedule compaction failed") }
            }
        } catch (e: CancellationException) {
            status = AgentTrace.STATUS_CANCELLED
            answer = "Запуск остановлен"
            throw e
        } catch (e: Exception) {
            status = AgentTrace.STATUS_FAILED
            answer = "Ошибка: ${SecretRedactor.redact(e.message ?: "неизвестная ошибка")}"
            Timber.e(e, "Scheduled agent run failed")
        } finally {
            saveExchangeIfNeeded(branchId, schedule.prompt, answer, status)
            val updated = AgentScheduleRepository.markRun(id, status, answer, branchId)
            if (updated != null) {
                ScheduleScheduler.scheduleNext(app, updated)
                ScheduleNotifier.show(app, updated)
            } else {
                ScheduleScheduler.cancel(app, id)
            }
            AgentTrace.clear(branchId)
        }

        return Result.success()
    }

    private var exchangeSaved = false

    private fun saveExchange(
        branchId: String,
        question: String,
        answer: String,
        steps: List<AgentRunner.Step>,
        status: String,
        html: HtmlArtifact?
    ) {
        ChatRepository.addMessage(branchId, "user", question, autoTitle = false)
        ChatRepository.addMessage(
            branchId,
            "assistant",
            answer,
            null,
            steps.filter {
                it.kind == AgentRunner.Step.Kind.TOOL ||
                    it.kind == AgentRunner.Step.Kind.PLAN ||
                    it.kind == AgentRunner.Step.Kind.SYSTEM
            }.map {
                MessageStep(
                    kind = it.kind.name,
                    title = it.title,
                    detail = it.detail,
                    args = it.args,
                    durationMs = it.durationMs,
                    ok = it.ok,
                    links = it.links
                )
            },
            status,
            htmlPath = html?.path,
            htmlTitle = html?.title.orEmpty(),
            htmlExpanded = html?.expand == true
        )
        exchangeSaved = true
    }

    private fun saveExchangeIfNeeded(
        branchId: String,
        question: String,
        answer: String,
        status: String
    ) {
        if (exchangeSaved) return
        exchangeSaved = true
        ChatRepository.addMessage(branchId, "user", question, autoTitle = false)
        ChatRepository.addMessage(branchId, "assistant", answer, null, emptyList(), status)
    }

    companion object {
        const val KEY_ID = "schedule_id"
        const val KEY_FORCE = "schedule_force"
    }
}
