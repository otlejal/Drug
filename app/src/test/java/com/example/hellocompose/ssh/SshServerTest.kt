package com.example.hellocompose.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshServerTest {

    private fun passwordServer() = SshServer(
        id = "s1",
        name = "VPS",
        host = "example.com",
        port = 22,
        username = "root",
        auth = SshServer.AUTH_PASSWORD,
        password = "secret"
    )

    private val key = """
        -----BEGIN OPENSSH PRIVATE KEY-----
        b3BlbnNzaC1rZXktdjEAAAAABG5vbmUAAAAEbm9uZQAAAAAAAAABAAAAMwAAAAtz
        c2gtZWQyNTUxOQAAACBkZXZlbG9wbWVudC1vbmx5LWtleS1ub3QtcmVhbA==
        -----END OPENSSH PRIVATE KEY-----
    """.trimIndent()

    @Test
    fun acceptsCompletePasswordServer() {
        assertNull(passwordServer().validate())
    }

    @Test
    fun rejectsMissingFields() {
        assertEquals("Введите название сервера", passwordServer().copy(name = "").validate())
        assertEquals("Введите хост", passwordServer().copy(host = " ").validate())
        assertEquals("Введите пользователя", passwordServer().copy(username = "").validate())
        assertEquals(
            "Порт должен быть от 1 до 65535",
            passwordServer().copy(port = 0).validate()
        )
        assertEquals("Введите пароль", passwordServer().copy(password = "").validate())
    }

    @Test
    fun rejectsMalformedHost() {
        assertEquals(
            "Хост должен быть именем или IP без http:// и пробелов",
            passwordServer().copy(host = "http://example.com").validate()
        )
        assertEquals(
            "Хост должен быть именем или IP без http:// и пробелов",
            passwordServer().copy(host = "my server").validate()
        )
    }

    @Test
    fun keyAuthNeedsKey() {
        val keyServer = passwordServer().copy(
            auth = SshServer.AUTH_KEY,
            password = "",
            privateKey = ""
        )
        assertEquals("Вставьте приватный ключ", keyServer.validate())
        assertEquals("Это не похоже на приватный ключ (PEM/OpenSSH)", keyServer.copy(privateKey = "abc").validate())
        assertNull(keyServer.copy(privateKey = key).validate())
    }

    @Test
    fun workingDirMustBeAbsolute() {
        assertEquals(
            "Рабочая папка должна начинаться с / или ~",
            passwordServer().copy(workingDir = "home/user").validate()
        )
        assertNull(passwordServer().copy(workingDir = "/home/user").validate())
        assertNull(passwordServer().copy(workingDir = "~/app").validate())
    }

    @Test
    fun addressOmitsDefaultPort() {
        assertEquals("root@example.com", passwordServer().address)
        assertEquals("root@example.com:2222", passwordServer().copy(port = 2222).address)
        assertEquals("VPS", passwordServer().displayName)
    }

    @Test
    fun codecRoundTripsAndEncryptsSecrets() {
        val original = passwordServer().copy(
            hostKey = "sha256:abc",
            workingDir = "/srv",
            enabled = false
        )
        val raw = SshServerCodec.encodeList(listOf(original)) { "enc:$it" }

        assertTrue(raw.contains("enc:secret"))
        assertTrue(!raw.contains("\"password\":\"secret\""))

        val decoded = SshServerCodec.decodeList(raw) { it.removePrefix("enc:") }.single()
        assertEquals(original, decoded)
    }

    @Test
    fun codecKeepsKeyAndPassphrase() {
        val original = passwordServer().copy(
            auth = SshServer.AUTH_KEY,
            password = "",
            privateKey = key,
            passphrase = "phrase"
        )
        val decoded = SshServerCodec.decodeList(
            SshServerCodec.encodeList(listOf(original)) { "enc:$it" }
        ) { it.removePrefix("enc:") }.single()

        assertEquals(SshServer.AUTH_KEY, decoded.auth)
        assertEquals(key, decoded.privateKey)
        assertEquals("phrase", decoded.passphrase)
    }

    @Test
    fun codecIgnoresBrokenJsonAndBadEntries() {
        assertTrue(SshServerCodec.decodeList("") { it }.isEmpty())
        assertTrue(SshServerCodec.decodeList("not json") { it }.isEmpty())
        assertTrue(
            SshServerCodec.decodeList(
                """{"servers":[{"name":"без хоста","username":"root"}]}"""
            ) { it }.isEmpty()
        )
    }
}
