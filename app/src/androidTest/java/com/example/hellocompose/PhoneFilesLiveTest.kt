package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.phone.PhoneFiles
import com.example.hellocompose.skills.SkillRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Живая проверка записи в файлы телефона. Без выданного доступа тест
 * ничего не делает; с доступом (SAF или «все файлы») — пишет, читает и удаляет.
 */
@RunWith(AndroidJUnit4::class)
class PhoneFilesLiveTest {

    @Test
    fun writesReadsAndDeletesWhenAccessGranted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PhoneFiles.init(context)
        if (!PhoneFiles.hasAccess()) return

        val name = "drug-live-test-${System.currentTimeMillis()}.txt"
        try {
            PhoneFiles.write(name, "hello from android")
            assertEquals("hello from android", PhoneFiles.read(name))

            val write = SkillRegistry.execute(
                "write_phone_file",
                JSONObject().put("path", name).put("content", "via skill")
            )
            assertTrue("write_phone_file: $write", write.contains("Файл записан"))
            assertEquals(
                "via skill",
                SkillRegistry.execute("read_phone_file", JSONObject().put("path", name))
            )
        } finally {
            runCatching { PhoneFiles.delete(name) }
        }
    }
}
