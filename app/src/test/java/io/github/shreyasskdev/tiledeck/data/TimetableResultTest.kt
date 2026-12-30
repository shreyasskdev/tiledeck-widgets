package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TimetableResultTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private val monday = LocalDate.of(2026, 12, 7)

    private val saved = TimetableResult(
        listOf(TimetableDayResult("M", listOf(TimetableSubjectResult(1, "FLAT", "present"), TimetableSubjectResult(2, "DBMS")))),
        updatedAt = monday.atTime(16, 0).atZone(india).toInstant().toEpochMilli(),
    )

    private fun marksOn(day: LocalDate) = saved.forDay(day, india).timetable.single().subjects.map { it.attendanceStatus }

    @Test
    fun `marks show on the day they were fetched`() = assertEquals(listOf("present", null), marksOn(monday))

    @Test
    fun `last week's marks don't show up a week later`() = assertEquals(listOf(null, null), marksOn(monday.plusDays(7)))
}
