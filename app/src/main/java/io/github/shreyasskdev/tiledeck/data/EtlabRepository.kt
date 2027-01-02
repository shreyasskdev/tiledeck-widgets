package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Talks to Etlab's own mobile-app JSON API (the same one the official
 * Android app uses), at the [college]'s own address. This is a *much* more reliable
 * foundation than scraping the web HTML: it's the real backend contract,
 * gives full subject names directly, and needs no session cookies -- just
 * a bearer token from /app/login.
 *
 * Endpoints reverse-engineered from the Etlab Android APK by the
 * open-source `retlab` project (github.com/dcdunkan/retlab /
 * github.com/dcdunkan/retlab-generate).
 */
class EtlabRepository(
    private val college: College,
    private val baseClient: OkHttpClient = OkHttpClient(),
) : EtlabSource {

    data class FetchResult(
        val attendance: AttendanceResult,
        val timetable: TimetableResult? = null,
        /** Which semester this is, when the server says so. */
        val semesterId: String? = null,
    )
    private data class StudentProfile(val semesterId: String)
    private data class Login(val accessToken: String, val semesterId: String)

    private class Session(
        val collegeId: String,
        val username: String,
        val password: String,
        val accessToken: String,
        val semesterId: String,
    )

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun fetchAttendance(username: String, password: String): FetchResult =
        withContext(Dispatchers.IO) {
            val login = login(username, password)
            val accessToken = login.accessToken
            val semesterId = runCatching { currentSemester(login) }.getOrNull()
            val today = LocalDate.now()
            // These don't need each other's answers, so they are asked for at the same time.
            val result = coroutineScope {
                val timetable = async { runCatching { fetchTimetable(accessToken) }.getOrNull() }
                val marks = async {
                    if (semesterId.isNullOrBlank()) emptyMap()
                    else runCatching { fetchDailyAttendance(accessToken, today, semesterId) }.getOrDefault(emptyMap())
                }
                val attendance = fetchAttendanceBySubject(accessToken, semesterId.orEmpty())
                FetchResult(attendance, timetable.await()?.withMarks(today, marks.await()), semesterId)
            }
            if (semesterId != null) session = Session(college.id, username, password, accessToken, semesterId)
            result
        }

    suspend fun fetchSemesters(username: String, password: String): List<Semester> =
        withSession(username, password) { s -> semestersFromJson(parseArray("semesterlist", get("semesterlist", s.accessToken))) }

    /** Attendance of any semester, also a finished one. */
    suspend fun fetchSemesterAttendance(username: String, password: String, semesterId: String): AttendanceResult =
        withSession(username, password) { s -> fetchAttendanceBySubject(s.accessToken, semesterId) }

    /** Marks of any semester. Etlab's assignments aren't split by semester, so they are left out. */
    suspend fun fetchSemesterMarks(username: String, password: String, semesterId: String): Coursework =
        withSession(username, password) { s ->
            coroutineScope {
                Coursework(emptyList(), fetchMarks(s.accessToken, semesterId), System.currentTimeMillis())
            }
        }

    /** Every recorded period of one month, for the calendar. */
    override suspend fun fetchMonth(username: String, password: String, year: Int, month: Int): MonthAttendance =
        withSession(username, password) { s ->
            val payload = JSONObject()
                .put("month", month.toString())
                .put("semester", s.semesterId)
                .put("year", year.toString())
            MonthAttendance.fromEtlab(
                postForObject("attendancebydayperiod", s.accessToken, payload),
                year, month, System.currentTimeMillis(),
            )
        }

    /** Assignments and this semester's marks. */
    override suspend fun fetchCoursework(username: String, password: String): Coursework =
        withSession(username, password) { s ->
            // The four lists don't need each other's answers, so they are asked for at the same time.
            coroutineScope {
                val assignments = async {
                    Coursework.assignmentsFromEtlab(
                        postForObject(
                            "assignments", s.accessToken,
                            JSONObject().put("filter", "").put("sem_id", "").put("sort", ""),
                        )
                    )
                }
                val marks = fetchMarks(s.accessToken, s.semesterId)
                Coursework(
                    assignments = assignments.await(),
                    marks = marks,
                    updatedAt = System.currentTimeMillis(),
                )
            }
        }

    private suspend fun fetchMarks(accessToken: String, semesterId: String): Marks = coroutineScope {
        val payload = { JSONObject().put("sem_id", semesterId) }
        val internals = async { Coursework.marksFromEtlab(postForArray("resultinternal", accessToken, payload())) }
        val moduleTests = async { Coursework.moduleTestsFromEtlab(postForObject("resultmoduletest", accessToken, payload())) }
        val sessionals = fetchSessionals(accessToken, semesterId)
        Marks(sessionals, internals.await(), moduleTests.await())
    }

    /** One request after another: exams are held in order, so the first empty one ends the list. */
    private fun fetchSessionals(accessToken: String, semesterId: String): Map<Int, List<Mark>> {
        val sessionals = sortedMapOf<Int, List<Mark>>()
        for (exam in 1..MAX_SESSIONALS) {
            val marks = Coursework.marksFromEtlab(
                postForArray(
                    "resultsessional", accessToken,
                    JSONObject().put("sem_id", semesterId).put("session", exam.toString()),
                )
            )
            if (marks.isEmpty()) break
            sessionals[exam] = marks
        }
        return sessionals
    }

    /**
     * Runs [block] with a logged-in session. The session is kept in memory and reused, because
     * Etlab rate-limits logins; it is renewed once when Etlab rejects it.
     */
    private suspend fun <T> withSession(username: String, password: String, block: suspend (Session) -> T): T =
        withContext(Dispatchers.IO) {
            session?.takeIf { it.collegeId == college.id && it.username == username && it.password == password }?.let { known ->
                try {
                    return@withContext block(known)
                } catch (e: SessionExpiredException) {
                    session = null
                }
            }
            val login = login(username, password)
            val fresh = Session(college.id, username, password, login.accessToken, currentSemester(login))
            session = fresh
            block(fresh)
        }

    /** The login answer names the semester. The profile, which Etlab may block, is only a fallback. */
    private fun currentSemester(login: Login): String =
        login.semesterId.ifEmpty { fetchProfile(login.accessToken).semesterId }

    private fun postForObject(endpoint: String, accessToken: String, payload: JSONObject): JSONObject {
        val json = runCatching { JSONObject(post(endpoint, accessToken, payload)) }
            .getOrElse { if (it is org.json.JSONException) throw ParsingException("Etlab returned an unexpected response ($endpoint).") else throw it }
        if (!json.optBoolean("login", true)) throw SessionExpiredException()
        return json
    }

    private fun postForArray(endpoint: String, accessToken: String, payload: JSONObject): JSONArray {
        return parseArray(endpoint, post(endpoint, accessToken, payload))
    }

    private fun parseArray(endpoint: String, body: String): JSONArray {
        runCatching { JSONArray(body) }.getOrNull()?.let { return it }
        // An expired session answers with an object instead of a list.
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json != null && !json.optBoolean("login", true)) throw SessionExpiredException()
        throw ParsingException("Etlab returned an unexpected response ($endpoint).")
    }

    private fun get(endpoint: String, accessToken: String): String = send(endpoint, accessToken) { get() }

    private fun post(endpoint: String, accessToken: String, payload: JSONObject): String =
        send(endpoint, accessToken) { post(payload.toString().toRequestBody(jsonMediaType)) }

    private fun send(endpoint: String, accessToken: String, method: Request.Builder.() -> Request.Builder): String {
        val request = Request.Builder()
            .url("${college.baseUrl}/androidapp/app/$endpoint")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .method()
            .build()
        baseClient.newCall(request).execute().use { response ->
            if (response.code == 401) throw SessionExpiredException()
            if (!response.isSuccessful) throw ParsingException("Etlab answered with an error ($endpoint, HTTP ${response.code}).")
            return response.body?.string().orEmpty()
        }
    }

    private fun login(username: String, password: String): Login {
        val payload = JSONObject()
            .put("username", username)
            .put("password", password)
            .toString()

        val request = Request.Builder()
            //.url("${college.baseUrl}/app/login")
            .url("${college.baseUrl}/androidapp/app/login")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        baseClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
                ?: throw if (response.code == 429) TooManyLoginsException() else ParsingException(
                    "Etlab isn't working properly right now (HTTP ${response.code}). Try again later."
                )

            val loggedIn = json.optBoolean("login", false)
            val accessToken = json.optString("access_token", "")

            if (!loggedIn || accessToken.isBlank()) {
                throw loginFailure(response.code, json, json.text("error"))
            }

            return Login(accessToken, json.text("sem_id"))
        }
    }

    private fun fetchProfile(accessToken: String): StudentProfile {
        val request = Request.Builder()
            .url("${college.baseUrl}/androidapp/app/profile")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .post(JSONObject().toString().toRequestBody(jsonMediaType))
            .build()

        baseClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
                ?: throw ParsingException("Etlab returned an unexpected profile response.")

            if (!json.optBoolean("login", true)) throw SessionExpiredException()

            val semesterId = json.optString("sem_id", "").trim()
            if (semesterId.isBlank()) throw ParsingException("No current semester found in profile.")
            return StudentProfile(semesterId)
        }
    }

    private fun fetchAttendanceBySubject(accessToken: String, semesterId: String): AttendanceResult {
        val payload = JSONObject().put("sem_id", semesterId).toString()

        val request = Request.Builder()
            //.url("${college.baseUrl}/app/attendancebysubject")
            .url("${college.baseUrl}/androidapp/app/attendancebysubject")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        baseClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
                ?: throw ParsingException("Etlab returned an unexpected attendance response.")

            if (!json.optBoolean("login", true)) {
                throw SessionExpiredException()
            }

            val subjectsJson = json.optJSONArray("subjects")
                ?: throw ParsingException("No subjects found in Etlab's response.")

            val subjects = mutableListOf<SubjectAttendance>()
            var sumPresent = 0
            var sumTotal = 0

            for (i in 0 until subjectsJson.length()) {
                val s = subjectsJson.optJSONObject(i) ?: continue
                val code = s.text("code").uppercase()
                val name = s.text("subject")
                if (code.isBlank()) continue

                // "total_subject" is formatted "present/total", e.g. "23/24".
                val raw = s.optString("total_subject", "").trim()
                val parts = raw.split("/")
                val present = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
                val total = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0

                val percent = s.text("percentage_subject").toPercentOrNull()
                    ?: if (total > 0) (present * 100.0 / total) else 0.0

                // Same format, with duty leave counted as attended.
                val duty = s.optString("total_dutyleave", "").split("/").map { it.trim().toIntOrNull() }

                subjects.add(
                    SubjectAttendance(
                        code = code,
                        name = name,
                        present = present,
                        total = total,
                        percent = percent,
                        dutyPresent = duty.getOrNull(0).takeIf { duty.size == 2 && duty[1] != null },
                        dutyTotal = duty.getOrNull(1).takeIf { duty[0] != null },
                    )
                )
                sumPresent += present
                sumTotal += total
            }

            val overallPercent = json.text("total_percent").toPercentOrNull()
                ?: if (sumTotal > 0) (sumPresent * 100.0 / sumTotal) else 0.0

            return AttendanceResult(
                subjects = subjects,
                totalPresent = sumPresent,
                totalHours = sumTotal,
                overallPercent = overallPercent,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    private fun fetchTimetable(accessToken: String): TimetableResult {
        val payload = JSONObject().toString()

        val request = Request.Builder()
            .url("${college.baseUrl}/androidapp/app/timetable")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        baseClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
                ?: throw ParsingException("Etlab returned an unexpected timetable response.")

            if (!json.optBoolean("login", true)) {
                throw SessionExpiredException()
            }

            val timetableJson = json.optJSONArray("timetable")
                ?: throw ParsingException("No timetable found in Etlab's response.")

            val days = mutableListOf<TimetableDayResult>()
            for (i in 0 until timetableJson.length()) {
                val dayJson = timetableJson.optJSONObject(i) ?: continue
                val day = dayJson.optString("day", "")
                val subjectsJson = dayJson.optJSONArray("sub") ?: JSONArray()

                val subjects = mutableListOf<TimetableSubjectResult>()
                for (j in 0 until subjectsJson.length()) {
                    val subJson = subjectsJson.optJSONObject(j) ?: continue
                    val hour = subJson.optInt("hour", 0)
                    val subject = subJson.text("subject")
                    subjects.add(TimetableSubjectResult(hour, subject))
                }
                days.add(TimetableDayResult(day, subjects))
            }
            return TimetableResult(days, System.currentTimeMillis())
        }
    }

    /** Adds today's present and absent marks, by hour, to today's row. */
    private fun TimetableResult.withMarks(today: LocalDate, marks: Map<Int, String>): TimetableResult {
        val todayKey = etlabDayKey(today) ?: return this
        return copy(timetable = timetable.map { day ->
            if (day.day != todayKey) day
            else day.copy(subjects = day.subjects.map { it.copy(attendanceStatus = marks[it.hour]) })
        })
    }

    private fun fetchDailyAttendance(
        accessToken: String,
        date: LocalDate,
        semesterId: String
    ): Map<Int, String> {
        val payload = JSONObject()
            .put("date", date.toString())
            .put("semester", semesterId)
            .toString()

        val request = Request.Builder()
            .url("${college.baseUrl}/androidapp/app/attendancebydaydate")
            .header("User-Agent", ETLAB_USER_AGENT)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        baseClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
                ?: throw ParsingException("Etlab returned an unexpected daily attendance response.")
            val attends = json.optJSONArray("attends") ?: return emptyMap()

            return buildMap {
                for (index in 0 until attends.length()) {
                    val entry = attends.optJSONObject(index) ?: continue
                    val hour = entry.optInt("hour", 0)
                    val attendance = entry.optString("attendance", "").trim()
                    if (hour > 0 && attendance.isNotEmpty()) put(hour, attendance)
                }
            }
        }
    }

    private fun etlabDayKey(date: LocalDate): String? = when (date.dayOfWeek.value) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "Th"
        5 -> "F"
        else -> null
    }

    private companion object {
        const val MAX_SESSIONALS = 8

        @Volatile
        var session: Session? = null
    }
}
