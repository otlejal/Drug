package com.example.hellocompose.python

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import timber.log.Timber

/**
 * Встроенный Python (Chaquopy).
 *
 * Запускается лениво, только при первом вызове python_exec. Ограничения
 * (сеть, процессы, таймаут, вывод) задаются в drug_python.py. Это не
 * граница безопасности уровня ОС: код видит файлы приложения, поэтому
 * инструмент по умолчанию требует подтверждения.
 */
object PythonSandbox {

    private const val MAX_CODE = 20_000
    private const val MAX_OUTPUT = 16_000

    private var appContext: Context? = null
    private val lock = Any()

    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    fun execute(
        code: String,
        timeoutSeconds: Int = 10,
        allowNetwork: Boolean = false,
        allowProcesses: Boolean = false
    ): String {
        if (code.isBlank()) return "Ошибка: пустой код Python."
        if (code.length > MAX_CODE) return "Ошибка: код больше $MAX_CODE символов."
        val context = appContext ?: return "Ошибка: Python не инициализирован."
        return runCatching {
            ensureStarted(context)
            val module = Python.getInstance().getModule("drug_python")
            val raw = module.callAttr(
                "run",
                code,
                timeoutSeconds.coerceIn(1, 60),
                allowNetwork,
                allowProcesses
            ).toString()
            val json = JSONObject(raw)
            if (json.optBoolean("ok")) {
                json.optString("output").take(MAX_OUTPUT).ifBlank { "(нет вывода)" }
            } else {
                "Ошибка Python: " + json.optString("error").take(MAX_OUTPUT)
            }
        }.getOrElse {
            Timber.w(it, "Python execution failed")
            "Ошибка Python: ${it.message ?: it.javaClass.simpleName}"
        }
    }

    /** Проверка для настроек: запускает короткий код и возвращает отчёт. */
    fun selfTest(): String = execute(
        "import sys\nprint('Python', sys.version.split()[0])\nprint('2 + 2 =', 2 + 2)",
        timeoutSeconds = 15
    )

    private fun ensureStarted(context: Context) {
        if (Python.isStarted()) return
        synchronized(lock) {
            if (Python.isStarted()) return
            Python.start(AndroidPlatform(context))
        }
    }
}
