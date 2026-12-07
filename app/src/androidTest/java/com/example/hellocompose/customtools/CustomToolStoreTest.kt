package com.example.hellocompose.customtools

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.notes.NotesRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomToolStoreTest {

    @After
    fun tearDown() {
        CustomToolStore.clear()
    }

    private fun recipe(name: String, text: String = "Проверка {{input}}") = JSONObject()
        .put("name", name)
        .put("description", "Тестовый инструмент для проверки выполнения")
        .put(
            "steps",
            JSONArray().put(JSONObject().put("type", "add_note").put("text", text))
        )

    @Test
    fun savesAndExecutesNoteStep() {
        assertNull(CustomToolStore.save(recipe("note_demo")))
        assertTrue(CustomToolStore.exists("note_demo"))

        val tool = CustomToolStore.get("note_demo")
        assertNotNull(tool)
        val result = CustomToolRunner.execute(tool!!, JSONObject().put("input", "42"))

        assertTrue(result, result.contains("note_demo"))
        assertTrue(
            "заметка не создана",
            NotesRepository.notes.value.any { it.title.contains("Проверка 42") }
        )
    }

    @Test
    fun rejectsReservedAndBuiltInNames() {
        assertNotNull(CustomToolStore.save(recipe("create_tool")))
        assertNotNull(CustomToolStore.save(recipe("python_exec")))
        assertNotNull(CustomToolStore.save(recipe("add_task")))
    }

    @Test
    fun deletesTool() {
        assertNull(CustomToolStore.save(recipe("to_delete")))
        assertTrue(CustomToolStore.delete("to_delete"))
        assertTrue(!CustomToolStore.exists("to_delete"))
    }
}
