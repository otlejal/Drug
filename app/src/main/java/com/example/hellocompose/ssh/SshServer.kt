package com.example.hellocompose.ssh

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Настроенный SSH-сервер. Пароль, приватный ключ и парольная фраза
 * хранятся в зашифрованном виде (Android Keystore), в памяти — открытыми.
 *
 * [hostKey] — отпечаток ключа сервера (TOFU): при первом подключении
 * запоминается, при изменении подключение блокируется.
 */
data class SshServer(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    /** "password" | "key". */
    val auth: String = AUTH_PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val hostKey: String = "",
    val workingDir: String = "",
    val enabled: Boolean = true
) {
    val keyAuth: Boolean get() = auth == AUTH_KEY

    /** user@host[:port] — короткая подпись. */
    val address: String
        get() = if (port == DEFAULT_PORT) "$username@$host" else "$username@$host:$port"

    val displayName: String get() = name.ifBlank { address }

    /** null — конфигурация корректна; иначе текст ошибки. */
    fun validate(): String? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return "Введите название сервера"
        if (cleanName.length > 80) return "Название слишком длинное"
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return "Введите хост"
        if (cleanHost.length > 255) return "Хост слишком длинный"
        if (cleanHost.any { it.isWhitespace() } || cleanHost.contains("://")) {
            return "Хост должен быть именем или IP без http:// и пробелов"
        }
        if (port !in 1..65535) return "Порт должен быть от 1 до 65535"
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) return "Введите пользователя"
        if (cleanUser.length > 64 || cleanUser.any { it.isWhitespace() }) {
            return "Пользователь без пробелов, до 64 символов"
        }
        if (workingDir.isNotBlank()) {
            val dir = workingDir.trim()
            if (!dir.startsWith("/") && !dir.startsWith("~")) {
                return "Рабочая папка должна начинаться с / или ~"
            }
            if (dir.any { it == '\n' || it == '\r' || it == '\u0000' }) {
                return "Рабочая папка содержит недопустимые символы"
            }
        }
        return when (auth) {
            AUTH_PASSWORD -> if (password.isEmpty()) "Введите пароль" else null
            AUTH_KEY -> when {
                privateKey.isBlank() -> "Вставьте приватный ключ"
                privateKey.length > MAX_KEY_CHARS -> "Ключ слишком большой"
                !privateKey.contains("PRIVATE KEY") -> "Это не похоже на приватный ключ (PEM/OpenSSH)"
                else -> null
            }
            else -> "Неизвестный способ входа"
        }
    }

    companion object {
        const val AUTH_PASSWORD = "password"
        const val AUTH_KEY = "key"
        const val DEFAULT_PORT = 22
        const val MAX_KEY_CHARS = 20_000
    }
}

/**
 * JSON для filesDir/ssh_servers.json. Шифрование передаётся снаружи,
 * чтобы кодек тестировался без Android Keystore.
 */
object SshServerCodec {

    fun encodeList(servers: List<SshServer>, encrypt: (String) -> String): String =
        JSONObject()
            .put("version", 1)
            .put(
                "servers",
                JSONArray().apply {
                    servers.forEach { put(encode(it, encrypt)) }
                }
            )
            .toString()

    fun decodeList(raw: String, decrypt: (String) -> String): List<SshServer> {
        if (raw.isBlank()) return emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("servers") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                decode(obj, decrypt)?.let { add(it) }
            }
        }
    }

    fun encode(server: SshServer, encrypt: (String) -> String): JSONObject =
        JSONObject()
            .put("id", server.id)
            .put("name", server.name)
            .put("host", server.host)
            .put("port", server.port)
            .put("username", server.username)
            .put("auth", server.auth)
            .put("password", encrypt(server.password))
            .put("privateKey", encrypt(server.privateKey))
            .put("passphrase", encrypt(server.passphrase))
            .put("hostKey", server.hostKey)
            .put("workingDir", server.workingDir)
            .put("enabled", server.enabled)

    fun decode(obj: JSONObject, decrypt: (String) -> String): SshServer? {
        val host = obj.optString("host").trim()
        val username = obj.optString("username").trim()
        if (host.isEmpty() || username.isEmpty()) return null
        return SshServer(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = obj.optString("name"),
            host = host,
            port = obj.optInt("port", SshServer.DEFAULT_PORT)
                .coerceIn(1, 65535),
            username = username,
            auth = obj.optString("auth", SshServer.AUTH_PASSWORD).let {
                if (it == SshServer.AUTH_KEY) SshServer.AUTH_KEY else SshServer.AUTH_PASSWORD
            },
            password = decrypt(obj.optString("password")),
            privateKey = decrypt(obj.optString("privateKey")),
            passphrase = decrypt(obj.optString("passphrase")),
            hostKey = obj.optString("hostKey"),
            workingDir = obj.optString("workingDir"),
            enabled = obj.optBoolean("enabled", true)
        )
    }
}
