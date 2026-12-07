package com.example.hellocompose.skills

import com.example.hellocompose.ssh.SshClient
import com.example.hellocompose.ssh.SshException
import com.example.hellocompose.ssh.SshFormat
import com.example.hellocompose.ssh.SshServer
import com.example.hellocompose.ssh.SshServerStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun sshSchema(required: List<String>, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun sshString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun serverParam(description: String = "Название или id SSH-сервера") =
    sshString(description)

private fun resolveServer(query: String): SshServer? =
    SshServerStore.find(query)

private fun unknownServer(query: String): String {
    val available = SshServerStore.servers.value
    return if (available.isEmpty()) {
        "SSH-сервер «$query» не найден: ни один сервер не настроен. " +
            "Откройте Настройки → SSH-серверы и добавьте сервер."
    } else {
        "SSH-сервер «$query» не найден. Доступны: " +
            available.joinToString("; ") { "${it.displayName} (${it.address})" }
    }
}

/** Список настроенных серверов без секретов. */
class SshListSkill : Skill {
    override val name = "list_ssh_servers"
    override val category = "SSH"
    override val description =
        "Показать настроенные SSH-серверы: название, пользователь, хост, порт, тип входа " +
            "и включён ли сервер. Пароли и ключи не показываются."
    override val parameters = sshSchema(emptyList())

    override fun execute(args: JSONObject): String {
        val servers = SshServerStore.servers.value
        if (servers.isEmpty()) {
            return "SSH-серверы не настроены. Пользователь может добавить их в " +
                "Настройки → SSH-серверы."
        }
        return buildString {
            append("SSH-серверы (${servers.count { it.enabled }} из ${servers.size} включены):\n")
            servers.forEach { server ->
                append("- ").append(server.displayName)
                append(": ").append(server.address)
                append(" · ").append(if (server.keyAuth) "вход по ключу" else "вход по паролю")
                if (server.workingDir.isNotBlank()) append(" · папка ").append(server.workingDir)
                if (!server.enabled) append(" · выключен")
                append("\n")
            }
            append("Для команд используйте ssh_exec(server=…, command=…).")
        }
    }
}

/** Выполнение команды на настроенном сервере. */
class SshExecSkill : Skill {
    override val name = "ssh_exec"
    override val category = "SSH"
    override val description =
        "Выполнить команду на настроенном SSH-сервере. server — название или id из " +
            "list_ssh_servers. Используй только по явной просьбе пользователя; не запускай " +
            "удаление, перезапись, перезагрузку и другие необратимые команды без подтверждения. " +
            "Не выводи пароли и ключи. Вывод ограничен 16 КБ."
    override val parameters = sshSchema(listOf("server", "command")) {
        put("server", serverParam())
        put(
            "command",
            sshString("Команда оболочки, например: uptime или docker ps")
        )
        put(
            "timeout_seconds",
            JSONObject()
                .put("type", "integer")
                .put("description", "Таймаут в секундах (2–120, по умолчанию 30)")
        )
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("server").trim()
        if (query.isEmpty()) return "Укажите сервер: name или id из list_ssh_servers."
        val server = resolveServer(query) ?: return unknownServer(query)
        if (!server.enabled) return "SSH-сервер «${server.displayName}» выключен в настройках."
        val command = args.optString("command").trim()
        if (command.isEmpty()) return "Укажите команду."
        val timeout = (args.optDouble("timeout_seconds", 30.0) * 1000).toInt()
        return try {
            val result = SshClient.exec(server, command, timeout)
            SshFormat.exec(result, server.displayName)
        } catch (e: SshException) {
            "Ошибка SSH (${server.displayName}): ${e.message}"
        } catch (e: Exception) {
            "Ошибка SSH (${server.displayName}): ${e.message ?: "неизвестная ошибка"}"
        }
    }
}

/** Отправка файла из песочницы на сервер. */
class SshUploadSkill : Skill {
    override val name = "ssh_upload"
    override val category = "SSH"
    override val description =
        "Загрузить файл из песочницы приложения на SSH-сервер по SFTP. " +
            "local_path — имя файла из list_files, remote_path — абсолютный путь на сервере. " +
            "Размер до 5 МБ."
    override val parameters = sshSchema(listOf("server", "local_path", "remote_path")) {
        put("server", serverParam())
        put("local_path", sshString("Имя файла в песочнице приложения"))
        put("remote_path", sshString("Абсолютный путь на сервере, например /home/user/report.txt"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("server").trim()
        if (query.isEmpty()) return "Укажите сервер."
        val server = resolveServer(query) ?: return unknownServer(query)
        if (!server.enabled) return "SSH-сервер «${server.displayName}» выключен в настройках."
        val localName = args.optString("local_path").trim()
        if (localName.isEmpty()) return "Укажите файл в песочнице (list_files)."
        val remote = args.optString("remote_path").trim()
        if (remote.isEmpty()) return "Укажите абсолютный путь на сервере."
        val file: File = Sandbox.resolve(localName)
        if (!file.exists()) return "Файл не найден в песочнице: $localName"
        return try {
            val bytes = SshClient.upload(server, file, remote)
            "Загружено на ${server.displayName}: $remote (${formatKb(bytes)})."
        } catch (e: SshException) {
            "Ошибка загрузки (${server.displayName}): ${e.message}"
        } catch (e: Exception) {
            "Ошибка загрузки (${server.displayName}): ${e.message ?: "неизвестная ошибка"}"
        }
    }
}

/** Скачивание файла с сервера в песочницу. */
class SshDownloadSkill : Skill {
    override val name = "ssh_download"
    override val category = "SSH"
    override val description =
        "Скачать файл с SSH-сервера по SFTP в песочницу приложения. " +
            "remote_path — абсолютный путь на сервере, local_name — имя файла в песочнице " +
            "(по умолчанию как на сервере). Размер до 5 МБ; после скачивания можно " +
            "прочитать файл через read_file."
    override val parameters = sshSchema(listOf("server", "remote_path")) {
        put("server", serverParam())
        put("remote_path", sshString("Абсолютный путь на сервере"))
        put("local_name", sshString("Имя файла в песочнице (необязательно)"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("server").trim()
        if (query.isEmpty()) return "Укажите сервер."
        val server = resolveServer(query) ?: return unknownServer(query)
        if (!server.enabled) return "SSH-сервер «${server.displayName}» выключен в настройках."
        val remote = args.optString("remote_path").trim()
        if (remote.isEmpty()) return "Укажите абсолютный путь на сервере."
        val name = args.optString("local_name").trim()
            .ifBlank { remote.substringAfterLast('/') }
            .ifBlank { "remote-file" }
        val local = Sandbox.resolve(name)
        return try {
            val bytes = SshClient.download(server, remote, local)
            "Скачано с ${server.displayName}: ${local.name} (${formatKb(bytes)}). " +
                "Файл лежит в песочнице приложения."
        } catch (e: SshException) {
            "Ошибка скачивания (${server.displayName}): ${e.message}"
        } catch (e: Exception) {
            "Ошибка скачивания (${server.displayName}): ${e.message ?: "неизвестная ошибка"}"
        }
    }
}

private fun formatKb(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format(java.util.Locale.US, "%.1f МБ", bytes / 1024.0 / 1024.0)
}
