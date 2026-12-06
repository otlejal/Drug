package com.example.hellocompose.skills

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FetchUrlSkillTest {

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

    @Test
    fun extractsTitleAndTextWithoutScripts() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """<html><head><title>Test Page</title></head>
                <body><h1>Hello</h1><script>evil()</script><p>World</p></body></html>"""
            )
        )
        val result = FetchUrlSkill(allowPrivate = true).execute(
            JSONObject().put("url", server.url("/").toString())
        )
        assertTrue(result, result.contains("Test Page"))
        assertTrue(result, result.contains("Hello"))
        assertTrue(result, result.contains("World"))
        assertFalse(result, result.contains("evil()"))
    }

    @Test
    fun blocksLocalAddressesByDefault() {
        val result = FetchUrlSkill().execute(
            JSONObject().put("url", "http://127.0.0.1:1/")
        )
        assertTrue(result, result.contains("локального адреса"))
    }

    @Test
    fun rejectsNonHttpScheme() {
        val result = FetchUrlSkill().execute(
            JSONObject().put("url", "file:///etc/passwd")
        )
        assertTrue(result, result.contains("http/https"))
    }
}
