package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A busy or broken server must never look like a wrong password: three of those stop the background refresh. */
class ServerTroubleTest {

    private fun client(answer: (endpoint: String) -> Pair<Int, String>) = OkHttpClient.Builder().addInterceptor { chain ->
        val (code, body) = answer(chain.request().url.pathSegments.last())
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private fun loginError(code: Int, body: String): List<Throwable> = client { code to body }.let { client ->
        listOf(EtlabRepository(LBSCEK, client), StudentsApi(LBSCEK, client)).map { source ->
            runBlocking { runCatching { source.fetchAttendance("trouble", "p") }.exceptionOrNull()!! }
        }
    }

    @Test
    fun `a busy server is not a wrong password`() {
        val answers = listOf(
            500 to """{"message":"Server Error"}""",
            503 to """{"login":false,"error":"Service Unavailable"}""",
            429 to """{"message":"Too Many Attempts."}""",
            200 to """{"login":false,"error":"Too many login attempts. Please try again in 60 seconds."}""",
            200 to """{"login":false,"error":"Server is busy, try again later"}""",
            200 to "{}",
        )
        for ((code, body) in answers) loginError(code, body).forEach {
            assertFalse("HTTP $code $body gave $it", it.isRejectedLogin)
        }
    }

    @Test
    fun `a wrong password still is`() {
        val answers = listOf(
            200 to """{"login":false}""",
            200 to """{"login":false,"error":"Incorrect username or password."}""",
            401 to """{"login":false,"error":"Invalid login. Please try again."}""",
        )
        for ((code, body) in answers) loginError(code, body).forEach {
            assertTrue("HTTP $code $body gave $it", it.isRejectedLogin)
        }
    }

    @Test
    fun `odd values don't break the numbers`() = runBlocking {
        val etlab = EtlabRepository(LBSCEK, client { endpoint ->
            200 to when (endpoint) {
                "login" -> """{"login":true,"access_token":"t","sem_id":42}"""
                "attendancebysubject" ->
                    """{"login":true,"total_percent":"NaN","subjects":[{"code":"CST301","subject":null,"total_subject":"0/0","percentage_subject":"NaN"}]}"""
                "timetable" -> """{"login":true,"timetable":[{"day":"M","sub":[{"hour":1,"subject":null}]}]}"""
                else -> "{}"
            }
        })
        val fetched = etlab.fetchAttendance("odd", "p")
        assertEquals(0.0, fetched.attendance.overallPercent, 0.0)
        assertEquals("", fetched.attendance.subjects.single().name)
        assertEquals("", fetched.timetable!!.timetable.single().subjects.single().subject)
        assertEquals(fetched.attendance, AttendanceResult.fromJson(fetched.attendance.toJson()))
    }
}
