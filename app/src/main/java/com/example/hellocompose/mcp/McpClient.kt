package com.example.hellocompose.mcp

import com.example.hellocompose.ai.AiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Minimal MCP client over Streamable HTTP (JSON-RPC 2.0).
 * Implements initialize -> notifications/initialized -> tools/list -> tools/call.
 * Supports JSON and SSE responses.
 */
class McpClient(private val http: OkHttpClient = AiClient.defaultClient()) {

    data class Tool(
        val alias: String,
        val serverUrl: String,
        val name: String,
        val description: String,
        val schema: JSONObject
    )

    data class ServerStatus(
        val url: String,
        val toolCount: Int,
        val error: String?
    )

    data class Discovery(
        val tools: List<Tool>,
        val servers: List<ServerStatus>
    )

    private val sessions = mutableMapOf<String, String>()
    private val counter = AtomicInteger(1)

    suspend fun discover(serverUrls: List<String>): List<Tool> =
        discoverStatus(serverUrls).tools

    suspend fun discoverStatus(serverUrls: List<String>): Discovery = withContext(Dispatchers.IO) {
        val tools = mutableListOf<Tool>()
        val statuses = mutableListOf<ServerStatus>()
        val urls = serverUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        urls.forEach { url ->
            runCatching {
                ensureInitialized(url)
                val response = rpc(url, "tools/list", JSONObject())
                val list = response.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
                for (i in 0 until list.length()) {
                    val tool = list.getJSONObject(i)
                    val name = tool.optString("name")
                    tools += Tool(
                        alias = "mcp__${alias(url)}__$name",
                        serverUrl = url,
                        name = name,
                        description = tool.optString("description", ""),
                        schema = tool.optJSONObject("inputSchema")
                            ?: JSONObject().put("type", "object")
                    )
                }
                statuses += ServerStatus(url, list.length(), null)
            }.onFailure {
                Timber.w(it, "MCP discover failed: %s", url)
                statuses += ServerStatus(url, 0, it.message ?: "ошибка подключения")
            }
        }
        Discovery(tools, statuses)
    }

    suspend fun call(tool: Tool, args: JSONObject): String = withContext(Dispatchers.IO) {
        ensureInitialized(tool.serverUrl)
        val response = rpc(
            tool.serverUrl,
            "tools/call",
            JSONObject().put("name", tool.name).put("arguments", args)
        )
        val result = response.optJSONObject("result")
            ?: return@withContext "Ошибка MCP: ${response.optJSONObject("error")}"
        val content = result.optJSONArray("content")
            ?: return@withContext "Готово"
        buildString {
            for (i in 0 until content.length()) {
                val item = content.getJSONObject(i)
                if (item.optString("type") == "text") append(item.optString("text"))
            }
        }.ifBlank { "Готово" }
    }

    fun definitions(tools: List<Tool>): JSONArray = JSONArray().apply {
        tools.forEach { tool ->
            put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.alias)
                            .put("description", tool.description)
                            .put("parameters", tool.schema)
                    )
            )
        }
    }

    private fun ensureInitialized(url: String) {
        if (sessions.containsKey(url)) return
        rpc(
            url,
            "initialize",
            JSONObject().apply {
                put("protocolVersion", "2025-03-26")
                put("capabilities", JSONObject())
                put("clientInfo", JSONObject().put("name", "jarvis").put("version", "1.0"))
            }
        )
        runCatching { notify(url, "notifications/initialized") }
    }

    private fun rpc(url: String, method: String, params: JSONObject): JSONObject {
        val body = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", counter.getAndIncrement())
            put("method", method)
            put("params", params)
        }
        return post(url, body.toString())
            ?: throw IOException("MCP: пустой ответ на $method")
    }

    private fun notify(url: String, method: String) {
        val body = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        post(url, body.toString())
    }

    private fun post(url: String, json: String): JSONObject? {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/event-stream")
            .post(json.toRequestBody(JSON))
        sessions[url]?.let { builder.header("Mcp-Session-Id", it) }

        http.newCall(builder.build()).execute().use { response ->
            response.header("Mcp-Session-Id")?.let { sessions[url] = it }
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("MCP HTTP ${response.code}: ${text.take(200)}")
            if (text.isBlank()) return null
            return parse(text)
        }
    }

    /** Streamable HTTP may answer with SSE: take the last data: line that is JSON. */
    private fun parse(text: String): JSONObject? {
        val trimmed = text.trim()
        if (trimmed.startsWith("{")) return JSONObject(trimmed)
        var last: JSONObject? = null
        trimmed.lineSequence().forEach { line ->
            val value = line.removePrefix("data:").trim()
            if (value.startsWith("{")) {
                runCatching { JSONObject(value) }.getOrNull()?.let { last = it }
            }
        }
        return last
    }

    private fun alias(url: String): String =
        url.removePrefix("https://").removePrefix("http://")
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .take(24)

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
