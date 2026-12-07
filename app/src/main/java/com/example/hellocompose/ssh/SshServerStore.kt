package com.example.hellocompose.ssh

import android.content.Context
import com.example.hellocompose.data.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File

/**
 * SSH-серверы в filesDir/ssh_servers.json.
 * Пароли и ключи шифруются Android Keystore; отпечаток ключа сервера
 * дописывается после первого успешного подключения.
 */
object SshServerStore {

    private const val FILE_NAME = "ssh_servers.json"
    private const val MAX_SERVERS = 30

    private val lock = Any()
    private lateinit var file: File
    private lateinit var secrets: SecretStore

    @Volatile
    private var initialized = false

    private val _servers = MutableStateFlow<List<SshServer>>(emptyList())
    val servers: StateFlow<List<SshServer>> = _servers.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            secrets = SecretStore(context.applicationContext)
            _servers.value = load()
            initialized = true
        }
    }

    fun add(server: SshServer): SshServer {
        val withId = if (server.id.isBlank()) server.copy(id = java.util.UUID.randomUUID().toString())
        else server
        synchronized(lock) {
            _servers.value = (listOf(withId) + _servers.value.filterNot { it.id == withId.id })
                .take(MAX_SERVERS)
            persist()
        }
        return withId
    }

    fun update(server: SshServer): Boolean {
        if (!initialized) return false
        synchronized(lock) {
            if (_servers.value.none { it.id == server.id }) return false
            _servers.value = _servers.value.map { if (it.id == server.id) server else it }
            persist()
        }
        return true
    }

    fun delete(id: String) {
        synchronized(lock) {
            _servers.value = _servers.value.filterNot { it.id == id }
            persist()
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        synchronized(lock) {
            val updated = _servers.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            if (updated == _servers.value) return
            _servers.value = updated
            persist()
        }
    }

    /** Запоминает отпечаток ключа сервера после первого подключения (TOFU). */
    fun updateHostKey(id: String, fingerprint: String) {
        if (fingerprint.isBlank()) return
        synchronized(lock) {
            val updated = _servers.value.map {
                if (it.id == id && it.hostKey != fingerprint) it.copy(hostKey = fingerprint) else it
            }
            if (updated == _servers.value) return
            _servers.value = updated
            persist()
        }
    }

    /** Ищет сервер по id, затем по имени (без учёта регистра), затем по user@host. */
    fun find(query: String): SshServer? {
        val wanted = query.trim()
        if (wanted.isEmpty()) return null
        return _servers.value.firstOrNull { it.id == wanted }
            ?: _servers.value.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            ?: _servers.value.firstOrNull { it.address.equals(wanted, ignoreCase = true) }
            ?: _servers.value.firstOrNull { it.host.equals(wanted, ignoreCase = true) }
    }

    /** Короткая сводка для промпта и инструмента list_ssh_servers. */
    fun summary(): String {
        val servers = _servers.value
        if (servers.isEmpty()) return "SSH-серверы не настроены."
        return servers.joinToString("\n") { server ->
            "- ${server.name.ifBlank { "без имени" }}: ${server.address}, " +
                (if (server.keyAuth) "ключ" else "пароль") +
                if (server.enabled) "" else " (выключен)"
        }
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            file.writeText(
                SshServerCodec.encodeList(_servers.value) { secrets.encrypt(it) }
            )
        }.onFailure { Timber.e(it, "Cannot save SSH servers") }
    }

    private fun load(): List<SshServer> {
        if (!file.exists()) return emptyList()
        return runCatching {
            SshServerCodec.decodeList(file.readText()) { secrets.decrypt(it) }
        }.onFailure {
            Timber.e(it, "Cannot load SSH servers")
        }.getOrDefault(emptyList())
    }
}
