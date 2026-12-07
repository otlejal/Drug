package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.skills.SkillRegistry
import com.example.hellocompose.ssh.SshServer
import com.example.hellocompose.ssh.SshServerStore
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Живая проверка инструмента ssh_exec на устройстве против внешнего SSH-сервера.
 *
 * По умолчанию тест ничего не делает. Запуск с сервером:
 * ```
 * ./gradlew connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.example.hellocompose.SshSkillLiveTest \
 *   -Pandroid.testInstrumentationRunnerArguments.sshHost=10.0.2.2 \
 *   -Pandroid.testInstrumentationRunnerArguments.sshPort=2222 \
 *   -Pandroid.testInstrumentationRunnerArguments.sshUser=test \
 *   -Pandroid.testInstrumentationRunnerArguments.sshPassword=test
 * ```
 */
@RunWith(AndroidJUnit4::class)
class SshSkillLiveTest {

    @Test
    fun executesCommandThroughSkill() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("sshHost")?.takeIf { it.isNotBlank() } ?: return
        val port = args.getString("sshPort")?.toIntOrNull() ?: 22
        val user = args.getString("sshUser") ?: "test"
        val password = args.getString("sshPassword") ?: "test"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SshServerStore.init(context)

        val server = SshServerStore.add(
            SshServer(
                name = "live-ssh-test",
                host = host,
                port = port,
                username = user,
                password = password
            )
        )
        try {
            val result = SkillRegistry.execute(
                "ssh_exec",
                JSONObject()
                    .put("server", "live-ssh-test")
                    .put("command", "echo live-skill-ok")
            )
            assertTrue("Неожиданный результат: $result", result.contains("hello from vps"))
        } finally {
            SshServerStore.delete(server.id)
        }
    }
}
