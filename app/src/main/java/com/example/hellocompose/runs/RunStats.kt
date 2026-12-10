package com.example.hellocompose.runs

/** Сколько раз падал конкретный инструмент. */
data class ToolFailure(val tool: String, val count: Int)

/** Сгруппированная ошибка запуска. */
data class ErrorCount(val message: String, val count: Int)

/** Сводка по журналу запусков для дашборда ошибок. */
data class RunDashboard(
    val total: Int = 0,
    val done: Int = 0,
    val budget: Int = 0,
    val failed: Int = 0,
    val cancelled: Int = 0,
    val interrupted: Int = 0,
    val failedSteps: Int = 0,
    val toolFailures: List<ToolFailure> = emptyList(),
    val errors: List<ErrorCount> = emptyList()
) {
    val successRate: Double
        get() = if (total == 0) 0.0 else done.toDouble() / total

    val problemRate: Double
        get() = if (total == 0) 0.0 else (failed + cancelled).toDouble() / total

    val hasProblems: Boolean get() = failed > 0 || cancelled > 0 || toolFailures.isNotEmpty()
}

/**
 * Считает статистику по журналу запусков: долю успеха, упавшие инструменты и
 * повторяющиеся ошибки. Чистый Kotlin — покрывается JVM-тестами.
 */
object RunStats {

    private const val MAX_ERROR_CHARS = 120
    private const val MAX_ERRORS = 5
    private const val MAX_TOOLS = 5

    fun compute(runs: List<RunRecord>): RunDashboard {
        val toolFailures = runs
            .flatMap { run -> run.steps.filter { it.kind == "TOOL" && !it.ok } }
            .groupingBy { it.title.ifBlank { "Инструмент" } }
            .eachCount()
            .map { (tool, count) -> ToolFailure(tool, count) }
            .sortedWith(compareByDescending<ToolFailure> { it.count }.thenBy { it.tool })
            .take(MAX_TOOLS)

        val errors = buildList {
            runs.forEach { run ->
                val message = errorMessage(run)
                if (message.isNotBlank()) add(message)
            }
        }
            .groupingBy { it }
            .eachCount()
            .map { (message, count) -> ErrorCount(message, count) }
            .sortedWith(compareByDescending<ErrorCount> { it.count }.thenBy { it.message })
            .take(MAX_ERRORS)

        return RunDashboard(
            total = runs.size,
            done = runs.count { it.status == "DONE" },
            budget = runs.count { it.status == "BUDGET" },
            failed = runs.count { it.status == "FAILED" },
            cancelled = runs.count { it.status == "CANCELLED" },
            interrupted = runs.count { it.status == "INTERRUPTED" },
            failedSteps = runs.sumOf { it.failedSteps },
            toolFailures = toolFailures,
            errors = errors
        )
    }

    private fun errorMessage(run: RunRecord): String {
        val explicit = run.error.trim()
        if (explicit.isNotEmpty()) return explicit.take(MAX_ERROR_CHARS)
        if (run.status != "FAILED") return ""
        val failedTool = run.steps.firstOrNull { it.kind == "TOOL" && !it.ok }
        return failedTool?.let { "Инструмент: ${it.title}".take(MAX_ERROR_CHARS) } ?: "Ошибка без текста"
    }
}
