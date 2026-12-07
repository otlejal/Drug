package com.example.hellocompose.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactorTest {

    @Test
    fun redactsApiKeys() {
        val text = "ключ: sk-abcdef1234567890 и AWS AKIAIOSFODNN7EXAMPLE"
        val clean = SecretRedactor.redact(text)
        assertFalse(clean.contains("sk-abcdef1234567890"))
        assertFalse(clean.contains("AKIAIOSFODNN7EXAMPLE"))
        assertTrue(clean.contains("sk-***"))
        assertTrue(clean.contains("AKIA***"))
    }

    @Test
    fun redactsPasswordAssignments() {
        val text = "password=hunter2 token: abcdef123456 api_key = zzz"
        val clean = SecretRedactor.redact(text)
        assertFalse(clean.contains("hunter2"))
        assertFalse(clean.contains("abcdef123456"))
        assertFalse(clean.contains("zzz"))
        assertTrue(clean.contains("password=***"))
        assertTrue(clean.contains("token: ***"))
    }

    @Test
    fun redactsBearerAndJwt() {
        val text = "Authorization: Bearer abc.def.ghi12345678 " +
            "jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghijk"
        val clean = SecretRedactor.redact(text)
        assertFalse(clean.contains("Bearer abc.def.ghi"))
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(clean.contains("Bearer ***"))
    }

    @Test
    fun redactsPrivateKeyBlock() {
        val text = """
            -----BEGIN OPENSSH PRIVATE KEY-----
            b3BlbnNzaC1rZXktdjEAAAAABG5vbmU=
            -----END OPENSSH PRIVATE KEY-----
        """.trimIndent()
        val clean = SecretRedactor.redact(text)
        assertEquals("[private key скрыт]", clean)
    }

    @Test
    fun keepsOrdinaryText() {
        val text = "Задача выполнена, токен-счётчик 42, скидка sk- short"
        assertEquals(text, SecretRedactor.redact(text))
    }
}
