package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SkipPlanTest {
    private val networks = SubjectAttendance("PCCST501", "COMPUTER NETWORKS", 30, 40, 75.0)
    private val lab = SubjectAttendance("PCCSL507", "NETWORKS LAB", 18, 18, 100.0)
    private val unstarted = SubjectAttendance("PCNCT504", "DISASTER MANAGEMENT", 0, 0, 0.0)
    private val attendance = AttendanceResult(listOf(networks, lab, unstarted), 48, 58, 4800.0 / 58, 0L)

    private fun day(key: String, vararg subjects: String) =
        TimetableDayResult(key, subjects.mapIndexed { i, subject -> TimetableSubjectResult(i + 1, subject) })

    private val timetable = TimetableResult(
        listOf(
            day("M", "PCCST501 - COMPUTER NETWORKS [ Theory ]A TEACHER", "", "NETWORKS LAB", "NETWORKS LAB", "FREE"),
            day("T", "PCNCT504 - DISASTER MANAGEMENT [ Theory ]", "ZZZ999 - SOMETHING ELSE"),
            day("W"),
        ), 0L,
    )
    private val monday = LocalDate.of(2027, 1, 4)

    @Test fun `every class of the day counts, free periods don't`() {
        val plan = planSkip(timetable, attendance, monday.minusDays(1))!!
        assertEquals(monday, plan.date)
        assertEquals(3, plan.classes)
        assertEquals(4800.0 / 61, plan.overallAfter, 0.001)
        assertEquals(listOf("PCCST501" to 1, "PCCSL507" to 2), plan.subjects.map { it.subject.code to it.classes })
        assertEquals(3000.0 / 41, plan.subjects[0].after, 0.001)
        assertEquals(90.0, plan.subjects[1].after, 0.001)
    }

    @Test fun `only a subject that was high enough can drop`() {
        val (theory, practical) = planSkip(timetable, attendance, monday.minusDays(1))!!.subjects
        assertTrue(theory.dropsBelow(75))
        assertFalse(theory.dropsBelow(80))   // already below
        assertFalse(practical.dropsBelow(75))
    }

    @Test fun `the weekend and days without classes are jumped over`() {
        assertEquals(monday, planSkip(timetable, attendance, LocalDate.of(2027, 1, 1))!!.date)   // Friday
        assertEquals(monday.plusDays(7), planSkip(timetable, attendance, monday.plusDays(1))!!.date)   // Tuesday
        assertEquals(monday.plusDays(7), planSkip(TimetableResult(timetable.timetable.take(1), 0L), attendance, monday)!!.date)
    }

    @Test fun `new and unknown subjects aren't judged, but their classes count`() {
        val plan = planSkip(timetable, attendance, monday)!!
        assertEquals(2, plan.classes)
        assertEquals(emptyList<SkippedSubject>(), plan.subjects)
    }

    @Test fun `nothing to say without a timetable or attendance`() {
        assertNull(planSkip(null, attendance, monday))
        assertNull(planSkip(timetable, null, monday))
        assertNull(planSkip(TimetableResult(emptyList(), 0L), attendance, monday))
        assertNull(planSkip(timetable, AttendanceResult(listOf(unstarted), 0, 0, 0.0, 0L), monday))
    }

    @Test fun `several days add up, whatever order they were picked in`() {
        val plan = planLeave(timetable, attendance, listOf(monday.plusDays(7), monday.plusDays(1), monday, monday))!!
        assertEquals(listOf(monday, monday.plusDays(1), monday.plusDays(7)), plan.dates)
        assertEquals(8, plan.classes)
        assertEquals(listOf("PCCST501" to 2, "PCCSL507" to 4), plan.subjects.map { it.subject.code to it.classes })
        assertEquals(4800.0 / 66, plan.overallAfter, 0.001)
        assertEquals(1800.0 / 22, plan.subjects[1].after, 0.001)
    }

    @Test fun `days without classes don't count as leave`() {
        val sunday = monday.minusDays(1)
        assertNull(planLeave(timetable, attendance, listOf(sunday, monday.plusDays(2))))
        assertNull(planLeave(timetable, attendance, emptyList()))
        assertEquals(listOf(monday), planLeave(timetable, attendance, listOf(sunday, monday))!!.dates)
    }

    @Test fun `one day of leave is the same as skipping it`() {
        assertEquals(planSkip(timetable, attendance, monday.minusDays(1)), planLeave(timetable, attendance, listOf(monday)))
    }
}
