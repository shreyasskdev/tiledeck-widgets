package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs the repository against canned answers, with the profile page blocked as it is on the live site. */
class EtlabRepositoryTest {

    // The repository asks for several things at once, so this is filled from several threads.
    private val requests = CopyOnWriteArrayList<Pair<String, String>>()

    private fun repository(login: String, answer: (endpoint: String, token: String) -> String? = { _, _ -> null }) = EtlabRepository(
        LBSCEK,
        OkHttpClient.Builder().addInterceptor { chain ->
            val endpoint = chain.request().url.pathSegments.last()
            requests += endpoint to Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val token = chain.request().header("Authorization").orEmpty().removePrefix("Bearer ")
            val body = answer(endpoint, token) ?: when (endpoint) {
                "login" -> login
                "attendancebysubject" ->
                    """{"login":true,"subjects":[{"code":"CST301","subject":"FLAT","total_subject":"9/10","percentage_subject":"90%"}]}"""
                "attendancebydayperiod" ->
                    """{"login":true,"attends":[{"date":"2026-12-04","periods":[{"hour":1,"subject":"FLAT","attendance":"present"}]}]}"""
                "assignments" -> """{"login":true,"assignments":[]}"""
                "resultsessional", "resultinternal" -> "[]"
                "resultmoduletest" -> """{"login":true,"module_test":[]}"""
                else -> null
            }
            Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 403 else 200).message("")
                .body((body ?: "<!DOCTYPE html>").toResponseBody("text/html".toMediaType()))
                .build()
        }.build()
    )

    private fun bodyOf(endpoint: String) = requests.first { it.first == endpoint }.second

    @Test
    fun `calendar and marks load when the profile is blocked`() = runBlocking {
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":42}""")
        assertEquals(1, etlab.fetchMonth("a", "p", 2026, 12).recorded)
        assertTrue(etlab.fetchCoursework("a", "p").assignments.isEmpty())

        assertTrue(bodyOf("attendancebydayperiod").contains("\"semester\":\"42\""))
        assertTrue(bodyOf("resultinternal").contains("\"sem_id\":\"42\""))
        assertFalse(requests.any { it.first == "profile" })
        assertEquals("the login is reused", 1, requests.count { it.first == "login" })
    }

    @Test
    fun `a past semester is asked for by its own ID`() = runBlocking {
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":42}""") { endpoint, _ ->
            """[{"id":"42","name":"Semester 6"},{"id":"37","name":"Semester 5"}]""".takeIf { endpoint == "semesterlist" }
        }
        assertEquals(listOf("42", "37"), etlab.fetchSemesters("s", "p").map { it.id })
        assertEquals(9, etlab.fetchSemesterAttendance("s", "p", "37").totalPresent)
        etlab.fetchSemesterMarks("s", "p", "37")

        assertEquals("the list is a GET request", "", bodyOf("semesterlist"))
        listOf("attendancebysubject", "resultsessional", "resultinternal", "resultmoduletest")
            .forEach { assertTrue(it, bodyOf(it).contains("\"sem_id\":\"37\"")) }
        assertEquals("the login is reused", 1, requests.count { it.first == "login" })
    }

    @Test
    fun `attendance still loads when no semester is known`() = runBlocking {
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":null}""")
        assertEquals(9, etlab.fetchAttendance("b", "p").attendance.totalPresent)
        assertTrue(bodyOf("attendancebysubject").contains("\"sem_id\":\"\""))
    }

    @Test
    fun `attendance, timetable and today's marks are asked for at the same time`() = runBlocking {
        val together = CountDownLatch(3)
        var allArrived = true
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":42}""") { endpoint, _ ->
            if (endpoint != "login") {
                together.countDown()
                // Nobody gets an answer until all three have asked.
                if (!together.await(5, TimeUnit.SECONDS)) allArrived = false
            }
            when (endpoint) {
                "timetable" -> listOf("M", "T", "W", "Th", "F").joinToString(",", """{"login":true,"timetable":[""", "]}") {
                    """{"day":"$it","sub":[{"hour":1,"subject":"FLAT"},{"hour":2,"subject":"DBMS"}]}"""
                }
                "attendancebydaydate" -> """{"login":true,"attends":[{"hour":2,"attendance":"absent"}]}"""
                else -> null
            }
        }
        val fetched = etlab.fetchAttendance("c", "p")

        assertTrue("all three were waiting together", allArrived)
        assertEquals(9, fetched.attendance.totalPresent)
        val marks = fetched.timetable!!.timetable.flatMap { day -> day.subjects.map { Triple(day.day, it.hour, it.attendanceStatus) } }
            .filter { it.third != null }
        val today = mapOf(1 to "M", 2 to "T", 3 to "W", 4 to "Th", 5 to "F")[LocalDate.now().dayOfWeek.value]
        assertEquals("only today's row is marked", listOfNotNull(today?.let { Triple(it, 2, "absent") }), marks)
    }

    @Test
    fun `a session that expires during several requests is renewed once`() = runBlocking {
        var logins = 0
        val etlab = repository("") { endpoint, token ->
            when {
                endpoint == "login" -> """{"login":true,"access_token":"t${++logins}","sem_id":42}"""
                token == "t1" && endpoint != "attendancebydayperiod" -> """{"login":false}"""
                else -> null
            }
        }
        etlab.fetchMonth("d", "p", 2026, 12)
        assertTrue(etlab.fetchCoursework("d", "p").assignments.isEmpty())
        assertEquals(2, logins)
    }

    @Test
    fun `attendance still loads when the timetable fails`() = runBlocking {
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":42}""")
        val fetched = etlab.fetchAttendance("e", "p")
        assertEquals(9, fetched.attendance.totalPresent)
        assertEquals(null, fetched.timetable)
    }

    @Test
    fun `an outage page never reaches the student`() {
        val etlab = repository("<html><head><title>503</title></head></html>")
        val error = assertThrows(ParsingException::class.java) { runBlocking { etlab.fetchAttendance("f", "p") } }
        assertFalse(error.message!!.contains("<"))
        assertFalse(error.isRejectedLogin)
    }

    @Test
    fun `a wrong password counts as a rejected login`() {
        listOf("""{"login":false}""", """{"login":false,"error":"Incorrect username or password"}""").forEach { answer ->
            val error = runCatching { runBlocking { repository(answer).fetchAttendance("g", "p") } }.exceptionOrNull()
            assertTrue("$error", error!!.isRejectedLogin)
        }
    }
}
