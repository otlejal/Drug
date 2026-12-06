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

class WebSearchSkillTest {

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

    private fun resultHtml(href: String, title: String, snippet: String): String = """
        <html><body>
          <div class="result">
            <a class="result__a" href="$href">$title</a>
            <a class="result__snippet">$snippet</a>
          </div>
        </body></html>
    """.trimIndent()

    @Test
    fun parsesDuckDuckGoRedirectAndSnippet() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                resultHtml(
                    "//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fpage%3Fx%3D1&amp;rut=abc",
                    "Example page",
                    "Useful snippet"
                )
            )
        )
        val skill = WebSearchSkill(endpoint = server.url("/html/").toString())
        val result = skill.execute(JSONObject().put("query", "test").put("limit", 5))

        assertTrue(result, result.contains("Example page"))
        assertTrue(result, result.contains("https://example.com/page?x=1"))
        assertTrue(result, result.contains("Useful snippet"))
        assertFalse(result, result.contains("rut=abc"))
    }

    @Test
    fun filtersPrivateResultUrls() {
        server.enqueue(
            MockResponse().setBody(
                resultHtml(
                    "//duckduckgo.com/l/?uddg=http%3A%2F%2F127.0.0.1%2Fsecret",
                    "Local",
                    "Should be hidden"
                )
            )
        )
        val skill = WebSearchSkill(endpoint = server.url("/html/").toString())
        val result = skill.execute(JSONObject().put("query", "test"))
        assertTrue(result, result.contains("Ничего не найдено"))
    }
}
