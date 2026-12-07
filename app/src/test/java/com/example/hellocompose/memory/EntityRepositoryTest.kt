package com.example.hellocompose.memory

import com.example.hellocompose.skills.SkillRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EntityRepositoryTest {

    @Before
    fun setUp() {
        EntityRepository.clear()
    }

    @After
    fun tearDown() {
        EntityRepository.clear()
    }

    @Test
    fun upsertCreatesAndUpdatesWithoutDuplicates() {
        val first = EntityRepository.upsert("человек", "Аня", "дизайнер")!!
        assertEquals(EntityTypes.PERSON, first.type)
        assertEquals("дизайнер", first.summary)

        val second = EntityRepository.upsert("person", "аня", "тимлид")!!
        assertEquals(first.id, second.id)
        assertEquals("тимлид", second.summary)
        assertEquals(1, EntityRepository.entities.value.size)
    }

    @Test
    fun blankNameIsRejectedAndUnknownTypeBecomesOther() {
        assertNull(EntityRepository.upsert("person", "   ", "x"))
        val entity = EntityRepository.upsert("что-то", "Дача", "за городом")!!
        assertEquals(EntityTypes.OTHER, entity.type)
    }

    @Test
    fun linkConnectsExistingEntities() {
        EntityRepository.upsert("person", "Аня", "дизайнер")
        EntityRepository.upsert("project", "Проект X", "новый продукт")

        val linked = EntityRepository.link("Аня", "Проект X", "работает над")
        assertNotNull(linked)
        val relation = linked!!.relations.single { it.target == "Проект X" }
        assertEquals("работает над", relation.label)

        assertNull(EntityRepository.link("Аня", "Никого", "x"))
        assertNull(EntityRepository.link("Аня", "Аня", "x"))
    }

    @Test
    fun removingEntityClearsIncomingRelations() {
        EntityRepository.upsert("person", "Аня", "")
        EntityRepository.upsert("project", "Проект X", "")
        EntityRepository.link("Аня", "Проект X", "работает над")

        EntityRepository.remove("Проект X")

        val anya = EntityRepository.find("Аня")!!
        assertTrue(anya.relations.isEmpty())
        assertNull(EntityRepository.find("Проект X"))
    }

    @Test
    fun promptBlockListsTypeSummaryAndLinks() {
        EntityRepository.upsert("person", "Аня", "дизайнер")
        EntityRepository.upsert("project", "Проект X", "новый продукт")
        EntityRepository.link("Аня", "Проект X", "работает над")

        val block = EntityRepository.promptBlock()
        assertTrue(block.contains("[человек] Аня: дизайнер"))
        assertTrue(block.contains("[проект] Проект X: новый продукт"))
        assertTrue(block.contains("Проект X — работает над"))
    }

    @Test
    fun codecRoundTripsRelations() {
        EntityRepository.upsert("habit", "Зарядка", "каждое утро")
        EntityRepository.upsert("person", "Аня", "")
        EntityRepository.link("Аня", "Зарядка", "делает вместе")

        val raw = EntityRepository.encodeList(EntityRepository.entities.value)
        val decoded = EntityRepository.decodeList(raw)
        assertEquals(2, decoded.size)
        val anya = decoded.first { it.name == "Аня" }
        assertEquals("Зарядка", anya.relations.single().target)
        assertEquals("делает вместе", anya.relations.single().label)
    }

    @Test
    fun skillsUseEntityRepository() {
        val saved = SkillRegistry.execute(
            "remember_entity",
            JSONObject().put("type", "project").put("name", "Проект Y")
                .put("summary", "мобильное приложение")
        )
        assertTrue(saved.contains("Проект Y"))

        val listed = SkillRegistry.execute("list_entities", JSONObject())
        assertTrue(listed.contains("Проект Y"))
        assertTrue(listed.contains("мобильное приложение"))
    }
}
