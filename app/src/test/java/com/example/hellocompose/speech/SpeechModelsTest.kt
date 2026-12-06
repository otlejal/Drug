package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechModelsTest {

    @Test
    fun defaultModelExistsInCatalogue() {
        assertTrue(SpeechModels.ALL.any { it.id == SpeechModels.DEFAULT_ID })
    }

    @Test
    fun idsAreUnique() {
        val ids = SpeechModels.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun urlsAreAbsoluteHttps() {
        SpeechModels.ALL.forEach { model ->
            val source = model.fileBaseUrl ?: model.url
            assertTrue(model.id, source.startsWith("https://"))
        }
    }

    @Test
    fun unknownIdFallsBackToFirst() {
        assertEquals(SpeechModels.ALL.first(), SpeechModels.byId("no-such-model"))
    }

    @Test
    fun fullModelIsFileBasedAndCompactIsArchive() {
        val full = SpeechModels.byId("ru-0.42")
        assertTrue(full.isFileBased)
        assertTrue(!full.isSevenZip)
        assertTrue(full.files.isNotEmpty())
        assertTrue(!SpeechModels.byId("small-ru-0.22").isFileBased)
    }
}
