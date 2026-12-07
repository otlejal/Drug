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
    fun stopsInfiniteLoopByTimeout() {
        val started = System.currentTimeMillis()
        val output = PythonSandbox.execute("while True:\n    pass", timeoutSeconds = 2)
        val elapsed = System.currentTimeMillis() - started

        assertTrue("вывод: $output", output.contains("Превышено время"))
        assertTrue("остановился за $elapsed мс", elapsed < 15_000)
    }
}
