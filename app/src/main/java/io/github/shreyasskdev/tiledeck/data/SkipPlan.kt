package io.github.shreyasskdev.tiledeck.data

import java.time.LocalDate

/** What missing every class of one or more days would do to the attendance. */
data class SkipPlan(
    /** In order, at least one. */
    val dates: List<LocalDate>,
    val classes: Int,
    val overallBefore: Double,
    val overallAfter: Double,
    /** In the order they come up. Only subjects that already have attendance. */
    val subjects: List<SkippedSubject>,
) {
    val date: LocalDate get() = dates.first()
}

data class SkippedSubject(val subject: SubjectAttendance, val classes: Int, val after: Double) {
    fun dropsBelow(percent: Int) = subject.percent >= percent && after < percent
}

private val DAY_KEYS = listOf("M", "T", "W", "Th", "F")

/** The classes of one day. Empty on weekends and when the timetable has none. */
fun TimetableResult.classesOn(date: LocalDate): List<TimetableSubjectResult> {
    val key = DAY_KEYS.getOrNull(date.dayOfWeek.value - 1)
    return timetable.find { it.day == key }?.subjects.orEmpty()
        .filter { it.hour > 0 && !it.isFree() }
        .distinctBy { it.hour }
}

/**
 * Looks at the first day after [today] that has classes, which is Monday when it is Friday.
 * Null when the timetable is empty or there is no attendance to compare with yet.
 */
fun planSkip(timetable: TimetableResult?, attendance: AttendanceResult?, today: LocalDate): SkipPlan? {
    if (timetable == null) return null
    val next = (1L..7L).map { today.plusDays(it) }.firstOrNull { timetable.classesOn(it).isNotEmpty() } ?: return null
    return planLeave(timetable, attendance, listOf(next))
}

/**
 * Adds up every class on [dates]. Classes attended before the leave aren't counted, because nobody
 * knows yet whether they will take place. They would only make the result better.
 * Null when there is nothing to miss or no attendance to compare with yet.
 */
fun planLeave(timetable: TimetableResult?, attendance: AttendanceResult?, dates: Collection<LocalDate>): SkipPlan? {
    if (timetable == null || attendance == null || attendance.totalHours <= 0) return null
    val days = dates.distinct().sorted().filter { timetable.classesOn(it).isNotEmpty() }
    val periods = days.flatMap { timetable.classesOn(it) }
    if (periods.isEmpty()) return null

    val skipped = periods.mapNotNull { period -> attendance.subjects.find { it.isTaughtIn(period.subject) } }
        .groupingBy { it }.eachCount()
        .filterKeys { it.total > 0 }
        .map { (subject, classes) -> SkippedSubject(subject, classes, subject.percent.afterMissing(classes, subject.total)) }
    return SkipPlan(
        dates = days,
        classes = periods.size,
        overallBefore = attendance.overallPercent,
        overallAfter = attendance.overallPercent.afterMissing(periods.size, attendance.totalHours),
        subjects = skipped,
    )
}

private fun Double.afterMissing(classes: Int, total: Int) = this * total / (total + classes)

private fun TimetableSubjectResult.isFree() = key(subject).let { it.isEmpty() || it == "FREE" || it.startsWith("FREEPERIOD") }

/** Etlab writes "PCITT501 - MACHINE LEARNING [ Theory ]NAME" in the timetable, sometimes without the code. */
private fun SubjectAttendance.isTaughtIn(period: String): Boolean {
    val start = key(period.substringBefore(" - "))
    return start == key(code) || (name.isNotBlank() && key(period.substringBefore('[')) == key(name))
}

private fun key(text: String) = text.uppercase().replace("&", "AND").filter { it.isLetterOrDigit() }
