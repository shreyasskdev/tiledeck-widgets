package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceAdviceTest {

    private fun meets(present: Int, total: Int, percent: Int) = 100 * present >= percent * total

    @Test
    fun countsAreExactForEveryRealisticSubject() {
        for (percent in listOf(1, 50, 65, 75, 80, 90, 99)) {
            for (total in 1..80) for (present in 0..total) {
                val needed = classesNeeded(present, total, percent)
                assertTrue(meets(present + needed, total + needed, percent))
                if (needed > 0) assertTrue(!meets(present + needed - 1, total + needed - 1, percent))

                val spare = classesToSpare(present, total, percent)
                if (meets(present, total, percent)) {
                    assertTrue(meets(present, total + spare, percent))
                    assertTrue(!meets(present, total + spare + 1, percent))
                } else {
                    assertEquals(0, spare)
                }
            }
        }
    }

    @Test
    fun standingFollowsTheCutoffs() {
        val cutoffs = Cutoffs(75, 90)
        assertEquals(Standing.NoClasses, adviseAttendance(0, 0, cutoffs).standing)
        assertEquals(Standing.Critical, adviseAttendance(27, 38, cutoffs).standing)
        assertEquals(6, adviseAttendance(27, 38, cutoffs).neededForSafe)
        assertEquals(Standing.AtLimit, adviseAttendance(3, 4, cutoffs).standing)
        assertEquals(Standing.Safe, adviseAttendance(33, 41, cutoffs).standing)
        assertEquals(3, adviseAttendance(33, 41, cutoffs).canSkip)
        assertEquals(Standing.Excellent, adviseAttendance(38, 42, cutoffs).standing)
    }

    @Test
    fun dutyLeaveIsOptional() {
        val plain = SubjectAttendance("A", "", 6, 10, 60.0)
        val withLeave = plain.copy(code = "B", dutyPresent = 9, dutyTotal = 10)
        val result = AttendanceResult(listOf(plain, withLeave), 12, 20, 60.0, 0L)

        assertEquals(result, result.view(includeDutyLeave = false))
        val view = result.view(includeDutyLeave = true)
        assertEquals(listOf(6, 9), view.subjects.map { it.present })
        assertEquals(75.0, view.overallPercent, 0.001)
    }

    @Test fun `percentages have one decimal, except 100`() {
        assertEquals(listOf("0.0", "65.8", "75.0", "92.9", "99.9", "100"), listOf(0.0, 65.79, 75.0, 92.857, 99.9, 100.0).map { it.percentText() })
    }

    @Test fun `a subject without classes is not a low one`() {
        val empty = SubjectAttendance("A", "", 0, 0, 0.0)
        assertTrue(empty.noClassesYet)
        assertFalse(empty.copy(total = 2).noClassesYet) // missed both classes
        assertFalse(empty.copy(percent = 80.0).noClassesYet) // Etlab sent only the percentage
        assertTrue(AttendanceResult(listOf(empty), 0, 0, 0.0, 0L).noClassesYet)
        assertFalse(AttendanceResult(listOf(empty), 0, 2, 0.0, 0L).noClassesYet)
    }
}
