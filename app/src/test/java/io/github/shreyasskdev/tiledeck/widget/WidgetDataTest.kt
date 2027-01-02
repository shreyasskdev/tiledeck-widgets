package io.github.shreyasskdev.tiledeck.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetDataTest {
    private fun subject(name: String, present: Int, total: Int) =
        SubjectRow(name, name, if (total > 0) present * 100.0 / total else 0.0, if (total > 0) Tone.Good else Tone.None, "", "")

    @Test fun `subjects that fit are all shown`() {
        val eight = (1..8).map { subject("S$it", it, 10) }
        assertEquals(eight, lowestSubjects(eight, 8))
    }

    @Test fun `with more subjects the lowest stay, in their own order`() {
        val eight = listOf(9, 3, 10, 5, 8, 4, 7, 6).mapIndexed { i, present -> subject("S$i", present, 10) }
        assertEquals(listOf("S1", "S3", "S4", "S5", "S6", "S7"), lowestSubjects(eight, 6).map { it.name })
    }

    @Test fun `a subject without classes is left out first`() {
        val seven = listOf(subject("NEW", 0, 0)) + (1..6).map { subject("S$it", 10, 10) }
        assertEquals((1..6).map { "S$it" }, lowestSubjects(seven, 6).map { it.name })
    }

    @Test fun `a dash stands in until the first class`() {
        assertEquals("–", subject("NEW", 0, 0).percentage)
        assertEquals("0.0%", subject("MISSED", 0, 3).percentage)
        assertEquals("90.0%", subject("S", 9, 10).percentage)
        assertEquals("a percentage without counts is still shown", "80.0%", SubjectRow("S", "S", 80.0, Tone.None, "", "").percentage)
    }

    @Test fun `names in capitals become readable`() {
        assertEquals("Design and Analysis of Algorithms", readableName("DESIGN AND ANALYSIS OF ALGORITHMS"))
        assertEquals("Mathematics III", readableName(" MATHEMATICS  III "))
        assertEquals("PCCST501", readableName("PCCST501"))
        assertEquals("Internet of Things", readableName("Internet of Things"))
    }
}
