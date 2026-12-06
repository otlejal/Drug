package com.example.hellocompose.mcp

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class McpClientTest {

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

    private fun initializeResponse(): MockResponse =
        MockResponse()
            .setHeader("Mcp-Session-Id", "test-session")
            .setBody(
                """{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-03-26",
                "capabilities":{},"serverInfo":{"name":"test","version":"1"}}}"""
            )

    @Test
    fun discoversToolsAndServerStatus() = runBlocking {
        server.enqueue(initializeResponse())
        server.enqueue(MockResponse().setResponseCode(202))
        server.enqueue(
            MockResponse().setBody(
                """{"jsonrpc":"2.0","id":2,"result":{"tools":[
                {"name":"echo","description":"Echo text","inputSchema":{"type":"object"}}]}}"""
            )
        )

        val url = server.url("/mcp").toString()
        val discovery = McpClient().discoverStatus(listOf(url))

        assertEquals(1, discovery.tools.size)
        assertEquals("echo", discovery.tools[0].name)
        assertEquals(1, discovery.servers.size)
        assertEquals(1, discovery.servers[0].toolCount)
        assertNull(discovery.servers[0].error)
        assertTrue(discovery.tools[0].alias.startsWith("mcp__"))

        val init = server.takeRequest()
        assertEquals("initialize", org.json.JSONObject(init.body.readUtf8()).optString("method"))
        val initialized = server.takeRequest()
        assertEquals("notifications/initialized", org.json.JSONObject(initialized.body.readUtf8()).optString("method"))
        val list = server.takeRequest()
        assertEquals("tools/list", org.json.JSONObject(list.body.readUtf8()).optString("method"))
        assertEquals("test-session", list.getHeader("Mcp-Session-Id"))
    }

    @Test
    fun callsTool() = runBlocking {
        server.enqueue(initializeResponse())
        server.enqueue(MockResponse().setResponseCode(202))
        server.enqueue(
            MockResponse().setBody(
                """{"jsonrpc":"2.0","id":2,"result":{"tools":[
                {"name":"echo","description":"Echo text","inputSchema":{"type":"object"}}]}}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"jsonrpc":"2.0","id":3,"result":{"content":[
                {"type":"text","text":"echo: hello"}]}}"""
            )
        )

        val url = server.url("/mcp").toString()
        val client = McpClient()
        val tool = client.discoverStatus(listOf(url)).tools.single()
        val result = client.call(tool, org.json.JSONObject().put("text", "hello"))

        assertEquals("echo: hello", result)
        // пропускаем initialize / initialized / tools/list
        server.takeRequest()
        server.takeRequest()
        server.takeRequest()
        val callBody = org.json.JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("tools/call", callBody.optString("method"))
        assertEquals("echo", callBody.optJSONObject("params")?.optString("name"))
    }

    @Test
    fun reportsServerError() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        val url = server.url("/mcp").toString()
        val discovery = McpClient().discoverStatus(listOf(url))
        assertTrue(discovery.tools.isEmpty())
        assertEquals(1, discovery.servers.size)
        assertTrue(discovery.servers[0].error?.contains("500") == true)
    }
}
