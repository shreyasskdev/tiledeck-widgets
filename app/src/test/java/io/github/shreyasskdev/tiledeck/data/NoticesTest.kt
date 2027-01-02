package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class NoticesTest {
    private val all = NoticePrefs(absences = true, lowAttendance = true, assignments = true)

    private fun subject(code: String, present: Int, total: Int, dutyPresent: Int? = null) =
        SubjectAttendance(code, "Subject $code", present, total, if (total > 0) present * 100.0 / total else 0.0, dutyPresent, dutyPresent?.let { total })

    private fun result(vararg subjects: SubjectAttendance) = AttendanceResult(
        subjects.toList(), subjects.sumOf { it.present }, subjects.sumOf { it.total }, 0.0, 0L,
    )

    private fun notices(old: AttendanceResult?, new: AttendanceResult, prefs: NoticePrefs = all, duty: Boolean = true) =
        attendanceNotices(old, new, duty, Cutoffs(75, 85), prefs) { it.name }

    @Test fun `a new absence is told once, with the new percentage`() {
        val notice = notices(result(subject("A", 18, 20)), result(subject("A", 18, 21))).single()
        assertEquals("Marked absent", notice.title)
        assertEquals("Subject A is now at 85.7%.", notice.body)
        assertTrue(notices(result(subject("A", 18, 21)), result(subject("A", 18, 21))).isEmpty())
    }

    @Test fun `several absences share one notification`() {
        val old = result(subject("A", 18, 20), subject("B", 18, 20), subject("C", 18, 20))
        val new = result(subject("A", 18, 21), subject("B", 18, 21), subject("C", 18, 21))
        assertEquals("You were marked absent in Subject A, Subject B and Subject C.", notices(old, new).single().body)
    }

    @Test fun `attending and corrections aren't absences`() {
        assertTrue(notices(result(subject("A", 18, 20)), result(subject("A", 19, 21))).isEmpty())
        assertTrue(notices(result(subject("A", 18, 20)), result(subject("A", 17, 19))).isEmpty())
        assertTrue(notices(result(subject("A", 18, 20)), result(subject("A", 17, 20))).isEmpty())
    }

    @Test fun `falling below the cutoff says how to get back`() {
        val low = notices(result(subject("A", 15, 20)), result(subject("A", 15, 21))).last()
        assertEquals("low-A", low.id)
        assertEquals("Subject A is below 75%", low.title)
        assertEquals("It's at 71.4%. Attend the next 3 classes in a row to get back.", low.body)
    }

    @Test fun `a subject that was already low or just began isn't called low again`() {
        val kinds = { old: SubjectAttendance, new: SubjectAttendance -> notices(result(old), result(new)).map { it.kind } }
        assertEquals(listOf(NoticeKind.Absence), kinds(subject("A", 10, 20), subject("A", 10, 21)))
        assertEquals(listOf(NoticeKind.Absence), kinds(subject("A", 0, 0), subject("A", 0, 1)))
    }

    @Test fun `duty leave counts the way it does on screen`() {
        val old = result(subject("A", 18, 20, dutyPresent = 18))
        val new = result(subject("A", 18, 21, dutyPresent = 19))
        assertTrue(notices(old, new).isEmpty())
        assertEquals(1, notices(old, new, duty = false).size)
    }

    @Test fun `numbers without duty leave aren't compared with numbers that have it`() {
        val main = result(subject("A", 14, 20, dutyPresent = 18))
        val backup = result(subject("A", 15, 21))
        assertTrue(notices(main, backup).isEmpty())
        assertTrue(notices(backup, main).isEmpty())
    }

    @Test fun `nothing is told without a switch, an earlier result or the same subjects`() {
        val old = result(subject("A", 15, 20))
        val new = result(subject("A", 15, 21))
        assertTrue(notices(old, new, NoticePrefs()).isEmpty())
        assertEquals(listOf(NoticeKind.Absence), notices(old, new, NoticePrefs(absences = true)).map { it.kind })
        assertEquals(listOf(NoticeKind.LowAttendance), notices(old, new, NoticePrefs(lowAttendance = true)).map { it.kind })
        assertTrue(notices(null, new).isEmpty())
        assertTrue(notices(old, result(subject("B", 0, 3))).isEmpty())
    }

    private fun assignment(id: String, lastDate: String, due: Boolean = true) =
        Assignment(id, "PCCST501 - COMPUTER NETWORKS", "Routing", "", "", lastDate, "", due, false)

    private val eve = LocalDateTime.of(2027, 1, 7, 18, 0)

    @Test fun `assignments are reminded of from 6 pm on the day before until the day ends`() {
        val list = listOf(assignment("1", "08/01/2027"))
        val keys = { now: LocalDateTime -> assignmentsToRemind(list, now, emptySet()).map { it.id } }
        assertEquals(emptyList<String>(), keys(eve.minusMinutes(1)))
        assertEquals(listOf("1"), keys(eve))
        assertEquals(listOf("1"), keys(eve.plusHours(29)))   // 11 pm on the last day
        assertEquals(emptyList<String>(), keys(eve.plusHours(30)))
    }

    @Test fun `submitted, undated and already reminded assignments are left alone`() {
        val list = listOf(assignment("1", "08/01/2027", due = false), assignment("2", "soon"), assignment("3", "08/01/2027"))
        assertEquals(emptyList<Assignment>(), assignmentsToRemind(list, eve, setOf("3-08/01/2027")))
        assertEquals(1, assignmentsToRemind(listOf(assignment("3", "08/01/2027")), eve, setOf("3-05/01/2027")).size)   // extended
    }

    @Test fun `the next reminder is the earliest one still to come`() {
        val list = listOf(assignment("1", "12/01/2027"), assignment("2", "08/01/2027"), assignment("3", "05/01/2027"), assignment("4", "09/01/2027", due = false))
        assertEquals(eve, nextReminder(list, eve.minusDays(1)))
        assertEquals(LocalDateTime.of(2027, 1, 11, 18, 0), nextReminder(list, eve))
        assertNull(nextReminder(list, eve.plusDays(30)))
    }

    @Test fun `the reminder names the day and the subject`() {
        val notice = { today: LocalDate -> assignmentNotice(assignment("1", "08/01/2027"), today) { it.lowercase() } }
        assertEquals("Assignment due tomorrow", notice(LocalDate.of(2027, 1, 7)).title)
        assertEquals("Assignment due today", notice(LocalDate.of(2027, 1, 8)).title)
        assertEquals("Routing, computer networks", notice(LocalDate.of(2027, 1, 8)).body)
    }
}
