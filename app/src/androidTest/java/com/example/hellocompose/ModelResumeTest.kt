package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.model.ModelInstaller
import com.example.hellocompose.speech.SpeechModel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ModelResumeTest {

    @Test
    fun continuesDownloadFromPartFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installer = ModelInstaller(context)
        val id = "resume-test"
        val downloads = File(context.filesDir, "downloads")
        val server = MockWebServer()
        server.start()
        try {
            installer.modelDir(id).deleteRecursively()
            downloads.deleteRecursively()

            // Имитируем оборванную загрузку: первые 6 байт уже на диске.
            val partDir = File(downloads, "$id-files/sub").apply { mkdirs() }
            File(partDir, "file.txt.part").writeText("hello ")

            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes 6-10/11")
                    .setBody("world")
            )

            val model = SpeechModel(
                id = id,
                title = "Resume test",
                details = "",
                url = "http://example.invalid/model.zip",
                approxMb = 0,
                fileBaseUrl = server.url("/").toString().trimEnd('/'),
                files = listOf("sub/file.txt")
            )

            installer.download(model) {}

            val request = server.takeRequest()
            assertEquals("bytes=6-", request.getHeader("Range"))
            assertEquals(
                "hello world",
                File(installer.modelDir(id), "sub/file.txt").readText()
            )
        } finally {
            server.shutdown()
            installer.modelDir(id).deleteRecursively()
            downloads.deleteRecursively()
        }
    }
}
