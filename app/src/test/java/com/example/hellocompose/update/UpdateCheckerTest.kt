package com.example.hellocompose.update

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class UpdateCheckerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun manifest(apkUrl: String, sha: String = "a".repeat(64)) = """
        {
          "versionCode": 39,
          "versionName": "3.27-drug",
          "apkUrl": "$apkUrl",
          "sha256": "$sha",
          "sizeBytes": 1024,
          "notes": "Тест"
        }
    """.trimIndent()

    @Test
    fun fetchesValidManifest() {
        server.enqueue(
            MockResponse().setBody(
                manifest("https://github.com/otlejal/Drug/raw/main/dist/Drug-3.27-drug.apk")
            )
        )
        val checker = UpdateChecker(
            manifestUrl = server.url("/latest.json").toString(),
            fallbackManifestUrl = ""
        )
        val info = checker.fetch()
        assertEquals(39, info?.versionCode)
        assertEquals("3.27-drug", info?.versionName)
    }

    @Test
    fun fallsBackToRawWhenApiFails() {
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(
            MockResponse().setBody(
                manifest("https://github.com/otlejal/Drug/raw/main/dist/Drug-3.27-drug.apk")
            )
        )
        val checker = UpdateChecker(
            manifestUrl = server.url("/api.json").toString(),
            fallbackManifestUrl = server.url("/raw.json").toString()
        )
        assertEquals(39, checker.fetch()?.versionCode)
    }

    @Test
    fun returnsNullOnServerError() {
        server.enqueue(MockResponse().setResponseCode(404))
        val checker = UpdateChecker(
            manifestUrl = server.url("/latest.json").toString(),
            fallbackManifestUrl = ""
        )
        assertNull(checker.fetch())
    }

    @Test
    fun returnsNullOnBrokenJson() {
        server.enqueue(MockResponse().setBody("{oops"))
        val checker = UpdateChecker(
            manifestUrl = server.url("/latest.json").toString(),
            fallbackManifestUrl = ""
        )
        assertNull(checker.fetch())
    }

    @Test
    fun downloadsAndVerifiesHash() {
        val bytes = ByteArray(96 * 1024) { (it % 251).toByte() }
        server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
        val url = server.url("/app.apk").toString()
        val info = UpdateInfo(
            versionCode = 39,
            versionName = "3.27-drug",
            apkUrl = url,
            sha256 = sha256(bytes),
            sizeBytes = bytes.size.toLong()
        )
        val dest = File(folder.root, "updates/app.apk")
        val progress = mutableListOf<Float>()

        UpdateChecker(manifestUrl = url, fallbackManifestUrl = "", urlValidator = { true })
            .download(info, dest) { progress += it }

        assertTrue(dest.exists())
        assertEquals(bytes.size.toLong(), dest.length())
        assertEquals(info.sha256, UpdateChecker.sha256(dest))
        assertEquals(1f, progress.last(), 0.0001f)
    }

    @Test
    fun deletesFileOnHashMismatch() {
        val bytes = ByteArray(4096) { 7 }
        server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
        val url = server.url("/app.apk").toString()
        val info = UpdateInfo(
            versionCode = 39,
            versionName = "3.27-drug",
            apkUrl = url,
            sha256 = "b".repeat(64),
            sizeBytes = bytes.size.toLong()
        )
        val dest = File(folder.root, "updates/bad.apk")
        val checker = UpdateChecker(manifestUrl = url, fallbackManifestUrl = "", urlValidator = { true })

        assertThrows(RuntimeException::class.java) {
            checker.download(info, dest)
        }
        assertFalse(dest.exists())
    }

    @Test
    fun rejectsForeignDownloadUrlByDefault() {
        val info = UpdateInfo(
            versionCode = 39,
            versionName = "3.27-drug",
            apkUrl = "https://evil.example/app.apk",
            sha256 = "a".repeat(64),
            sizeBytes = 1024
        )
        assertThrows(IllegalArgumentException::class.java) {
            UpdateChecker().download(info, File(folder.root, "x.apk"))
        }
    }
}
