package io.github.shreyasskdev.tiledeck.widget

import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetDataTest {
    private fun subject(code: String, present: Int, total: Int) =
        SubjectAttendance(code, code, present, total, if (total > 0) present * 100.0 / total else 0.0)

    @Test fun `six subjects are all shown`() {
        val six = (1..6).map { subject("S$it", it, 10) }
        assertEquals(six, lowestSubjects(six))
    }

    @Test fun `with more subjects the lowest stay, in their own order`() {
        val eight = listOf(9, 3, 10, 5, 8, 4, 7, 6).mapIndexed { i, present -> subject("S$i", present, 10) }
        assertEquals(listOf("S1", "S3", "S4", "S5", "S6", "S7"), lowestSubjects(eight).map { it.code })
    }

    @Test fun `a subject without classes is left out first`() {
        val seven = listOf(subject("NEW", 0, 0)) + (1..6).map { subject("S$it", 10, 10) }
        assertEquals((1..6).map { "S$it" }, lowestSubjects(seven).map { it.code })
    }

    @Test fun `names in capitals become readable`() {
        assertEquals("Design and Analysis of Algorithms", readableName("DESIGN AND ANALYSIS OF ALGORITHMS"))
        assertEquals("Mathematics III", readableName(" MATHEMATICS  III "))
        assertEquals("PCCST501", readableName("PCCST501"))
        assertEquals("Internet of Things", readableName("Internet of Things"))
    }
}
