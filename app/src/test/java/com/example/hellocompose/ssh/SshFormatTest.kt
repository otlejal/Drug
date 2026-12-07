package com.example.hellocompose.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SshFormatTest {

    @Test
    fun truncatesLongOutput() {
        val (text, cut) = SshFormat.truncate("abcdef", 3)
        assertEquals("abc", text)
        assertTrue(cut)
    }

    @Test
    fun keepsShortOutputAsIs() {
        val (text, cut) = SshFormat.truncate("ok", 10)
        assertEquals("ok", text)
        assertFalse(cut)
    }

    @Test
    fun formatsExecWithExitCodeAndStdout() {
        val text = SshFormat.exec(
            SshClient.ExecResult(
                exitCode = 0,
                stdout = "hello\n",
                stderr = "",
                elapsedMs = 1234,
                truncated = false
            ),
            server = "VPS"
        )

        assertTrue(text.contains("Сервер: VPS"))
        assertTrue(text.contains("код выхода: 0"))
        assertTrue(text.contains("1,2 с"))
        assertTrue(text.contains("stdout:\nhello"))
        assertFalse(text.contains("stderr:"))
    }

    @Test
    fun mentionsEmptyOutput() {
        val text = SshFormat.exec(
            SshClient.ExecResult(0, "", "", 10, false),
            server = "VPS"
        )
        assertTrue(text.contains("вывода нет"))
    }

    @Test
    fun marksTruncatedOutput() {
        val text = SshFormat.exec(
            SshClient.ExecResult(0, "x", "", 10, truncated = true),
            server = "VPS"
        )
        assertTrue(text.contains("вывод усечён"))
    }

    @Test
    fun fingerprintIsStableSha256() {
        assertEquals(
            "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            SshClient.fingerprint("abc".toByteArray())
        )
    }
}
