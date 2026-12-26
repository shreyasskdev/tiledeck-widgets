package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Turns the answers of [StudentsApi] into the app's own models. Numbers may arrive as text. */
internal object StudentsApiParser {

    /** Some endpoints send a bare list, others put it under [key]. */
    fun array(body: String, key: String, endpoint: String): JSONArray =
        runCatching { JSONArray(body) }.getOrNull()
            ?: runCatching { JSONObject(body) }.getOrNull()?.optJSONArray(key)
            ?: throw ParsingException("The new Etlab returned an unexpected response ($endpoint).")

    fun attendance(list: JSONArray, now: Long): AttendanceResult {
        val subjects = list.objects().mapNotNull { s ->
            val code = code(s, "code").ifEmpty { return@mapNotNull null }
            val present = s.number("class_attended")?.toInt() ?: 0
            val total = s.number("total_classes")?.toInt() ?: 0
            // The API doesn't say whether these counts include duty leave, so that is left unknown.
            SubjectAttendance(
                code = code,
                name = s.text("subject"),
                present = present,
                total = total,
                percent = s.number("percentage") ?: if (total > 0) present * 100.0 / total else 0.0,
            )
        }
        val present = subjects.sumOf { it.present }
        val total = subjects.sumOf { it.total }
        return AttendanceResult(subjects, present, total, if (total > 0) present * 100.0 / total else 0.0, now)
    }

    fun holidays(days: List<JSONObject>): Set<String> = days
        .filter { it.text("holiday_name").isNotEmpty() || it.optBoolean("all_hours_suspended") }
        .map { it.text("date").take(10) }
        .toSet()

    fun month(body: JSONObject, holidays: Set<String>, month: YearMonth, now: Long): MonthAttendance {
        val byDate = body.optJSONObject("days") ?: emptyDays(body)
        val recorded = byDate.keys().asSequence().associate { it.take(10) to periods(byDate.optJSONArray(it)) }
        val days = (recorded.keys + holidays)
            .filter { it.startsWith(month.toString()) }
            .sorted()
            .map { date ->
                val periods = recorded[date].orEmpty()
                // A holiday with classes on record was a working day after all.
                DayRecord(date, holiday = date in holidays && periods.isEmpty(), periods = periods)
            }
            .filter { it.holiday || it.periods.isNotEmpty() }
        return MonthAttendance(month.year, month.monthValue, days, now)
    }

    /** Hour to "Present" or "Absent" for one day. */
    fun marksOn(body: JSONObject, day: LocalDate): Map<Int, String> {
        val byDate = body.optJSONObject("days") ?: return emptyMap()
        val key = byDate.keys().asSequence().firstOrNull { it.take(10) == day.toString() } ?: return emptyMap()
        return periods(byDate.optJSONArray(key)).associate { it.hour to if (it.present) "Present" else "Absent" }
    }

    fun timetable(days: List<JSONObject>, todayMarks: Map<Int, String>, today: LocalDate, now: Long): TimetableResult {
        val byDate = days.mapNotNull { d -> parseEtlabDate(d.text("date"))?.let { it to d } }.toMap()
        val monday = today.with(DayOfWeek.MONDAY)
        val week = DAY_KEYS.mapIndexed { index, key ->
            val date = monday.plusDays(index.toLong())
            val subjects = byDate[date]?.takeIf { !it.optBoolean("all_hours_suspended") }
                ?.optJSONArray("sub").objects()
                .filter { !it.optBoolean("suspended") }
                .map { p ->
                    val hour = p.number("hour")?.toInt() ?: 0
                    TimetableSubjectResult(hour, fullName(p, "subject"), if (date == today) todayMarks[hour] else null)
                }
            TimetableDayResult(key, subjects)
        }
        return TimetableResult(week, now)
    }

    fun coursework(evaluations: JSONObject, internals: JSONArray, today: LocalDate, now: Long): Coursework {
        val series = evaluations.optJSONArray("series_exams").objects().filter { it.text("mark").isNotEmpty() }
        return Coursework(
            assignments = evaluations.optJSONArray("assignments").objects().map { assignment(it, today) },
            marks = Marks(
                sessionals = numbered(series),
                internals = internals.objects().map { r ->
                    val mark = listOf("final_mark", "mark", "obtained_mark").firstNotNullOfOrNull { r.number(it) }
                    val name = r.text("subject_name")
                    val subject = if (name.isEmpty()) r.text("subject") else listOf(code(r, "code"), name).filter { it.isNotEmpty() }.joinToString(" - ")
                    Mark(subject, mark?.let(::plain).orEmpty(), r.number("max_mark")?.let(::plain).orEmpty())
                },
                moduleTests = evaluations.optJSONArray("module_tests").objects().filter { it.text("mark").isNotEmpty() }
                    .map { mark(it, exam = examNumber(it)?.toString().orEmpty()) },
            ),
            updatedAt = now,
        )
    }

