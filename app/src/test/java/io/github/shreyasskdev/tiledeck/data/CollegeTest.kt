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
import java.util.concurrent.CopyOnWriteArrayList

class CollegeTest {

    private fun ids(query: String) = searchColleges(query).map { it.id }

    @Test
    fun `every college has its own Etlab address`() {
        assertEquals(COLLEGES.size, COLLEGES.map { it.id }.toSet().size)
        assertTrue(COLLEGES.all { Regex("https://[a-z0-9]+\\.etlab\\.(app|in)").matches(it.baseUrl) })
        assertEquals("https://lbscek.etlab.app", LBSCEK.baseUrl)
    }

    @Test
    fun `colleges are found by short name, initials, place and old place name`() {
        assertEquals("cet", ids("CET").first())
        assertEquals("nssce", ids(" nssce ").first())
        assertEquals(listOf("gectcr"), ids("gec thrissur"))
        assertEquals(listOf("gecb"), ids("Barton hill"))
        assertEquals(listOf("sjcetpalai"), ids("st joseph's"))
        assertEquals(listOf("lbscek"), ids("lbs kasa"))
        assertTrue("sctce" in ids("trivandrum") && "cet" in ids("thiruvananthapuram"))
        assertEquals(COLLEGES, searchColleges("  "))
        assertTrue(ids("hogwarts").isEmpty())
    }

    @Test
    fun `the same username at another college is another student`() {
        val cet = findCollege("cet")!!
        assertTrue(Account(cet, "a", "old").isSameStudentAs(Account(cet, "a", "new")))
        assertFalse(Account(cet, "a", "p").isSameStudentAs(Account(LBSCEK, "a", "p")))
        assertFalse(Account(cet, "a", "p").isSameStudentAs(null))
    }

    @Test
    fun `each college is asked at its own address with its own login`() = runBlocking {
        val asked = CopyOnWriteArrayList<Triple<String, String, String>>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            asked += Triple(
                request.url.host,
                request.url.pathSegments.last(),
                Buffer().also { request.body?.writeTo(it) }.readUtf8() + request.header("Authorization").orEmpty(),
            )
            val answer = when (request.url.pathSegments.last()) {
                "login" -> """{"login":true,"access_token":"${request.url.host}","token":"new-${request.header("X-Institute-ID")}","sem_id":1}"""
                "timetablenew" -> """{"timetable":[]}"""
                "attendancebyday" -> """{"days":[]}"""
                else -> """{"login":true,"attends":[]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("")
                .body(answer.toResponseBody("application/json".toMediaType())).build()
        }.build()

        val cet = findCollege("cet")!!
        val mace = findCollege("mace")!!
        // The same username and password on purpose: one college's login must not be reused for the other.
        for (college in listOf(cet, mace)) EtlabRepository(college, client).fetchMonth("same", "p", 2026, 12)
        assertEquals(
            listOf("cet.etlab.in" to "login", "cet.etlab.in" to "attendancebydayperiod", "mace.etlab.in" to "login", "mace.etlab.in" to "attendancebydayperiod"),
            asked.map { it.first to it.second },
        )
        assertTrue(asked.last().third.endsWith("Bearer mace.etlab.in"))

        asked.clear()
        for (college in listOf(cet, mace)) StudentsApi(college, client).fetchMonth("same", "p", 2026, 12)
        val logins = asked.filter { it.second == "login" }.map { it.third }
        assertEquals(2, logins.size)
        assertTrue(logins[0].contains("\"institute_id\":\"cet\"") && logins[1].contains("\"institute_id\":\"mace\""))
        assertTrue(asked.last().third.endsWith("Bearer new-mace"))
    }
}
