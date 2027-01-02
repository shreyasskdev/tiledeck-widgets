package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONArray

class SemesterTest {
    private val all = (1..8).map { Semester("id$it", "Semester $it") }

    @Test
    fun `future semesters are left out and the newest comes first`() {
        assertEquals(listOf(6, 5, 4, 3, 2, 1), all.upTo("id6").map { it.number })
    }

    @Test
    fun `nothing is offered when the current semester isn't listed`() {
        assertEquals(emptyList<Semester>(), all.upTo("other"))
    }

    @Test
    fun `names without a number keep Etlab's order after the current one`() {
        val named = listOf(Semester("a", "First"), Semester("b", "Second"), Semester("c", "Third"))
        assertEquals(listOf("b", "a", "c"), named.upTo("b").map { it.id })
    }

    @Test
    fun `the list survives being saved, without unusable entries`() {
        assertEquals(all, semestersFromJson(JSONArray(all.toJson())))
        assertEquals(1, semestersFromJson(JSONArray("""[{"id":3,"name":"S3"},{"id":null,"name":"x"},{"name":"y"}]""")).size)
    }
}
