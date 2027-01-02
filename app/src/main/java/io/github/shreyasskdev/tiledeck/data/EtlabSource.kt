package io.github.shreyasskdev.tiledeck.data

import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Somewhere attendance, the calendar and coursework can be fetched from. */
interface EtlabSource {
    suspend fun fetchAttendance(username: String, password: String): EtlabRepository.FetchResult
    suspend fun fetchMonth(username: String, password: String, year: Int, month: Int): MonthAttendance
    suspend fun fetchCoursework(username: String, password: String): Coursework
}

/** Shared, so that open connections to Etlab are reused between refreshes. */
private val etlabClient by lazy {
    // Etlab can be slow when a whole college opens it at once.
    OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
}

/** The classic API of the [college]'s Etlab, with the newer one as a backup. */
fun etlabSource(college: College): EtlabSource =
    FallbackSource(EtlabRepository(college, etlabClient), StudentsApi(college, etlabClient))

/** For looking at any semester. Only the classic API can do that, so this has no backup. */
fun semesterSource(college: College): EtlabRepository = EtlabRepository(college, etlabClient)

/**
 * Asks [primary] first and [backup] only when [primary] is unreachable or answers with something
 * unusable. A rejected login ends it: trying the same password twice would double the failed logins
 * on the student's account.
 */
class FallbackSource(private val primary: EtlabSource, private val backup: EtlabSource) : EtlabSource {

    override suspend fun fetchAttendance(username: String, password: String) =
        firstWorking { it.fetchAttendance(username, password) }

    override suspend fun fetchMonth(username: String, password: String, year: Int, month: Int) =
        firstWorking { it.fetchMonth(username, password, year, month) }

    override suspend fun fetchCoursework(username: String, password: String) =
        firstWorking { it.fetchCoursework(username, password) }

    private suspend fun <T> firstWorking(fetch: suspend (EtlabSource) -> T): T =
        try {
            fetch(primary)
        } catch (first: Exception) {
            if (!first.isOutage()) throw first
            try {
                fetch(backup)
            } catch (second: Exception) {
                // The backup did answer if it rejected the login. Otherwise the first failure says more.
                throw if (second.isOutage()) first else second
            }
        }

    private fun Exception.isOutage() =
        this is IOException || this is ParsingException || this is SessionExpiredException || this is TooManyLoginsException
}
