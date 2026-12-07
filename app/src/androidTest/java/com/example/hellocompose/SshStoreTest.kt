package com.example.hellocompose

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.ssh.SshServer
import com.example.hellocompose.ssh.SshServerStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SshStoreTest {

    private lateinit var context: Context
    private var savedId: String? = null

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        SshServerStore.init(context)
    }

    @After
    fun tearDown() {
        savedId?.let { SshServerStore.delete(it) }
    }

    @Test
    fun writesSecretsEncrypted() {
        val server = SshServerStore.add(
            SshServer(
                name = "test-ssh",
                host = "example.com",
                port = 2222,
                username = "root",
                password = "p@ssw0rd-plain"
            )
        )
        savedId = server.id

        val raw = File(context.filesDir, "ssh_servers.json").readText()
        assertTrue("пароль должен быть зашифрован", raw.contains("enc:v1:"))
        assertFalse("пароль не должен лежать открытым", raw.contains("p@ssw0rd-plain"))

        val found = SshServerStore.find("test-ssh")
        assertNotNull(found)
        assertEquals("p@ssw0rd-plain", found?.password)
        assertEquals("root@example.com:2222", found?.address)
    }

    @Test
    fun hostKeyIsPinned() {
        val server = SshServerStore.add(
            SshServer(name = "pin-test", host = "host.local", username = "user", password = "p")
        )
        savedId = server.id

        SshServerStore.updateHostKey(server.id, "sha256:abc123")
        val updated = SshServerStore.find(server.id)
        assertEquals("sha256:abc123", updated?.hostKey)
    }
}
