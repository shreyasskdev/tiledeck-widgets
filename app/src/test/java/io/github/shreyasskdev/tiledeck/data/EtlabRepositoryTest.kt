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
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the repository against canned answers, with the profile page blocked as it is on the live site. */
class EtlabRepositoryTest {

    private val requests = mutableListOf<Pair<String, String>>()

    private fun repository(login: String) = EtlabRepository(
        OkHttpClient.Builder().addInterceptor { chain ->
            val endpoint = chain.request().url.pathSegments.last()
            requests += endpoint to Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val body = when (endpoint) {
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
    fun `attendance still loads when no semester is known`() = runBlocking {
        val etlab = repository("""{"login":true,"access_token":"t","sem_id":null}""")
        assertEquals(9, etlab.fetchAttendance("b", "p").attendance.totalPresent)
        assertTrue(bodyOf("attendancebysubject").contains("\"sem_id\":\"\""))
    }
}
