package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Sample answers follow the field names in Retlab's generated Etlab models. */
class EtlabParsingTest {

    @Test
    fun monthKeepsOnlyRecordedPeriodsAndSurvivesTheCache() {
        val body = JSONObject(
            """{"attends":[
              {"date":"2026-12-01","totalperiod":6,"periods":[
                {"hour":2,"subject":"A - B","attendance":"absent","topic_cov":["Trees"]},
                {"hour":1,"subject":"A - B","attendance":"present","topic_cov":null},
                {"hour":3,"subject":null,"attendance":"present"},
                {"hour":4,"subject":"C","attendance":"not marked"}]},
              {"date":"2026-12-02","holiday":true,"periods":[]},
              {"date":"2026-12-03","periods":[]},
              {"date":"2026-12-04","periods":[{"hour":1,"subject":"A","attendance":"absent"}]}]}"""
        )
        val month = MonthAttendance.fromEtlab(body, 2026, 12, 5L)

        assertEquals(listOf(1, 2), month.day(1)!!.periods.map { it.hour })
        assertEquals(listOf("Trees"), month.day(1)!!.periods[1].topics)
        assertTrue(month.day(2)!!.holiday)
        assertNull(month.day(3))
        assertEquals(3, month.recorded)
        assertEquals(2, month.missed)
        assertEquals(1, month.fullDaysMissed)
        assertEquals(month, MonthAttendance.fromJson(month.toJson()))
    }

    @Test
    fun assignmentsAreDueUntilUploaded() {
        val list = Coursework.assignmentsFromEtlab(
            JSONObject(
                """{"assignments":[
                  {"id":"1","subject":"S","title":"Open","can_submit":true,"upload":true,"uploaded_file":"https://lbscek.etlab.app/","url":"https://x/q.pdf","details":"<p>Do &amp; submit</p>","last_date":"30/12/2026"},
                  {"id":"2","subject":"S","title":"Sent","can_submit":true,"upload":true,"uploaded_file":"https://lbscek.etlab.app/files/a.pdf","url":""},
                  {"id":"3","subject":"S","title":"Closed","can_submit":false,"url":"javascript:x"}]}"""
            )
        )
        assertEquals(listOf(true, false, false), list.map { it.due })
        assertEquals(listOf(false, true, false), list.map { it.submitted })
        assertEquals("Do & submit", list[0].details)
        assertEquals("", list[2].questionUrl)
        assertEquals(LocalDate.of(2026, 12, 30), list[0].lastDay)
    }

    @Test
    fun marksSurviveTheCache() {
        val work = Coursework(
            assignments = emptyList(),
            marks = Marks(
                sessionals = mapOf(1 to Coursework.marksFromEtlab(JSONArray("""[{"subject":"A","obtained_mark":"28.5","max_mark":"40"}]"""))),
                internals = emptyList(),
                moduleTests = Coursework.moduleTestsFromEtlab(JSONObject("""{"module_test":[{"subject":"A","mark":"12/20","name":"1"},{"subject":"B","mark":"Absent"}]}""")),
            ),
            updatedAt = 1L,
        )
        assertEquals("28.5", work.marks.sessionals.getValue(1)[0].obtained)
        assertEquals("20", work.marks.moduleTests[0].max)
        assertEquals("", work.marks.moduleTests[1].max)
        assertEquals(work, Coursework.fromJson(work.toJson()))
    }

    @Test
    fun subjectsAndDates() {
        assertEquals("PCCST501" to "COMPUTER NETWORKS", splitSubject("PCCST501 - COMPUTER NETWORKS [ Theory ]"))
        assertEquals("" to "OBJECT - ORIENTED DESIGN", splitSubject("OBJECT - ORIENTED DESIGN"))
        assertEquals(LocalDate.of(2026, 1, 5), parseEtlabDate("2026-01-05 10:00:00"))
        assertNull(parseEtlabDate("soon"))
        assertFalse(parseEtlabDate("31/12/2026") == null)
    }
}
