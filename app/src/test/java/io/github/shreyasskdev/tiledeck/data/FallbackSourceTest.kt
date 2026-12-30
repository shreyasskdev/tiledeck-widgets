package io.github.shreyasskdev.tiledeck.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class FallbackSourceTest {

    private class Fake(private val failure: Exception? = null) : EtlabSource {
        var calls = 0
        val month = MonthAttendance(2026, 12, emptyList(), 0L)

        override suspend fun fetchMonth(username: String, password: String, year: Int, month: Int): MonthAttendance {
            calls++
            failure?.let { throw it }
            return this.month
        }

        override suspend fun fetchAttendance(username: String, password: String) = error("unused")
        override suspend fun fetchCoursework(username: String, password: String) = error("unused")
    }

    private fun fetch(primary: Fake, backup: Fake) =
        runBlocking { FallbackSource(primary, backup).fetchMonth("a", "p", 2026, 12) }

    @Test
    fun `the backup is left alone while the first works`() {
        val primary = Fake()
        val backup = Fake()
        assertSame(primary.month, fetch(primary, backup))
        assertEquals(0, backup.calls)
    }

    @Test
    fun `the backup answers when the first is blocked or unreachable`() {
        listOf(ParsingException("HTTP 403"), IOException("timeout"), TooManyLoginsException()).forEach { failure ->
            val backup = Fake()
            assertSame(backup.month, fetch(Fake(failure), backup))
        }
    }

    @Test
    fun `a rejected login is never tried twice`() {
        listOf(InvalidCredentialsException(), LoginRejectedException("Wrong password")).forEach { failure ->
            val backup = Fake()
            assertSame(failure, assertThrows(Exception::class.java) { fetch(Fake(failure), backup) })
            assertEquals(0, backup.calls)
        }
    }

    @Test
    fun `when both are down the first problem is reported`() {
        val first = ParsingException("first")
        assertSame(first, assertThrows(Exception::class.java) { fetch(Fake(first), Fake(IOException("second"))) })
    }
}
