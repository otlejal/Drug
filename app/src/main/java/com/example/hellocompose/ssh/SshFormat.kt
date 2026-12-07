package com.example.hellocompose.ssh

/** Форматирование результата SSH для модели: компактно, с пометкой об усечении. */
object SshFormat {

    const val MAX_RESULT_CHARS = 16_000

    fun truncate(text: String, limit: Int = MAX_RESULT_CHARS): Pair<String, Boolean> {
        if (text.length <= limit) return text to false
        return text.take(limit) to true
    }

    fun exec(result: SshClient.ExecResult, server: String): String {
        val (stdout, outCut) = truncate(result.stdout.trimEnd())
        val (stderr, errCut) = truncate(result.stderr.trimEnd(), 4_000)
        return buildString {
            append("Сервер: ").append(server)
            append(" · код выхода: ").append(result.exitCode)
            append(" · ").append(formatSeconds(result.elapsedMs))
            if (result.truncated || outCut || errCut) append(" · вывод усечён")
            append("\n")
            if (stdout.isBlank() && stderr.isBlank()) {
                append("Команда выполнена, вывода нет.")
            } else {
                if (stdout.isNotBlank()) {
                    append("stdout:\n").append(stdout)
                    if (outCut || result.truncated) append("\n…(обрезано)")
                    append("\n")
                }
                if (stderr.isNotBlank()) {
                    append("stderr:\n").append(stderr)
                    if (errCut) append("\n…(обрезано)")
                    append("\n")
                }
            }
        }.trimEnd()
    }

    fun formatSeconds(ms: Long): String {
        val tenths = (ms / 100.0).toInt()
        return "${tenths / 10},${tenths % 10} с"
    }
}
