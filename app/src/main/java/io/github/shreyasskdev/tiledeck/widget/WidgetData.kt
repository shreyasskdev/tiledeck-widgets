package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import io.github.shreyasskdev.tiledeck.data.LBSCEK
import io.github.shreyasskdev.tiledeck.data.Standing
import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import io.github.shreyasskdev.tiledeck.data.TimetableResult
import io.github.shreyasskdev.tiledeck.data.adviseAttendance
import io.github.shreyasskdev.tiledeck.data.percentText
import io.github.shreyasskdev.tiledeck.ui.toShorthand
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Tone { Good, Low, None }

/** "92.9", or a dash before the first class. */
private fun number(percent: Double, tone: Tone) = if (tone == Tone.None && percent <= 0.0) "–" else percent.percentText()

private fun withSign(number: String) = if (number == "–") number else "$number%"

internal class SubjectRow(val name: String, val short: String, val percent: Double, val tone: Tone, val advice: String, val longAdvice: String) {
    val number = number(percent, tone)
    val percentage = withSign(number)
}

internal class TotalRow(val percent: Double, val present: Int, val hours: Int, val tone: Tone, val longAdvice: String) {
    val number = number(percent, tone)
    val percentage = withSign(number)
}

internal class ClassRow(val name: String, val short: String, val start: String, val time: String, val state: PeriodState, val color: Int)

/** [message] is set when there is nothing to list. */
internal class DayView(val weekday: String, val date: String, val classes: List<ClassRow>, val endsAt: String?, val message: String?) {
    val attended = classes.count { it.state == PeriodState.Present }
    val left = classes.filter { it.state == PeriodState.Current || it.state == PeriodState.Next || it.state == PeriodState.Upcoming }
}

internal class WidgetData(
    val total: TotalRow,
    val subjects: List<SubjectRow>,
    val lowest: SubjectRow?,
    val day: DayView,
    /** Etlab keeps turning down the saved login, so the numbers are getting old. */
    val stopped: Boolean,
)

/** Null until the first sign-in. */
internal fun loadWidgetData(context: Context): WidgetData? {
    val prefs = AttendancePrefs(context)
    val account = prefs.getAccount() ?: return null
    val result = prefs.getLastResultForDisplay() ?: return null
    val cutoffs = prefs.getCutoffs()
    val names = if (prefs.getUseCustomNames()) prefs.getSubjectNames() else emptyMap()
    val rows = result.subjects.map { subjectRow(it, names, cutoffs) }
    return WidgetData(
        total = totalRow(result, cutoffs),
        subjects = rows,
        lowest = rows.filter { it.tone != Tone.None }.minByOrNull { it.percent },
        day = dayView(prefs.getLastTimetable(), LocalDate.now(), account.college == LBSCEK, names, result.subjects),
        stopped = prefs.updatesStopped(),
    )
}

/** Keeps Etlab's order. When more than [max] subjects don't fit, the ones with the best attendance are left out. */
internal fun lowestSubjects(subjects: List<SubjectRow>, max: Int): List<SubjectRow> {
    if (subjects.size <= max) return subjects
    val keep = subjects.indices.sortedBy { if (subjects[it].tone != Tone.None) subjects[it].percent else Double.MAX_VALUE }.take(max).toSet()
    return subjects.filterIndexed { index, _ -> index in keep }
}

private fun subjectRow(subject: SubjectAttendance, names: Map<String, String>, cutoffs: Cutoffs): SubjectRow {
    val name = readableName(subject.name.ifBlank { subject.code })
    val advice = adviseAttendance(subject.present, subject.total, cutoffs)
    val low = advice.neededForSafe > 0
    return SubjectRow(
        name = name,
        short = names[subject.code]?.takeIf { it.isNotBlank() } ?: toShorthand(name),
        percent = subject.percent,
        tone = if (advice.standing == Standing.NoClasses) Tone.None else if (low) Tone.Low else Tone.Good,
        advice = when {
            advice.standing == Standing.NoClasses -> "No classes"
            low -> "Attend ${advice.neededForSafe}"
            else -> "Skip ${advice.canSkip}"
        },
        longAdvice = longAdvice(advice.neededForSafe, advice.canSkip),
    )
}