    /** Exams are named freely ("Series 1", "Series Exam 2"). One without a number takes the next free one. */
    private fun numbered(exams: List<JSONObject>): Map<Int, List<Mark>> {
        val result = sortedMapOf<Int, List<Mark>>()
        val (known, unknown) = exams.partition { examNumber(it) != null }
        known.groupBy { examNumber(it)!! }.forEach { (number, list) -> result[number] = list.map { mark(it) } }
        unknown.sortedBy { it.text("date") }.groupBy { it.text("title") }.values.forEach { list ->
            result[(result.keys.maxOrNull() ?: 0) + 1] = list.map { mark(it) }
        }
        return result
    }

    private fun examNumber(exam: JSONObject): Int? =
        Regex("""\b(\d)\b""").findAll(exam.text("title")).lastOrNull()?.value?.toInt()

    private fun mark(entry: JSONObject, exam: String = "") = entry.text("mark").let { raw ->
        Mark(
            subject = fullName(entry, "subject"),
            obtained = raw.toDoubleOrNull()?.let(::plain) ?: if (raw.equals("AB", ignoreCase = true)) "Absent" else raw,
            max = entry.number("maximum_mark")?.takeIf { it > 0 }?.let(::plain).orEmpty(),
            exam = exam,
        )
    }

    private fun assignment(a: JSONObject, today: LocalDate): Assignment {
        val lastDate = a.text("last_date").take(10)
        val submitted = a.text("status").equals("SUBMITTED", ignoreCase = true)
        val open = !submitted && a.text("mark").isEmpty()
        val overdue = parseEtlabDate(lastDate)?.isBefore(today) ?: false
        return Assignment(
            id = a.text("id"),
            subject = fullName(a, "subject"),
            title = a.text("title"),
            details = plainText(a.text("details")),
            issued = a.text("issue_date").take(10),
            lastDate = lastDate,
            // The file needs a signed-in request, which opening a link in the browser isn't.
            questionUrl = "",
            due = open && (!overdue || a.optBoolean("can_submit")),
            submitted = submitted,
        )
    }

    private fun periods(records: JSONArray?): List<PeriodRecord> = records.objects().mapNotNull { r ->
        val status = r.text("status").lowercase()
        val present = when {
            !r.isNull("counts_as_present") -> r.optBoolean("counts_as_present")
            "duty" in status || "present" in status -> true
            "absent" in status -> false
            else -> return@mapNotNull null
        }
        val topics = r.optJSONArray("covered_topics")?.strings()
            ?: r.text("covered_topics").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        PeriodRecord(r.number("hour")?.toInt() ?: 0, fullName(r, "sub"), present, topics)
    }.sortedBy { it.hour }

    /** A month without classes may come as an empty list instead of an empty object. */
    private fun emptyDays(body: JSONObject): JSONObject =
        if (body.has("days") && (body.isNull("days") || body.optJSONArray("days")?.length() == 0)) JSONObject()
        else throw ParsingException("The new Etlab sent no calendar.")

    /** "CODE - Name", the way the rest of the app expects it. */
    private fun fullName(o: JSONObject, nameKey: String): String {
        val code = code(o, "subject_code")
        val name = o.text("subject_name").ifEmpty { o.text(nameKey) }
        return if (code.isEmpty() || name.uppercase().startsWith(code)) name else "$code - $name"
    }

    /** Etlab may add the batch, as in "GAPHT121 (B)". Custom names are saved under the plain code. */
    private fun code(o: JSONObject, key: String): String =
        o.text("display_code").ifEmpty { o.text(key) }.replace(Regex("""\s*\([^)]*\)$"""), "").uppercase()

    private fun JSONObject.number(key: String): Double? = text(key).removeSuffix("%").trim().toDoubleOrNull()

    private fun plain(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private val DAY_KEYS = listOf("M", "T", "W", "Th", "F")
}
