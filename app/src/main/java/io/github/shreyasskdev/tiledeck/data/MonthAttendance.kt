package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject

data class PeriodRecord(
    val hour: Int,
    val subject: String,
    val present: Boolean,
    val topics: List<String> = emptyList(),
)

data class DayRecord(
    /** ISO date, e.g. 2026-12-04. */
    val date: String,
    val holiday: Boolean,
    val periods: List<PeriodRecord>,
    /** Periods the timetable had that day, when Etlab says so. */
    val scheduled: Int? = null,
) {
    val missed: Int get() = periods.count { !it.present }
    val missedAll: Boolean get() = !holiday && periods.isNotEmpty() && missed == periods.size
}

data class MonthAttendance(
    val year: Int,
    val month: Int,
    val days: List<DayRecord>,
    val updatedAt: Long,
) {
    private val byDate = days.associateBy { it.date }

    fun day(day: Int): DayRecord? = byDate["%04d-%02d-%02d".format(java.util.Locale.ROOT, year, month, day)]

    val recorded: Int get() = days.sumOf { it.periods.size }
    val missed: Int get() = days.sumOf { it.missed }
    val fullDaysMissed: Int get() = days.count { it.missedAll }

    fun toJson(): String = JSONObject()
        .put("year", year)
        .put("month", month)
        .put("updatedAt", updatedAt)
        .put("days", JSONArray().apply {
            days.forEach { d ->
                put(
                    JSONObject()
                        .put("date", d.date)
                        .put("holiday", d.holiday)
                        .apply { d.scheduled?.let { put("scheduled", it) } }
                        .put("periods", JSONArray().apply {
                            d.periods.forEach { p ->
                                put(
                                    JSONObject()
                                        .put("hour", p.hour)
                                        .put("subject", p.subject)
                                        .put("present", p.present)
                                        .put("topics", JSONArray(p.topics))
                                )
                            }
                        })
                )
            }
        })
        .toString()

    companion object {
        fun cacheKey(year: Int, month: Int) = "month_${year}_$month"

        fun fromJson(json: String): MonthAttendance {
            val root = JSONObject(json)
            return MonthAttendance(
                year = root.getInt("year"),
                month = root.getInt("month"),
                updatedAt = root.optLong("updatedAt"),
                days = root.getJSONArray("days").objects().map { d ->
                    DayRecord(
                        date = d.getString("date"),
                        holiday = d.optBoolean("holiday"),
                        scheduled = if (d.has("scheduled")) d.getInt("scheduled") else null,
                        periods = d.getJSONArray("periods").objects().map { p ->
                            PeriodRecord(p.optInt("hour"), p.getString("subject"), p.getBoolean("present"), p.optJSONArray("topics").strings())
                        },
                    )
                },
            )
        }

        /** Parses the answer of Etlab's attendancebydayperiod endpoint. */
        fun fromEtlab(body: JSONObject, year: Int, month: Int, now: Long): MonthAttendance {
            val attends = body.optJSONArray("attends")
                ?: throw ParsingException("No calendar found in Etlab's response.")
            val days = attends.objects().map { d ->
                DayRecord(
                    date = d.optString("date").take(10),
                    holiday = d.optBoolean("holiday"),
                    scheduled = d.optInt("totalperiod", 0).takeIf { it > 0 },
                    periods = d.optJSONArray("periods").objects().mapNotNull { p ->
                        val subject = p.text("subject")
                        val attendance = p.text("attendance").lowercase()
                        if (subject.isEmpty() || (attendance != "present" && attendance != "absent")) null
                        else PeriodRecord(p.optInt("hour"), subject, attendance == "present", p.optJSONArray("topic_cov").strings())
                    }.sortedBy { it.hour },
                )
            }
            return MonthAttendance(year, month, days.filter { it.holiday || it.periods.isNotEmpty() }, now)
        }
    }
}

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList()
    else (0 until length()).map { optString(it).trim() }.filter { it.isNotEmpty() && it != "null" }

/** A trimmed string; missing and JSON null both become "". */
internal fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()
