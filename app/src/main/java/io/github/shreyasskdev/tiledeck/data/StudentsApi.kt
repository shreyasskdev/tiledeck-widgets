package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Talks to the API behind Etlab's newer "Etlab Students" app, at [ETLAB_STUDENTS_URL]. All colleges
 * share one address, so the [college] is named in each request.
 *
 * Etlab doesn't document this API. The endpoints and fields were learned from the open-source
 * ETBridge project (github.com/ET-Bridge/android).
 */
class StudentsApi(
    private val college: College,
    private val client: OkHttpClient = OkHttpClient(),
    private val today: () -> LocalDate = LocalDate::now,
) : EtlabSource {

    private class Session(val collegeId: String, val username: String, val password: String, val token: String)

    /** Signed in, but this request was turned away. */
    private class RefusedException(endpoint: String, code: Int) :
        Exception("The new Etlab refused the request ($endpoint, HTTP $code).")

    override suspend fun fetchAttendance(username: String, password: String): EtlabRepository.FetchResult =
        withSession(username, password) { token ->
            val now = System.currentTimeMillis()
            val attendance = StudentsApiParser.attendance(list("attendancebysubject", token), now)
            val timetable = runCatching { fetchTimetable(token, now) }.getOrNull()
            EtlabRepository.FetchResult(attendance, timetable)
        }

    override suspend fun fetchMonth(username: String, password: String, year: Int, month: Int): MonthAttendance =
        withSession(username, password) { token ->
            val target = YearMonth.of(year, month)
            // Holidays are only in the timetable. The calendar is still useful without them.
            val holidays = runCatching { StudentsApiParser.holidays(timetableDays(token, target)) }.getOrDefault(emptySet())
            StudentsApiParser.month(attendanceByDay(token, target), holidays, target, System.currentTimeMillis())
        }

    override suspend fun fetchCoursework(username: String, password: String): Coursework =
        withSession(username, password) { token ->
            StudentsApiParser.coursework(
                evaluations = json("evaluations", token),
                internals = list("resultinternal", token),
                today = today(),
                now = System.currentTimeMillis(),
            )
        }

    /** The API lists dated days. The widget wants one week, so take this week's. */
    private fun fetchTimetable(token: String, now: Long): TimetableResult {
        val day = today()
        val monday = day.with(DayOfWeek.MONDAY)
        val months = setOf(YearMonth.from(monday), YearMonth.from(monday.plusDays(4)), YearMonth.from(day))
        val days = months.flatMap { timetableDays(token, it) }
        val marks = runCatching {
            StudentsApiParser.marksOn(attendanceByDay(token, YearMonth.from(day)), day)
        }.getOrDefault(emptyMap())
        return StudentsApiParser.timetable(days, marks, day, now)
    }

    private fun timetableDays(token: String, month: YearMonth): List<JSONObject> {
        val body = call("timetablenew", token, mapOf("month" to month.toString()))
        return StudentsApiParser.array(body, "timetable", "timetablenew").objects()
    }

    private fun attendanceByDay(token: String, month: YearMonth): JSONObject =
        parse("attendancebyday") {
            JSONObject(
                call(
                    "attendancebyday", token,
                    payload = JSONObject().put("month", month.monthValue).put("year", month.year),
                )
            )
        }

    private fun json(endpoint: String, token: String): JSONObject = parse(endpoint) { JSONObject(call(endpoint, token)) }

    private fun list(endpoint: String, token: String): JSONArray =
        StudentsApiParser.array(call(endpoint, token), "subjects", endpoint)

    /** Runs [block] with a login. It is kept in memory and renewed once when Etlab rejects it. */
    private suspend fun <T> withSession(username: String, password: String, block: (String) -> T): T =
        withContext(Dispatchers.IO) {
            session?.takeIf { it.collegeId == college.id && it.username == username && it.password == password }?.let { known ->
                try {
                    return@withContext block(known.token)
                } catch (e: RefusedException) {
                    session = null
                }
            }
            val token = login(username, password)
            session = Session(college.id, username, password, token)
            try {
                block(token)
            } catch (e: RefusedException) {
                throw ParsingException(e.message.orEmpty())
            }
        }

    private fun login(username: String, password: String): String {
        val payload = JSONObject()
            .put("username", username)
            .put("password", password)
            .put("institute_id", college.id)
        val request = request("login").post(payload.toString().toRequestBody(jsonMediaType)).build()
        client.newCall(request).execute().use { response ->
            val json = runCatching { JSONObject(response.body.string()) }.getOrNull()
            if (json == null || response.code >= 500 || response.code == 404 || response.code == 429) {
                throw ParsingException("The new Etlab login didn't work (HTTP ${response.code}).")
            }
            val token = json.text("token")
            val loggedIn = json.optBoolean("login", false) || json.text("login") == "1"
            if (response.isSuccessful && loggedIn && token.isNotEmpty()) return token

            val reason = json.text("error").ifEmpty { json.text("message") }
            throw if (reason.isEmpty()) InvalidCredentialsException() else LoginRejectedException(reason)
        }
    }

    private fun call(
        endpoint: String,
        token: String,
        query: Map<String, String> = emptyMap(),
        payload: JSONObject? = null,
    ): String {
        val request = request(endpoint, query).header("Authorization", "Bearer $token")
        if (payload != null) request.post(payload.toString().toRequestBody(jsonMediaType))
        client.newCall(request.build()).execute().use { response ->
            if (response.code == 401 || response.code == 403) throw RefusedException(endpoint, response.code)
            if (!response.isSuccessful) throw ParsingException("The new Etlab answered with an error ($endpoint, HTTP ${response.code}).")
            return response.body.string()
        }
    }

    private fun request(endpoint: String, query: Map<String, String> = emptyMap()): Request.Builder {
        val url = "$ETLAB_STUDENTS_URL/api/v1/$endpoint".toHttpUrl().newBuilder()
        query.forEach { (name, value) -> url.addQueryParameter(name, value) }
        return Request.Builder()
            .url(url.build())
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Accept", "application/json")
            .header("X-Institute-ID", college.id)
    }

    private inline fun <T> parse(endpoint: String, block: () -> T): T =
        try {
            block()
        } catch (e: JSONException) {
            throw ParsingException("The new Etlab returned an unexpected response ($endpoint).")
        }

    private companion object {
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()

        @Volatile
        var session: Session? = null
    }
}
