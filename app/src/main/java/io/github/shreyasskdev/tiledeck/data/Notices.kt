package io.github.shreyasskdev.tiledeck.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Which notifications the student asked for. All off until they turn one on. */
data class NoticePrefs(
    val absences: Boolean = false,
    val lowAttendance: Boolean = false,
    val assignments: Boolean = false,
) {
    val any: Boolean get() = absences || lowAttendance || assignments
}

enum class NoticeKind { Absence, LowAttendance, Assignment }

/** One notification. A newer one with the same [id] replaces it. */
data class Notice(val kind: NoticeKind, val id: String, val title: String, val body: String)

/**
 * What is worth telling after a background refresh, by comparing with what was known before.
 * [label] is how a subject is called on screen.
 */
fun attendanceNotices(
    old: AttendanceResult?,
    new: AttendanceResult,
    includeDutyLeave: Boolean,
    cutoffs: Cutoffs,
    prefs: NoticePrefs,
    label: (SubjectAttendance) -> String,
): List<Notice> {
    if (old == null) return emptyList()
    // Etlab's backup server leaves duty leave out. Next to numbers that have it, those look like new absences.
    if (includeDutyLeave && old.knowsDutyLeave != new.knowsDutyLeave) return emptyList()

    val before = old.view(includeDutyLeave).subjects.associateBy { it.code }
    // A new semester has other subjects, so there is nothing to compare.
    val known = new.view(includeDutyLeave).subjects.mapNotNull { subject -> before[subject.code]?.let { it to subject } }

    return buildList {
        if (prefs.absences) {
            // Totals that went down were corrected by the college, which isn't an absence.
            val missed = known.filter { (was, now) -> now.total > was.total && now.total - now.present > was.total - was.present }.map { it.second }
            if (missed.isNotEmpty()) {
                val body =
                    if (missed.size == 1) "${label(missed[0])} is now at ${missed[0].percent.percentText()}%."
                    else "You were marked absent in ${missed.map(label).inWords()}."
                add(Notice(NoticeKind.Absence, "absence", "Marked absent", body))
            }
        }
        if (prefs.lowAttendance) {
            known.filter { (was, now) -> !was.noClassesYet && was.percent >= cutoffs.safe && now.percent < cutoffs.safe }.forEach { (_, now) ->
                val needed = adviseAttendance(now.present, now.total, cutoffs).neededForSafe
                val advice = when {
                    needed <= 0 -> ""
                    needed == 1 -> " Attend the next class to get back."
                    else -> " Attend the next $needed classes in a row to get back."
                }
                add(
                    Notice(
                        NoticeKind.LowAttendance, "low-${now.code}",
                        "${label(now)} is below ${cutoffs.safe}%", "It's at ${now.percent.percentText()}%.$advice",
                    )
                )
            }
        }
    }
}

private val AttendanceResult.knowsDutyLeave: Boolean get() = subjects.any { it.dutyTotal != null }

private fun List<String>.inWords(): String =
    if (size < 2) joinToString() else dropLast(1).joinToString() + " and " + last()

// ───────────────────────────── Assignments ─────────────────────────────

/** When the reminder for the next day's assignments comes. */
private val REMINDER_TIME = LocalTime.of(18, 0)

/** Changes with the last date, so an assignment that is extended gets a new reminder. */
val Assignment.reminderKey: String get() = "$id-$lastDate"

private fun Assignment.reminderTime(): LocalDateTime? = lastDay?.minusDays(1)?.atTime(REMINDER_TIME)

/**
 * The assignments to remind of right now: due tomorrow once it is 6 pm, or due today, when Etlab
 * listed them late or the phone was off. [reminded] has the keys of those already done.
 */
fun assignmentsToRemind(assignments: List<Assignment>, now: LocalDateTime, reminded: Set<String>): List<Assignment> =
    assignments.filter { assignment ->
        val day = assignment.lastDay ?: return@filter false
        val time = assignment.reminderTime() ?: return@filter false
        assignment.due && now >= time && now.toLocalDate() <= day && assignment.reminderKey !in reminded
    }

/** The next moment an assignment needs a reminder, or null when none is coming. */
fun nextReminder(assignments: List<Assignment>, now: LocalDateTime): LocalDateTime? =
    assignments.filter { it.due }.mapNotNull { it.reminderTime() }.filter { it > now }.minOrNull()

fun assignmentNotice(assignment: Assignment, today: LocalDate, readable: (String) -> String): Notice {
    val subject = readable(splitSubject(assignment.subject).second)
    return Notice(
        NoticeKind.Assignment, "assignment-${assignment.id}",
        if (assignment.lastDay == today) "Assignment due today" else "Assignment due tomorrow",
        listOf(assignment.title, subject).filter { it.isNotBlank() }.joinToString(", "),
    )
}
