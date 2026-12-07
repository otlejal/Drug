package com.example.hellocompose.customtools

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomToolTest {

    private fun recipe(
        name: String = "weather_report",
        description: String = "Берёт погоду и сохраняет заметку",
        steps: JSONArray = JSONArray().put(
            JSONObject()
                .put("type", "http")
                .put("method", "GET")
                .put("url", "https://example.com/weather?q={{input}}")
        ).put(
            JSONObject()
                .put("type", "add_note")
                .put("text", "Погода: {{result}}")
        )
    ): JSONObject = JSONObject()
        .put("name", name)
        .put("description", description)
        .put("steps", steps)

    @Test
    fun parsesValidRecipe() {
        val (tool, error) = CustomToolParser.parse(recipe())
        assertNull(error)
        assertNotNull(tool)
        assertEquals("weather_report", tool!!.name)
        assertEquals(2, tool.steps.size)
        assertEquals("GET", tool.steps[0].method)
        assertTrue(tool.usesNetwork)
    }

    @Test
    fun handlesNonNetworkRecipe() {
        val (tool, error) = CustomToolParser.parse(
            recipe(
                name = "daily_note",
                steps = JSONArray().put(
                    JSONObject().put("type", "add_note").put("text", "Итоги дня")
                )
            )
        )
        assertNull(error)
        assertTrue(!tool!!.usesNetwork)
    }

    @Test
    fun rejectsBadName() {
        assertNotNull(CustomToolParser.parse(recipe(name = "Погода")).second)
        assertNotNull(CustomToolParser.parse(recipe(name = "1weather")).second)
        assertNotNull(CustomToolParser.parse(recipe(name = "x")).second)
    }

    @Test
    fun rejectsUnknownStepAndTooManySteps() {
        val unknown = recipe(
            steps = JSONArray().put(JSONObject().put("type", "sql").put("text", "drop"))
        )
        assertTrue(CustomToolParser.parse(unknown).second!!.contains("неизвестный тип"))

        val many = JSONArray()
        repeat(CustomToolParser.MAX_STEPS + 1) {
            many.put(JSONObject().put("type", "add_note").put("text", "заметка $it"))
        }
        assertNotNull(CustomToolParser.parse(recipe(steps = many)).second)
    }

    @Test
    fun rejectsNonHttpUrlWithoutTemplate() {
        val ftp = recipe(
            steps = JSONArray().put(
                JSONObject().put("type", "http").put("url", "ftp://example.com/file")
            )
        )
        assertTrue(CustomToolParser.parse(ftp).second!!.contains("http://"))

        val templated = recipe(
            steps = JSONArray().put(
                JSONObject().put("type", "http").put("url", "{{input}}")
            )
        )
        assertNull(CustomToolParser.parse(templated).second)
    }

    @Test
    fun rejectsInvalidMethodAndEmptySteps() {
        val badMethod = recipe(
            steps = JSONArray().put(
                JSONObject().put("type", "http").put("method", "TRACE")
                    .put("url", "https://example.com")
            )
        )
        assertTrue(CustomToolParser.parse(badMethod).second!!.contains("метод"))

        assertNotNull(CustomToolParser.parse(recipe(steps = JSONArray())).second)
    }

    @Test
    fun substitutesInputAndResult() {
        val text = "q={{input}}&json={{input_json}}&prev={{result}}"
        val out = CustomTemplates.apply(text, "a\"b", "готово")
        assertEquals("q=a\"b&json=a\\\"b&prev=готово", out)
    }

    @Test
    fun serializesAndBack() {
        val (tool, _) = CustomToolParser.parse(recipe())
        val json = tool!!.toJson()
        val (again, error) = CustomToolParser.parse(json)
        assertNull(error)
        assertEquals(tool.name, again!!.name)
        assertEquals(tool.steps[0].url, again.steps[0].url)
    }

    @Test
    fun refusesLocalHttpStepAtRuntime() {
        val tool = CustomTool(
            name = "local_fetch",
            description = "Проверка запрета локального адреса",
            steps = listOf(
                CustomToolStep(
                    type = CustomToolTypes.HTTP,
                    method = "GET",
                    url = "http://127.0.0.1:8080/secret"
                )
            )
        )
        val result = CustomToolRunner.execute(tool, JSONObject())
        assertTrue(result, result.contains("недопустимый или локальный URL"))
    }
}
