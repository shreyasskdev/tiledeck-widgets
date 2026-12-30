package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject

data class SubjectAttendance(
    val code: String,
    /** Real subject name, as fetched from Etlab's own API. May be blank on old cached data. */
    val name: String,
    val present: Int,
    val total: Int,
    val percent: Double,
    /** The same counts with duty leave counted as attended. Null when Etlab didn't send them. */
    val dutyPresent: Int? = null,
    val dutyTotal: Int? = null,
)

data class AttendanceResult(
    val subjects: List<SubjectAttendance>,
    val totalPresent: Int,
    val totalHours: Int,
    val overallPercent: Double,
    val updatedAt: Long
) {
    val hasDutyLeave: Boolean
        get() = subjects.any { it.dutyTotal != null && it.dutyPresent != it.present }

    /** The numbers to show: as recorded, or with duty leave counted as attended. */
    fun view(includeDutyLeave: Boolean): AttendanceResult {
        if (!includeDutyLeave || subjects.none { it.dutyTotal != null }) return this
        val adjusted = subjects.map { s ->
            val present = s.dutyPresent
            val total = s.dutyTotal
            if (present == null || total == null) s
            else s.copy(present = present, total = total, percent = if (total > 0) present * 100.0 / total else 0.0)
        }
        val present = adjusted.sumOf { it.present }
        val total = adjusted.sumOf { it.total }
        return copy(
            subjects = adjusted,
            totalPresent = present,
            totalHours = total,
            overallPercent = if (total > 0) present * 100.0 / total else 0.0,
        )
    }

    fun toJson(): String {
        val root = JSONObject()
        val arr = JSONArray()
        subjects.forEach { s ->
            val o = JSONObject()
            o.put("code", s.code)
            o.put("name", s.name)
            o.put("present", s.present)
            o.put("total", s.total)
            o.put("percent", s.percent)
            s.dutyPresent?.let { o.put("dutyPresent", it) }
            s.dutyTotal?.let { o.put("dutyTotal", it) }
            arr.put(o)
        }
        root.put("subjects", arr)
        root.put("totalPresent", totalPresent)
        root.put("totalHours", totalHours)
        root.put("overallPercent", overallPercent)
        root.put("updatedAt", updatedAt)
        return root.toString()
    }

    companion object {
        fun fromJson(json: String): AttendanceResult {
            val root = JSONObject(json)
            val arr = root.getJSONArray("subjects")
            val subjects = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SubjectAttendance(
                    code = o.getString("code"),
                    name = o.optString("name", ""),
                    present = o.getInt("present"),
                    total = o.getInt("total"),
                    percent = o.getDouble("percent"),
                    dutyPresent = if (o.has("dutyPresent")) o.getInt("dutyPresent") else null,
                    dutyTotal = if (o.has("dutyTotal")) o.getInt("dutyTotal") else null,
                )
            }
            return AttendanceResult(
                subjects = subjects,
                totalPresent = root.getInt("totalPresent"),
                totalHours = root.getInt("totalHours"),
                overallPercent = root.getDouble("overallPercent"),
                updatedAt = root.getLong("updatedAt")
            )
        }
    }
}

class InvalidCredentialsException : Exception("Invalid username or password")
/** Etlab refused the login and said why. */
class LoginRejectedException(message: String) : Exception(message)
class SessionExpiredException : Exception("Etlab session expired")
class ParsingException(message: String) : Exception(message)
/** Etlab wants fewer logins for now, so the same server should be left alone for a while. */
class TooManyLoginsException : Exception("Etlab is busy and asks to wait. Try again in a few minutes.")

/** Etlab answered, and said no to this username and password. */
internal val Throwable.isRejectedLogin: Boolean
    get() = this is InvalidCredentialsException || this is LoginRejectedException

/** Messages that are about the app or the server, not about this login. */
private val SERVER_TROUBLE = Regex("update|upgrade|discontinu|maintenance|version|busy|unavailable|temporar|server|timed? ?out", RegexOption.IGNORE_CASE)
private val TOO_MANY = Regex("too many|rate limit", RegexOption.IGNORE_CASE)

/**
 * Why a login without a token failed. Only an answer that really is about the username or password
 * counts as a rejected login, because a few of those stop the background refresh.
 */
internal fun loginFailure(httpCode: Int, answer: JSONObject, reason: String): Exception = when {
    httpCode == 429 || TOO_MANY.containsMatchIn(reason) || TOO_MANY.containsMatchIn(answer.text("message")) -> TooManyLoginsException()
    httpCode >= 500 || httpCode == 404 || httpCode == 408 ->
        ParsingException("Etlab isn't working properly right now (HTTP $httpCode). Try again later.")
    SERVER_TROUBLE.containsMatchIn(reason) -> ParsingException(reason)
    reason.isNotEmpty() -> LoginRejectedException(reason)
    answer.has("login") || httpCode == 401 -> InvalidCredentialsException()
    else -> ParsingException("Etlab returned an unexpected login response.")
}

/** Leaves out "NaN", which Kotlin accepts as a number but which can't be saved or shown. */
internal fun String.toPercentOrNull(): Double? = replace("%", "").trim().toDoubleOrNull()?.takeIf { it.isFinite() }
