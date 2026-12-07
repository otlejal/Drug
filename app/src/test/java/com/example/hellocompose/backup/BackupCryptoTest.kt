package com.example.hellocompose.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    private val password = "correct horse battery"

    @Test
    fun roundTripsPlainJson() {
        val plain = """{"format":"drug-backup","notes":{"tasks":[]}}"""
        val encrypted = BackupCrypto.encrypt(plain, password)

        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(encrypted.contains("drug-backup\""))
        assertEquals(plain, BackupCrypto.decrypt(encrypted, password))
    }

    @Test
    fun wrongPasswordReturnsNull() {
        val encrypted = BackupCrypto.encrypt("secret", password)
        assertNull(BackupCrypto.decrypt(encrypted, "wrong password"))
    }

    @Test
    fun tamperedFileReturnsNull() {
        val encrypted = BackupCrypto.encrypt("secret", password)
        val tampered = encrypted.replace("\"data\":\"", "\"data\":\"AAAA")
        assertNull(BackupCrypto.decrypt(tampered, password))
    }

    @Test
    fun randomSaltMakesDifferentCiphertexts() {
        val first = BackupCrypto.encrypt("same", password)
        val second = BackupCrypto.encrypt("same", password)
        assertNotEquals(first, second)
        assertEquals("same", BackupCrypto.decrypt(first, password))
        assertEquals("same", BackupCrypto.decrypt(second, password))
    }

    @Test
    fun rejectsShortPasswordAndPlainFormat() {
        assertTrue(runCatching { BackupCrypto.encrypt("x", "short") }.isFailure)
        assertFalse(BackupCrypto.isEncrypted("""{"format":"drug-backup"}"""))
        assertNull(BackupCrypto.decrypt("""{"format":"drug-backup"}""", password))
    }
}