private fun totalRow(result: AttendanceResult, cutoffs: Cutoffs): TotalRow {
    val advice = adviseAttendance(result.totalPresent, result.totalHours, cutoffs)
    return TotalRow(
        percent = result.overallPercent,
        present = result.totalPresent,
        hours = result.totalHours,
        tone = if (advice.standing == Standing.NoClasses) Tone.None else if (advice.neededForSafe > 0) Tone.Low else Tone.Good,
        longAdvice = if (advice.standing == Standing.NoClasses) "No classes yet" else longAdvice(advice.neededForSafe, advice.canSkip),
    )
}

private fun longAdvice(needed: Int, canSkip: Int) = when {
    needed > 0 -> "Attend the next $needed"
    canSkip > 0 -> "You can skip $canSkip"
    else -> "Don't skip the next"
}

private fun dayView(
    saved: TimetableResult?,
    today: LocalDate,
    knowsTimes: Boolean,
    names: Map<String, String>,
    subjects: List<SubjectAttendance>,
): DayView {
    val weekday = today.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)).uppercase(Locale.ENGLISH)
    val date = today.dayOfMonth.toString()
    fun empty(message: String) = DayView(weekday, date, emptyList(), null, message)

    val key = listOf("M", "T", "W", "Th", "F").getOrNull(today.dayOfWeek.value - 1) ?: return empty("No classes today")
    val timetable = saved?.forDay(today)
    val schedule = timetable?.timetable?.find { it.day == key }
    if (schedule == null || schedule.subjects.isEmpty()) return empty("Timetable unavailable")

    // The same rules as the original timetable widget, once with full names and once with short ones.
    val widget = TimetableWidget()
    val full = widget.buildPills(schedule, knowsTimes, emptyMap(), false, emptyList())
    val short = widget.buildPills(schedule, knowsTimes, names, true, subjects)
    // A subject keeps its colour all week.
    val week = timetable.timetable.flatMap { day -> day.subjects.map { widget.parseSubjectName(it.subject) } }.filter { it.isNotBlank() }.distinct()
    val classes = full.indices.filter { full[it].state != PeriodState.Free }.map { i ->
        val name = readableName(full[i].label)
        val end = PERIOD_END_TIMES[i + 1]?.takeIf { knowsTimes }?.let(::clock)
        ClassRow(
            name = name,
            short = if (short[i].label == full[i].label) toShorthand(name) else short[i].label,
            start = full[i].time,
            time = if (end == null) "Period ${i + 1}" else "${full[i].time} – $end",
            state = full[i].state,
            color = week.indexOf(full[i].label).coerceAtLeast(0),
        )
    }
    if (classes.isEmpty()) return empty("No classes today")
    val last = full.indexOfLast { it.state != PeriodState.Free } + 1
    return DayView(weekday, date, classes, PERIOD_END_TIMES[last]?.takeIf { knowsTimes }?.let(::clock), null)
}

private fun clock(time: Pair<Int, Int>) = "%d:%02d".format(Locale.ENGLISH, if (time.first > 12) time.first - 12 else time.first, time.second)

private val SMALL_WORDS = setOf("and", "of", "the", "for", "to", "in", "on", "with", "a", "an")
private val ROMAN = Regex("[IVX]+")

/** Etlab writes names in capitals, which are hard to read in a list. Names in mixed case are left alone. */
internal fun readableName(name: String): String {
    if (name.any { it.isLowerCase() }) return name.trim()
    return name.trim().split(Regex("\\s+")).mapIndexed { index, word ->
        val lower = word.lowercase(Locale.ENGLISH)
        when {
            index > 0 && lower in SMALL_WORDS -> lower
            ROMAN.matches(word) || word.any { it.isDigit() } -> word
            else -> lower.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
        }
    }.joinToString(" ")
}
