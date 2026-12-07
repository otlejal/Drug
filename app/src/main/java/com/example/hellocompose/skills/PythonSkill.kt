package com.example.hellocompose.skills

import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.python.PythonSandbox
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * python_exec: вычисления и обработка данных встроенным CPython.
 * Сеть и процессы отключены, вывод ограничен, запуск по подтверждению.
 */
class PythonSkill : Skill {
    override val name = "python_exec"
    override val category = "Python"
    override val description =
        "Выполнить Python-код и вернуть stdout. Для вычислений, разбора текста, " +
            "таблиц и небольших скриптов. Сеть и запуск процессов включаются в " +
            "настройках Python и по умолчанию отключены; таймаут по умолчанию 10 секунд. " +
            "Файлы приложения доступны, поэтому не выполняй недоверенный код. " +
            "Используй print() для результата."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject()
                .put("code", JSONObject().put("type", "string")
                    .put("description", "Код Python. Результат выводи через print()."))
                .put("timeout_seconds", JSONObject().put("type", "integer")
                    .put("description", "1–60 секунд, по умолчанию 10"))
        )
        put("required", JSONArray().put("code"))
    }

    override fun execute(args: JSONObject): String {
        val code = args.optString("code")
        val timeout = if (args.has("timeout_seconds")) {
            args.optInt("timeout_seconds", 10)
        } else {
            10
        }
        val settings = runBlocking {
            SettingsRepository(DeviceControl.context()).current()
        }
        return PythonSandbox.execute(
            code = code,
            timeoutSeconds = timeout,
            allowNetwork = settings.pythonAllowNetwork,
            allowProcesses = settings.pythonAllowProcesses
        )
    }
}
