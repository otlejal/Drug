package com.example.hellocompose.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInfoTest {

    private val sha = "a".repeat(64)

    private fun manifest(
        code: Int = 39,
        name: String = "3.27-drug",
        url: String = "https://github.com/otlejal/Drug/raw/main/dist/Drug-3.27-drug.apk",
        hash: String = sha,
        size: Long = 81_855_155L
    ) = """
        {
          "versionCode": $code,
          "versionName": "$name",
          "apkUrl": "$url",
          "sha256": "$hash",
          "sizeBytes": $size,
          "publishedAt": "2026-12-09T18:00:00Z",
          "notes": "Автообновление"
        }
    """.trimIndent()

    @Test
    fun parsesValidManifest() {
        val info = UpdateInfo.parse(manifest())
        assertTrue(info != null)
        assertEquals(39, info!!.versionCode)
        assertEquals("3.27-drug", info.versionName)
        assertEquals(sha, info.sha256)
        assertEquals(81_855_155L, info.sizeBytes)
        assertEquals("Автообновление", info.notes)
    }

    @Test
    fun rejectsNonHttpsUrl() {
        assertNull(UpdateInfo.parse(manifest(url = "http://github.com/x.apk")))
    }

    @Test
    fun rejectsForeignHost() {
        assertNull(UpdateInfo.parse(manifest(url = "https://evil.example/x.apk")))
        assertNull(UpdateInfo.parse(manifest(url = "https://github.com.evil.example/x.apk")))
    }

    @Test
    fun acceptsGithubRawAndCdnHosts() {
        assertTrue(UpdateInfo.isAllowedUrl("https://github.com/a/b/raw/main/x.apk"))
        assertTrue(UpdateInfo.isAllowedUrl("https://raw.githubusercontent.com/a/b/main/x.apk"))
        assertTrue(UpdateInfo.isAllowedUrl("https://objects.githubusercontent.com/x.apk"))
    }

    @Test
    fun rejectsBadSha() {
        assertNull(UpdateInfo.parse(manifest(hash = "abc")))
        assertNull(UpdateInfo.parse(manifest(hash = "z".repeat(64))))
    }

    @Test
    fun rejectsMissingFields() {
        assertNull(UpdateInfo.parse("{}"))
        assertNull(UpdateInfo.parse("not json"))
        assertNull(UpdateInfo.parse(manifest(size = 0)))
    }

    @Test
    fun rejectsHugeApk() {
        assertNull(UpdateInfo.parse(manifest(size = UpdateInfo.MAX_APK_BYTES + 1)))
    }

    @Test
    fun comparesVersions() {
        val info = UpdateInfo.parse(manifest(code = 39))!!
        assertTrue(info.isNewerThan(38))
        assertFalse(info.isNewerThan(39))
        assertFalse(info.isNewerThan(40))
    }

    @Test
    fun roundTripsThroughJson() {
        val original = UpdateInfo.parse(manifest())!!
        val restored = UpdateInfo.parse(original.toJson())!!
        assertEquals(original, restored)
    }
}
