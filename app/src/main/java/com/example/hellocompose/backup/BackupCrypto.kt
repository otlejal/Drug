package com.example.hellocompose.backup

import org.bouncycastle.util.encoders.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Парольное шифрование ручной резервной копии.
 *
 * Формат: JSON-конверт `drug-backup-enc` с PBKDF2-солью, IV и AES-256-GCM
 * шифротекстом. Пароль нигде не хранится; без него файл не открыть.
 * Base64 — из BouncyCastle, чтобы работать и на Android 7, и в JVM-тестах.
 */
object BackupCrypto {

    const val FORMAT = "drug-backup-enc"
    const val MIN_PASSWORD = 8

    private const val VERSION = 1
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KDF_SHA256 = "PBKDF2WithHmacSHA256"
    private const val KDF_SHA1 = "PBKDF2WithHmacSHA1"

    private val random = SecureRandom()
    private val formatMarker = Regex(
        "\"format\"\\s*:\\s*\"" + Regex.escape(FORMAT) + "\""
    )

    fun isEncrypted(raw: String): Boolean = formatMarker.containsMatchIn(raw)

    fun encrypt(plain: String, password: String): String {
        require(password.length >= MIN_PASSWORD) {
            "Пароль должен быть не короче $MIN_PASSWORD символов"
        }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val kdf = preferredKdf()
        val key = deriveKey(password, salt, kdf, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("kdf", kdf)
            .put("iterations", ITERATIONS)
            .put("salt", Base64.toBase64String(salt))
            .put("iv", Base64.toBase64String(iv))
            .put("data", Base64.toBase64String(data))
            .toString()
    }

    /** null — неверный пароль или повреждённый файл. */
    fun decrypt(raw: String, password: String): String? = runCatching {
        val root = JSONObject(raw)
        if (root.optString("format") != FORMAT) return null
        if (root.optInt("version", 0) > VERSION) return null
        val kdf = root.optString("kdf").ifBlank { KDF_SHA1 }
        val iterations = root.optInt("iterations", ITERATIONS)
            .coerceIn(10_000, 2_000_000)
        val salt = Base64.decode(root.optString("salt"))
        val iv = Base64.decode(root.optString("iv"))
        val data = Base64.decode(root.optString("data"))
        if (salt.size < 8 || iv.size < 12 || data.isEmpty()) return null
        val key = deriveKey(password, salt, kdf, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    }.getOrNull()

    private fun preferredKdf(): String = runCatching {
        SecretKeyFactory.getInstance(KDF_SHA256)
        KDF_SHA256
    }.getOrDefault(KDF_SHA1)

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        kdf: String,
        iterations: Int
    ): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(kdf)
        val encoded = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(encoded, "AES")
    }
}
