package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.skills.Sandbox
import com.example.hellocompose.skills.SkillRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SandboxTest {

    private val tag = "sandbox-test-${System.currentTimeMillis()}"

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        Sandbox.init(context)
    }

    @After
    fun tearDown() {
        Sandbox.root().listFiles { file -> file.name.startsWith(tag) }?.forEach {
            runCatching { it.delete() }
        }
    }

    @Test
    fun doesNotSilentlyOverwriteFiles() {
        val first = SkillRegistry.execute(
            "write_file",
            JSONObject().put("name", "$tag.txt").put("content", "first")
        )
        val second = SkillRegistry.execute(
            "write_file",
            JSONObject().put("name", "$tag.txt").put("content", "second")
        )

        assertTrue("Первый файл: $first", first.contains("$tag.txt"))
        assertTrue("Второй файл: $second", second.contains("$tag (2).txt"))
        assertTrue(Sandbox.root().resolve("$tag.txt").readText() == "first")
        assertTrue(Sandbox.root().resolve("$tag (2).txt").readText() == "second")
    }
}
