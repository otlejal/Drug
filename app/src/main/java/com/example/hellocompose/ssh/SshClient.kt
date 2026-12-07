package com.example.hellocompose.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/** Понятная пользователю ошибка SSH-подключения. */
class SshException(message: String) : Exception(message)

/**
 * SSH-клиент на JSch: выполнение команд и передача файлов по SFTP.
 *
 * Ключ сервера проверяется по схеме TOFU: при первом подключении отпечаток
 * запоминается в [SshServerStore], при изменении подключение блокируется.
 */
object SshClient {

    /** Сколько вывода команды отдаём агенту (дальше — пометка об усечении). */
    const val MAX_OUTPUT_BYTES = 16 * 1024

    const val MAX_TRANSFER_BYTES = 5L * 1024 * 1024

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val DEFAULT_COMMAND_TIMEOUT_MS = 30_000
    private const val MAX_COMMAND_TIMEOUT_MS = 120_000

    data class ExecResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val elapsedMs: Long,
        val truncated: Boolean
    )

    /** Выполняет команду; блокирующий вызов, запускать с IO-диспетчера. */
    fun exec(
        server: SshServer,
        command: String,
        timeoutMs: Int = DEFAULT_COMMAND_TIMEOUT_MS
    ): ExecResult {
        if (command.isBlank()) throw SshException("Пустая команда")
        val timeout = timeoutMs.coerceIn(2_000, MAX_COMMAND_TIMEOUT_MS)
        val startedAt = System.currentTimeMillis()
        val session = connect(server)
        var channel: ChannelExec? = null
        try {
            val fullCommand = if (server.workingDir.isBlank()) {
                command
            } else {
                "cd -- ${shellQuote(server.workingDir)} && ($command)"
            }
            val stdout = ByteArrayOutputStream()
            val stderr = ByteArrayOutputStream()
            val execChannel = session.openChannel("exec") as ChannelExec
            channel = execChannel
            execChannel.setCommand(fullCommand)
            execChannel.setInputStream(null)
            execChannel.setErrStream(stderr, false)
            // Поток вывода нужно получить до connect(), иначе быстрый сервер
            // успевает закрыть канал, а данные теряются.
            val input = execChannel.inputStream
            execChannel.connect(CONNECT_TIMEOUT_MS)

            val buffer = ByteArray(8 * 1024)
            var stored = 0
            var truncated = false
            val deadline = System.currentTimeMillis() + timeout
            var closedIdle = 0
            // Неблокирующее чтение: available() + пауза. После закрытия канала
            // даём буферу 100 мс, чтобы не потерять быстрый вывод.
            while (true) {
                var readAny = false
                while (input.available() > 0) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    readAny = true
                    if (stored < MAX_OUTPUT_BYTES) {
                        val take = minOf(read, MAX_OUTPUT_BYTES - stored)
                        stdout.write(buffer, 0, take)
                        stored += take
                        if (take < read) truncated = true
                    } else {
                        truncated = true
                    }
                }
                if (execChannel.isClosed) {
                    if (input.available() > 0) continue
                    if (readAny) closedIdle = 0 else closedIdle += 1
                    if (closedIdle >= 5) break
                    Thread.sleep(20)
                    continue
                }
                closedIdle = 0
                if (System.currentTimeMillis() > deadline) {
                    execChannel.disconnect()
                    throw SshException(
                        "Команда выполнялась дольше ${timeout / 1000} с и была прервана"
                    )
                }
                Thread.sleep(20)
            }

            return ExecResult(
                exitCode = execChannel.exitStatus,
                stdout = stdout.toString(Charsets.UTF_8.name()),
                stderr = stderr.toString(Charsets.UTF_8.name()),
                elapsedMs = System.currentTimeMillis() - startedAt,
                truncated = truncated
            )
        } catch (e: SshException) {
            throw e
        } catch (e: Exception) {
            throw SshException(friendly(e))
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    /** Проверка подключения и аутентификации. null — всё хорошо. */
    fun test(server: SshServer): String? = try {
        val result = exec(server, "echo drug-ok", 15_000)
        if (result.exitCode != 0) {
            "Подключение есть, но команда вернула код ${result.exitCode}: " +
                result.stderr.trim().take(200)
        } else {
            null
        }
    } catch (e: SshException) {
        e.message ?: "Не удалось подключиться"
    }

    /** Загружает локальный файл на сервер. Возвращает число переданных байт. */
    fun upload(server: SshServer, local: File, remotePath: String): Long {
        if (!local.exists() || !local.isFile) throw SshException("Файл не найден: ${local.name}")
        if (local.length() > MAX_TRANSFER_BYTES) {
            throw SshException(
                "Файл больше ${MAX_TRANSFER_BYTES / (1024 * 1024)} МБ — передача отменена"
            )
        }
        val remote = absoluteRemotePath(remotePath)
        val session = connect(server)
        var channel: ChannelSftp? = null
        try {
            channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(CONNECT_TIMEOUT_MS)
            FileInputStream(local).use { stream -> channel.put(stream, remote) }
            return local.length()
        } catch (e: SshException) {
            throw e
        } catch (e: Exception) {
            throw SshException(friendly(e))
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    /** Скачивает файл с сервера в песочницу. Возвращает размер файла. */
    fun download(server: SshServer, remotePath: String, local: File): Long {
        val remote = absoluteRemotePath(remotePath)
        val session = connect(server)
        var channel: ChannelSftp? = null
        try {
            channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(CONNECT_TIMEOUT_MS)
            val attrs = runCatching { channel.stat(remote) }.getOrElse {
                throw SshException("Файл на сервере не найден: $remote")
            }
            if (attrs.size > MAX_TRANSFER_BYTES) {
                throw SshException(
                    "Файл больше ${MAX_TRANSFER_BYTES / (1024 * 1024)} МБ — скачивание отменено"
                )
            }
            local.parentFile?.mkdirs()
            FileOutputStream(local).use { stream -> channel.get(remote, stream) }
            return local.length()
        } catch (e: SshException) {
            throw e
        } catch (e: Exception) {
            throw SshException(friendly(e))
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private fun connect(server: SshServer): Session {
        if (!server.enabled) throw SshException("Сервер «${server.displayName}» выключен")
        val validation = server.validate()
        if (validation != null) throw SshException(validation)
        return try {
            val jsch = JSch()
            if (server.keyAuth) {
                val passphrase = server.passphrase.ifBlank { null }
                jsch.addIdentity(
                    "drug-${server.id}",
                    server.privateKey.toByteArray(Charsets.UTF_8),
                    null,
                    passphrase?.toByteArray(Charsets.UTF_8)
                )
            }
            val session = jsch.getSession(server.username, server.host, server.port)
            if (!server.keyAuth) session.setPassword(server.password)
            session.setConfig("StrictHostKeyChecking", "yes")
            session.hostKeyRepository = PinnedHostKeyRepository(server.hostKey) { fingerprint ->
                SshServerStore.updateHostKey(server.id, fingerprint)
            }
            session.timeout = 30_000
            session.connect(CONNECT_TIMEOUT_MS)
            Timber.i("SSH connected: %s", server.address)
            session
        } catch (e: SshException) {
            throw e
        } catch (e: Exception) {
            throw SshException(friendly(e))
        }
    }

    /** TOFU: первый ключ запоминаем, при изменении — отказ. */
    private class PinnedHostKeyRepository(
        expected: String,
        private val onPinned: (String) -> Unit
    ) : HostKeyRepository {

        @Volatile
        private var pinned: String = expected

        override fun check(host: String, key: ByteArray): Int {
            val actual = fingerprint(key)
            if (pinned.isBlank()) {
                pinned = actual
                runCatching { onPinned(actual) }
                return HostKeyRepository.OK
            }
            return if (pinned == actual) HostKeyRepository.OK else HostKeyRepository.CHANGED
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
        override fun remove(host: String?, type: String?) = Unit
        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID(): String = "drug-pinned"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    internal fun fingerprint(key: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key)
        return "sha256:" + digest.joinToString("") { "%02x".format(it) }
    }

    private fun absoluteRemotePath(path: String): String {
        val clean = path.trim()
        if (clean.isEmpty()) throw SshException("Укажите путь на сервере")
        if (!clean.startsWith("/")) throw SshException("Путь на сервере должен быть абсолютным (начинаться с /)")
        if (clean.contains('\n') || clean.contains('\r')) {
            throw SshException("Недопустимые символы в пути")
        }
        return clean
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun friendly(error: Exception): String {
        val message = error.message.orEmpty()
        val lower = message.lowercase()
        return when {
            lower.contains("auth fail") || lower.contains("auth cancel") ||
                lower.contains("userauth fail") ->
                "Не удалось войти: проверьте пользователя, пароль или ключ."
            lower.contains("hostkey has been changed") ->
                "Отпечаток ключа сервера изменился. Проверьте сервер и обновите его в настройках SSH."
            lower.contains("unknownhostkey") ->
                "Ключ сервера не подтверждён."
            lower.contains("connection refused") ->
                "Сервер отклонил подключение. Проверьте хост и порт."
            lower.contains("timeout") || lower.contains("timed out") ->
                "Сервер не ответил вовремя. Проверьте сеть и порт."
            lower.contains("invalid key") || lower.contains("key is invalid") ->
                "Ключ не подошёл. Используйте ключ RSA или ECDSA в формате PEM/OpenSSH " +
                    "и проверьте парольную фразу."
            lower.contains("algorithm negotiation fail") ->
                "Сервер и приложение не договорились об алгоритмах. Попробуйте ключ RSA."
            lower.contains("no such file") ->
                "Файл на сервере не найден."
            lower.contains("permission denied") ->
                "Нет доступа к файлу на сервере."
            message.isBlank() -> "Ошибка SSH без описания"
            else -> "Ошибка SSH: $message"
        }
    }
}
