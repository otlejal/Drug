package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.ssh.SshClient
import com.example.hellocompose.ssh.SshServer
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * JSch и BouncyCastle должны загружаться и работать на Android:
 * проверяем классы ed25519/curve25519 и то, что клиент доходит до сокета
 * и возвращает понятную ошибку вместо краха.
 */
@RunWith(AndroidJUnit4::class)
class SshRuntimeTest {

    @Test
    fun bouncyCastleAlgorithmsArePackaged() {
        Class.forName("org.bouncycastle.crypto.signers.Ed25519Signer")
        Class.forName("org.bouncycastle.crypto.agreement.X25519Agreement")
        Class.forName("com.jcraft.jsch.bc.SignatureEdDSA")
        Class.forName("com.jcraft.jsch.bc.XDH")
    }

    @Test
    fun jschReportsRefusedConnectionInsteadOfCrashing() {
        val server = SshServer(
            name = "refused",
            host = "127.0.0.1",
            port = 1,
            username = "tester",
            password = "secret"
        )
        val error = SshClient.test(server)
        assertNotNull("Должна быть ошибка подключения", error)
        val message = error.orEmpty()
        assertTrue("Ошибка не должна быть про отсутствующие классы: $message", !message.contains("NoClassDefFound"))
        assertTrue("Ошибка не должна быть про инициализацию: $message", !message.contains("ExceptionInInitializer"))
        assertTrue("Ожидалась ошибка соединения: $message", message.contains("Сервер отклонил") || message.contains("SSH"))
    }
}
