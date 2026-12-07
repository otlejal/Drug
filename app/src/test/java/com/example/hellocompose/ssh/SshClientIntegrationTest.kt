package com.example.hellocompose.ssh

import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.session.ServerSession
import org.apache.sshd.server.shell.ProcessShellCommandFactory
import org.apache.sshd.sftp.server.SftpSubsystemFactory
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Живой прогон SSH-клиента против встроенного сервера Apache MINA SSHD:
 * пароль, выполнение команды, код выхода и SFTP в обе стороны.
 */
class SshClientIntegrationTest {

    private lateinit var server: SshServer
    private lateinit var root: File

    @Before
    fun startServer() {
        root = Files.createTempDirectory("ssh-root").toFile()
        server = SshServer.setUpDefaultServer().apply {
            host = "127.0.0.1"
            port = 0
            keyPairProvider = SimpleGeneratorHostKeyProvider()
            passwordAuthenticator = object : PasswordAuthenticator {
                override fun authenticate(
                    username: String,
                    password: String,
                    session: ServerSession
                ): Boolean = username == "tester" && password == "secret"
            }
            subsystemFactories = listOf(SftpSubsystemFactory())
            commandFactory = ProcessShellCommandFactory.INSTANCE
            fileSystemFactory = VirtualFileSystemFactory(root.toPath())
        }
        server.start()
    }

    @After
    fun stopServer() {
        runCatching { server.stop(true) }
        root.deleteRecursively()
    }

    private fun settings() = SshServer(
        name = "local",
        host = "127.0.0.1",
        port = server.port,
        username = "tester",
        password = "secret"
    )

    @Test
    fun runsCommandAndReturnsOutput() {
        val result = SshClient.exec(settings(), "echo hello")
        assertEquals(0, result.exitCode)
        assertTrue(result.stdout.contains("hello"))
    }

    @Test
    fun reportsNonZeroExitCode() {
        val result = SshClient.exec(settings(), "exit 3")
        assertEquals(3, result.exitCode)
    }

    @Test
    fun rejectsWrongPassword() {
        try {
            SshClient.exec(settings().copy(password = "wrong"), "echo nope")
            fail("Ожидалось исключение")
        } catch (e: SshException) {
            assertTrue(e.message.orEmpty().contains("Не удалось войти"))
        }
    }

    @Test
    fun uploadsAndDownloadsFile() {
        val local = File(root, "upload-src.txt").apply { writeText("payload-42") }
        val uploaded = SshClient.upload(settings(), local, "/remote.txt")
        assertEquals("payload-42".length.toLong(), uploaded)
        assertEquals("payload-42", File(root, "remote.txt").readText())

        val target = File(root, "download-dst.txt")
        val downloaded = SshClient.download(settings(), "/remote.txt", target)
        assertEquals("payload-42".length.toLong(), downloaded)
        assertEquals("payload-42", target.readText())
    }

    @Test
    fun rejectsRelativeRemotePath() {
        try {
            SshClient.download(settings(), "remote.txt", File(root, "x"))
            fail("Ожидалось исключение")
        } catch (e: SshException) {
            assertTrue(e.message.orEmpty().contains("абсолютным"))
        }
    }
}
