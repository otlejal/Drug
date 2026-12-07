package com.example.hellocompose.python

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PythonSandboxTest {

    @Test
    fun runsCodeAndCapturesOutput() {
        val output = PythonSandbox.execute("print(2 + 2)\nprint('привет')")
        assertTrue("вывод: $output", output.contains("4"))
        assertTrue("вывод: $output", output.contains("привет"))
    }

    @Test
    fun reportsPythonError() {
        val output = PythonSandbox.execute("raise ValueError('boom')")
        assertTrue("вывод: $output", output.startsWith("Ошибка Python"))
        assertTrue("вывод: $output", output.contains("boom"))
    }

    @Test
    fun blocksNetworkAndProcesses() {
        val network = PythonSandbox.execute("import socket")
        assertTrue("вывод: $network", network.startsWith("Ошибка Python"))
        assertTrue("вывод: $network", network.contains("отключён"))

        val process = PythonSandbox.execute("import os\nos.system('echo hi')")
        assertTrue("вывод: $process", process.startsWith("Ошибка Python"))
        assertTrue("вывод: $process", process.contains("отключён"))
    }

    @Test
    fun allowsNetworkWhenEnabled() {
        val output = PythonSandbox.execute(
            "import socket\nprint('network ok')",
            allowNetwork = true
        )
        assertTrue("вывод: $output", output.contains("network ok"))
    }

    @Test
    fun allowsProcessesWhenEnabled() {
        val output = PythonSandbox.execute(
            "import subprocess\nprint('process ok')",
            allowProcesses = true
        )
        assertTrue("вывод: $output", output.contains("process ok"))
    }

    @Test
    fun networkIsBlockedAgainWhenDisabled() {
        PythonSandbox.execute("import socket\nprint('ok')", allowNetwork = true)
        val output = PythonSandbox.execute("import socket")
        assertTrue("вывод: $output", output.startsWith("Ошибка Python"))
        assertTrue("вывод: $output", output.contains("отключён"))
    }

    @Test
    fun stopsInfiniteLoopByTimeout() {
        val started = System.currentTimeMillis()
        val output = PythonSandbox.execute("while True:\n    pass", timeoutSeconds = 2)
        val elapsed = System.currentTimeMillis() - started

        assertTrue("вывод: $output", output.contains("Превышено время"))
        assertTrue("остановился за $elapsed мс", elapsed < 15_000)
    }

    @Test
    fun respectsConfiguredOutputLimit() {
        val output = PythonSandbox.execute(
            "print('x' * 5000)",
            maxOutputChars = 600
        )
        assertTrue("длина вывода ${output.length}", output.length <= 600)
    }

    @Test
    fun respectsConfiguredCodeLimit() {
        val code = "print('x')\n".repeat(300)
        val output = PythonSandbox.execute(code, maxCodeChars = 1_000)
        assertTrue("вывод: $output", output.contains("код больше 1000"))
    }
}
