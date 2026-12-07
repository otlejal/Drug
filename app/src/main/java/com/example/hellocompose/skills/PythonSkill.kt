package com.example.hellocompose.skills

import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.python.PythonSandbox
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * python_exec: вычисления и обработка данных встроенным CPython.
 * Сеть и процессы включаются в настройках, лимиты времени и вывода тоже.
 */
class PythonSkill : Skill {
    override val name = "python_exec"
    override val category = "Python"
    override val description =
        "Выполнить Python-код и вернуть stdout. Для вычислений, разбора текста, " +
            "таблиц и небольших скриптов. Сеть, процессы, таймаут и лимиты вывода " +
            "задаются в настройках Python. Файлы приложения доступны, поэтому не " +
            "выполняй недоверенный код. Используй print() для результата."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject()
                .put("code", JSONObject().put("type", "string")
                    .put("description", "Код Python. Результат выводи через print()."))
                .put("timeout_seconds", JSONObject().put("type", "integer")
                    .put("description", "Таймаут в секундах; по умолчанию из настроек"))
        )
        put("required", JSONArray().put("code"))
    }

    override fun execute(args: JSONObject): String {
        val code = args.optString("code")
        val settings = runBlocking {
            SettingsRepository(DeviceControl.context()).current()
        }
        return PythonSandbox.execute(
            code = code,
            timeoutSeconds = args.optInt("timeout_seconds", settings.pythonTimeoutSeconds),
            allowNetwork = settings.pythonAllowNetwork,
            allowProcesses = settings.pythonAllowProcesses,
            maxCodeChars = settings.pythonMaxCodeChars,
            maxOutputChars = settings.pythonMaxOutputChars,
            maxErrorChars = settings.pythonMaxErrorChars
        )
    }
}
