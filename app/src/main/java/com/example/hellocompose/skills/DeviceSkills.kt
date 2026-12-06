package com.example.hellocompose.skills

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.view.KeyEvent
import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.device.TorchController
import org.json.JSONArray
import org.json.JSONObject

private fun deviceSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun deviceString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun deviceInt(description: String) =
    JSONObject().put("type", "integer").put("description", description)

private fun deviceBool(description: String) =
    JSONObject().put("type", "boolean").put("description", description)

class OpenAppSkill : Skill {
    override val name = "open_app"
    override val category = "Устройство"
    override val description =
        "Открыть приложение на телефоне по названию (например «YouTube», «Камера», «Telegram»)."
    override val parameters = deviceSchema("name") {
        put("name", deviceString("Название приложения или часть пакета"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("name").trim()
        if (query.isBlank()) return "Ошибка: пустое название приложения"
        val context = DeviceControl.context()
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(intent, 0)
        val match = activities
            .map {
                val label = runCatching { it.loadLabel(pm).toString() }.getOrDefault("")
                val packageName = it.activityInfo.packageName
                val score = when {
                    label.equals(query, ignoreCase = true) -> 100
                    label.startsWith(query, ignoreCase = true) -> 80
                    label.contains(query, ignoreCase = true) -> 60
                    packageName.equals(query, ignoreCase = true) -> 70
                    packageName.contains(query, ignoreCase = true) -> 20
                    else -> 0
                }
                it to score
            }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
            ?: return run {
                val names = activities.mapNotNull {
                    runCatching { it.loadLabel(pm).toString() }.getOrNull()
                }.distinct().take(10)
                "Не нашёл «$query». Доступные: ${names.joinToString(", ")}"
            }
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(
                ComponentName(match.activityInfo.packageName, match.activityInfo.name)
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launch)
            "Открываю ${match.loadLabel(pm)}"
        }.getOrElse { "Не удалось открыть: ${it.message}" }
    }
}

class OpenUrlSkill : Skill {
    override val name = "open_url"
    override val category = "Устройство"
    override val description = "Открыть ссылку http/https в браузере."
    override val parameters = deviceSchema("url") {
        put("url", deviceString("Полный URL"))
    }

    override fun execute(args: JSONObject): String {
        val raw = args.optString("url").trim()
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        if (uri == null || (uri.scheme != "http" && uri.scheme != "https")) {
            return "Ошибка: нужен http/https URL"
        }
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            DeviceControl.context().startActivity(intent)
            "Открываю $raw"
        }.getOrElse { "Не удалось открыть ссылку: ${it.message}" }
    }
}

class SetAlarmSkill : Skill {
    override val name = "set_alarm"
    override val category = "Устройство"
    override val description =
        "Поставить будильник в системных Часах. Для напоминаний используй set_reminder."
    override val parameters = deviceSchema("hour", "minute") {
        put("hour", deviceInt("Час 0–23"))
        put("minute", deviceInt("Минута 0–59"))
        put("label", deviceString("Подпись будильника"))
    }

    override fun execute(args: JSONObject): String {
        val hour = args.optInt("hour", -1)
        val minute = args.optInt("minute", -1)
        if (hour !in 0..23 || minute !in 0..59) return "Ошибка: неверное время"
        val label = args.optString("label").trim()
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
            putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
            putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
            if (label.isNotBlank()) {
                putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            DeviceControl.context().startActivity(intent)
            "Будильник на %02d:%02d поставлен".format(hour, minute)
        }.getOrElse { "Не удалось поставить будильник: ${it.message}" }
    }
}

class SetVolumeSkill : Skill {
    override val name = "set_volume"
    override val category = "Устройство"
    override val description = "Установить громкость медиа в процентах от 0 до 100."
    override val parameters = deviceSchema("percent") {
        put("percent", deviceInt("Громкость 0–100"))
    }

    override fun execute(args: JSONObject): String {
        val percent = args.optInt("percent", -1).coerceIn(0, 100)
        if (percent < 0) return "Ошибка: укажи громкость 0–100"
        val manager = DeviceControl.context().getSystemService(AudioManager::class.java)
            ?: return "Нет доступа к аудио"
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val index = (max * percent / 100f).toInt().coerceIn(0, max)
        manager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
        return "Громкость: $percent%"
    }
}

class TorchSkill : Skill {
    override val name = "torch"
    override val category = "Устройство"
    override val description =
        "Управление фонариком. «включи фонарик» → state=on, «выключи» → state=off, " +
            "«переключи» → state=toggle."
    override val parameters = deviceSchema("state") {
        put(
            "state",
            JSONObject()
                .put("type", "string")
                .put("enum", JSONArray().put("on").put("off").put("toggle"))
                .put("description", "on — включить, off — выключить, toggle — переключить")
        )
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        val state = args.optString("state").trim().lowercase()
        return when (state) {
            "on", "вкл", "включить", "true" -> TorchController.set(context, true)
            "off", "выкл", "выключить", "false" -> TorchController.set(context, false)
            "toggle", "переключить", "" -> TorchController.toggle(context)
            else -> "Ошибка: неизвестное состояние «$state» (on/off/toggle)"
        }
    }
}

class ShareTextSkill : Skill {
    override val name = "share_text"
    override val category = "Устройство"
    override val description = "Отправить текст в другое приложение через «Поделиться»."
    override val parameters = deviceSchema("text") {
        put("text", deviceString("Что отправить"))
    }

    override fun execute(args: JSONObject): String {
        val text = args.optString("text").trim()
        if (text.isBlank()) return "Ошибка: пустой текст"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            DeviceControl.context().startActivity(
                Intent.createChooser(intent, "Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            "Открываю меню «Поделиться»"
        }.getOrElse { "Не удалось поделиться: ${it.message}" }
    }
}

class CopyClipboardSkill : Skill {
    override val name = "copy_clipboard"
    override val category = "Устройство"
    override val description = "Скопировать текст в буфер обмена."
    override val parameters = deviceSchema("text") {
        put("text", deviceString("Что скопировать"))
    }

    override fun execute(args: JSONObject): String {
        val text = args.optString("text")
        if (text.isBlank()) return "Ошибка: пустой текст"
        val manager = DeviceControl.context()
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return "Нет доступа к буферу обмена"
        manager.setPrimaryClip(ClipData.newPlainText("Друг", text))
        return "Скопировано в буфер обмена"
    }
}

class MediaControlSkill : Skill {
    override val name = "media_control"
    override val category = "Устройство"
    override val description = "Управлять воспроизведением: play_pause, next, previous, stop."
    override val parameters = deviceSchema("action") {
        put("action", deviceString("play_pause | next | previous | stop"))
    }

    override fun execute(args: JSONObject): String {
        val action = args.optString("action").trim().lowercase()
        val key = when (action) {
            "play_pause", "pause", "play" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return "Ошибка: неизвестное действие «$action»"
        }
        val manager = DeviceControl.context().getSystemService(AudioManager::class.java)
            ?: return "Нет доступа к аудио"
        val down = KeyEvent(KeyEvent.ACTION_DOWN, key)
        val up = KeyEvent(KeyEvent.ACTION_UP, key)
        return runCatching {
            manager.dispatchMediaKeyEvent(down)
            manager.dispatchMediaKeyEvent(up)
            "Медиа: $action"
        }.getOrElse { "Не удалось отправить медиа-команду: ${it.message}" }
    }
}
