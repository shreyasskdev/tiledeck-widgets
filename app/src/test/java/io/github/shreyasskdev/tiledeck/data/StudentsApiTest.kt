package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Runs the new API client against canned answers. 2 December 2026 is a Wednesday. */
class StudentsApiTest {

    private val requests = mutableListOf<Pair<Request, String>>()
    private val answers = mutableMapOf(
        "login" to (200 to """{"login":1,"token":"t","profile_name":"Someone"}"""),
        "attendancebysubject" to (200 to """[
            {"code":"CST301","subject":"Automata","class_attended":"40","total_classes":48.0,"percentage":"83.3%"},
            {"code":"GAPHT121 (B)","subject":"Physics","class_attended":10,"total_classes":12,"percentage":null}]"""),
        "timetablenew" to (200 to """{"timetable":[
            {"date":"2026-12-01","day":"Tuesday","sub":[],"holiday_name":"Founders Day"},
            {"date":"2026-12-02","day":"Wednesday","sub":[
              {"hour":1,"subject":"Automata","subject_code":"CST301"},
              {"hour":"2","subject":"Networks","subject_code":"CST303","suspended":true}]},
            {"date":"2026-12-09","day":"Wednesday","sub":[{"hour":1,"subject":"Next week"}]}]}"""),
        "attendancebyday" to (200 to """{"days":{
            "2026-12-02":[
              {"hour":2,"sub":"Networks","subject_code":"CST303","status":"Absent","covered_topics":["TCP"]},
              {"hour":1,"sub":"Automata","subject_code":"CST301","status":"Duty Leave","counts_as_present":true,"covered_topics":"DFA, NFA"}]}}"""),
        "evaluations" to (200 to """{
            "series_exams":[
              {"id":1,"subject":"Automata","subject_code":"CST301","title":"Series Exam 1","maximum_mark":"50","mark":44},
              {"id":2,"subject":"Networks","subject_code":"CST303","title":"Series Exam 2","maximum_mark":50,"mark":"AB"},
              {"id":3,"subject":"Networks","subject_code":"CST303","title":"Series Exam 3","maximum_mark":50,"mark":""}],
            "module_tests":[],
            "assignments":[
              {"id":7,"subject":"Automata","subject_code":"CST301","title":"Sheet 1","last_date":"2026-12-05","status":"","mark":""},
              {"id":8,"subject":"Automata","subject_code":"CST301","title":"Sheet 0","last_date":"2026-11-05","status":"SUBMITTED"}]}"""),
        "resultinternal" to (200 to """[{"subject":"CST301 - Automata","final_mark":"41.5","max_mark":"50"},{"subject":"CST303 - Networks","final_mark":"-","max_mark":50}]"""),
    )

    private val api = StudentsApi(
        LBSCEK,
        OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request() to Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val (code, body) = answers.getValue(chain.request().url.pathSegments.last())
            Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build(),
        today = { LocalDate.of(2026, 12, 2) },
    )

    private fun count(endpoint: String) = requests.count { it.first.url.pathSegments.last() == endpoint }

    @Test
    fun `attendance and this week's timetable are read`() = runBlocking {
        val fetched = api.fetchAttendance("n1", "p")
        val (automata, physics) = fetched.attendance.subjects
        assertEquals(40 to 48, automata.present to automata.total)
        assertEquals(83.3, automata.percent, 0.001)
        assertEquals("GAPHT121", physics.code)
        assertEquals(50 to 60, fetched.attendance.totalPresent to fetched.attendance.totalHours)

        val week = fetched.timetable!!.timetable
        assertEquals(listOf("M", "T", "W", "Th", "F"), week.map { it.day })
        assertEquals(listOf(TimetableSubjectResult(1, "CST301 - Automata", "Present")), week[2].subjects)

        assertTrue(requests.all { it.first.url.host == "api2.students.etlab.app" && it.first.header("X-Institute-ID") == "lbscek" })
        assertTrue(requests.first().second.contains("\"institute_id\":\"lbscek\""))
        assertEquals("Bearer t", requests.last().first.header("Authorization"))
    }

    @Test
    fun `calendar counts duty leave as present and shows holidays`() = runBlocking {
        val month = api.fetchMonth("n2", "p", 2026, 12)
        assertEquals(listOf("2026-12-01" to true, "2026-12-02" to false), month.days.map { it.date to it.holiday })
        val (first, second) = month.days[1].periods
        assertEquals(PeriodRecord(1, "CST301 - Automata", true, listOf("DFA", "NFA")), first)
        assertEquals(PeriodRecord(2, "CST303 - Networks", false, listOf("TCP")), second)
    }

    @Test
    fun `an empty month is not an error`() = runBlocking {
        answers["attendancebyday"] = 200 to """{"days":[]}"""
        answers["timetablenew"] = 500 to "oops"
        assertTrue(api.fetchMonth("n3", "p", 2026, 12).days.isEmpty())
    }

    @Test
    fun `marks and assignments are read`() = runBlocking {
        val work = api.fetchCoursework("n4", "p")
        assertEquals(Mark("CST301 - Automata", "44", "50"), work.marks.sessionals.getValue(1).single())
        assertEquals("Absent", work.marks.sessionals.getValue(2).single().obtained)
        assertFalse("unpublished exams are left out", 3 in work.marks.sessionals)
        assertEquals(listOf("41.5", ""), work.marks.internals.map { it.obtained })
        assertEquals(listOf(true, false), work.assignments.map { it.due })
        assertEquals(listOf(false, true), work.assignments.map { it.submitted })
    }

    @Test
    fun `an expired login is renewed once`() = runBlocking {
        api.fetchCoursework("n5", "p")
        answers["evaluations"] = 401 to "{}"
        val error = assertThrows(ParsingException::class.java) { runBlocking { api.fetchCoursework("n5", "p") } }
        assertTrue(error.message!!.contains("evaluations, HTTP 401"))
        assertEquals(2, count("login"))
    }

    @Test
    fun `a wrong password is told apart from an outage`() {
        answers["login"] = 401 to """{"login":false,"error":"Incorrect username or password"}"""
        val rejected = assertThrows(LoginRejectedException::class.java) { runBlocking { api.fetchAttendance("n6", "p") } }
        assertEquals("Incorrect username or password", rejected.message)

        answers["login"] = 503 to "<html>Service Suspended</html>"
        assertThrows(ParsingException::class.java) { runBlocking { api.fetchAttendance("n6", "p") } }
    }
}
