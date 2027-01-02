package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.Coursework
import io.github.shreyasskdev.tiledeck.data.etlabSource
import io.github.shreyasskdev.tiledeck.data.isRejectedLogin
import io.github.shreyasskdev.tiledeck.data.InvalidCredentialsException
import io.github.shreyasskdev.tiledeck.data.MonthAttendance
import io.github.shreyasskdev.tiledeck.data.Account
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Semester
import io.github.shreyasskdev.tiledeck.data.semesterSource
import io.github.shreyasskdev.tiledeck.data.semestersFromJson
import io.github.shreyasskdev.tiledeck.data.toJson
import io.github.shreyasskdev.tiledeck.data.upTo
import org.json.JSONArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.YearMonth

/** How long a saved page counts as fresh before opening it fetches it again. */
private const val FRESH_MS = 30 * 60_000L

@Composable
internal fun tabPadding(): PaddingValues {
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(start = PagePadding, top = 4.dp, end = PagePadding, bottom = 108.dp + navigationBar)
}

internal fun friendlyError(e: Exception): String = when (e) {
    is InvalidCredentialsException -> "Etlab rejected your username or password."
    is IOException -> "Couldn't reach Etlab. Check your connection."
    else -> e.message ?: "Something went wrong."
}

private const val REJECTED = "Etlab didn't accept your saved password. Sign in again in Settings."

internal fun ago(epochMs: Long): String {
    val minutes = (System.currentTimeMillis() - epochMs) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${minutes / 60}h ago"
        else -> "${minutes / (60 * 24)}d ago"
    }
}

/** The calendar's selected month, its saved copy and the fetch that keeps it current. */
internal class CalendarState(private val prefs: AttendancePrefs, private val scope: CoroutineScope) {
    var month: YearMonth by mutableStateOf(YearMonth.now())
        private set
    private val months = mutableStateMapOf<YearMonth, MonthAttendance>()
    private var loadingMonth by mutableStateOf<YearMonth?>(null)
    private var failure by mutableStateOf<Pair<YearMonth, String>?>(null)

    val signedIn: Boolean get() = prefs.hasCredentials()
    val data: MonthAttendance? get() = months[month]
    val loading: Boolean get() = loadingMonth == month
    val error: String? get() = failure?.takeIf { it.first == month }?.second

    fun show(target: YearMonth) {
        month = target
    }

    fun retry() {
        scope.launch { load(force = true) }
    }

    /** Forgets everything in memory, for when another account signs in. */
    fun reset() {
        months.clear()
        failure = null
    }

    suspend fun load(force: Boolean = false) {
        val target = month
        val account = prefs.getAccount() ?: return
        if (months[target] == null) {
            prefs.getCache(MonthAttendance.cacheKey(target.year, target.monthValue))
                ?.let { runCatching { MonthAttendance.fromJson(it) }.getOrNull() }
                ?.let { months[target] = it }
        }
        val saved = months[target]
        if (!force && saved != null && System.currentTimeMillis() - saved.updatedAt < FRESH_MS) return
        if (!force && prefs.getRejectedLogins() > 0) {
            failure = target to REJECTED
            return
        }

        loadingMonth = target
        failure = null
        try {
            val fetched = etlabSource(account.college)
                .fetchMonth(account.username, account.password, target.year, target.monthValue)
            if (!account.isSameStudentAs(prefs.getAccount())) return
            months[target] = fetched
            prefs.saveCache(MonthAttendance.cacheKey(target.year, target.monthValue), fetched.toJson())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isRejectedLogin) prefs.addRejectedLogin(account)
            failure = target to friendlyError(e)
        } finally {
            if (loadingMonth == target) loadingMonth = null
        }
    }
}

/** The student's semesters, and the attendance of a past one while it is being looked at. */
internal class SemesterState(private val prefs: AttendancePrefs, private val scope: CoroutineScope) {
    var semesters by mutableStateOf<List<Semester>>(emptyList())
        private set
    var currentId by mutableStateOf<String?>(null)
        private set
    /** The past semester on screen, or null for the current one. */
    var past by mutableStateOf<Semester?>(null)
        private set
    private val results = mutableStateMapOf<String, AttendanceResult>()
    private var owner: Account? = null
    private var loadingId by mutableStateOf<String?>(null)
    private var failure by mutableStateOf<Pair<String, String>?>(null)

    val shown: Semester? get() = past ?: semesters.find { it.id == currentId }
    val result: AttendanceResult? get() = past?.let { results[it.id] }
    val loading: Boolean get() = past != null && loadingId == past?.id
    val error: String? get() = failure?.takeIf { it.first == past?.id }?.second

    /** Asks Etlab for the list only when a semester turns up that isn't in the saved one. */
    suspend fun loadList() {
        val account = prefs.getAccount() ?: return
        if (!account.isSameStudentAs(owner)) reset()
        owner = account
        val current = prefs.getCurrentSemesterId() ?: return
        var list = prefs.getCache(LIST_KEY)?.let { runCatching { semestersFromJson(JSONArray(it)) }.getOrNull() }.orEmpty()
        if (list.none { it.id == current }) {
            if (prefs.getRejectedLogins() > 0) return
            list = try {
                semesterSource(account.college).fetchSemesters(account.username, account.password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return   // the picker is an extra: without it everything else still works
            }
            if (!account.isSameStudentAs(prefs.getAccount())) return
            if (list.any { it.id == current }) prefs.saveCache(LIST_KEY, list.toJson())
        }
        if (currentId != null && currentId != current) past = null
        currentId = current
        semesters = list.upTo(current)
    }

    fun choose(semester: Semester?) {
        past = semester
        failure = null
        if (semester != null) scope.launch { load(semester) }
    }

    fun retry() {
        past?.let { scope.launch { load(it, force = true) } }
    }

    /** Forgets everything in memory, for when another account signs in. */
    private fun reset() {
        past = null
        currentId = null
        semesters = emptyList()
        results.clear()
        failure = null
    }

    private suspend fun load(semester: Semester, force: Boolean = false) {
        val account = prefs.getAccount() ?: return
        val key = "semester_${semester.id}"
        if (results[semester.id] == null) {
            prefs.getCache(key)?.let { runCatching { AttendanceResult.fromJson(it) }.getOrNull() }?.let { results[semester.id] = it }
        }
        val saved = results[semester.id]
        if (!force && saved != null && System.currentTimeMillis() - saved.updatedAt < FRESH_MS) return
        if (!force && prefs.getRejectedLogins() > 0) {
            failure = semester.id to REJECTED
            return
        }

        loadingId = semester.id
        failure = null
        try {
            val fetched = semesterSource(account.college).fetchSemesterAttendance(account.username, account.password, semester.id)
            if (!account.isSameStudentAs(prefs.getAccount())) return
            results[semester.id] = fetched
            prefs.saveCache(key, fetched.toJson())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isRejectedLogin) prefs.addRejectedLogin(account)
            failure = semester.id to friendlyError(e)
        } finally {
            if (loadingId == semester.id) loadingId = null
        }
    }

    private companion object {
        const val LIST_KEY = "semesters"
    }
}

/** Assignments and marks: the saved copy and the fetch that keeps it current. */
internal class CourseworkState(private val prefs: AttendancePrefs, private val scope: CoroutineScope) {
    /** A past semester whose marks are shown, or null for the current one. */
    private var past by mutableStateOf<Semester?>(null)
    /** By semester ID, with null for the current semester. */
    private val pages = mutableStateMapOf<String?, Coursework>()
    private var loadingKeys by mutableStateOf(emptySet<String?>())
    private var failure by mutableStateOf<Pair<String?, String>?>(null)

    val signedIn: Boolean get() = prefs.hasCredentials()
    val data: Coursework? get() = pages[past?.id]
    val loading: Boolean get() = past?.id in loadingKeys
    val error: String? get() = failure?.takeIf { it.first == past?.id }?.second

    fun retry() {
        if (!loading) scope.launch { load(past, force = true) }
    }

    fun reset() {
        past = null
        pages.clear()
        failure = null
    }

    suspend fun load(semester: Semester?, force: Boolean = false) {
        past = semester
        val id = semester?.id
        val account = prefs.getAccount() ?: return
        val cacheKey = if (id == null) Coursework.CACHE_KEY else "${Coursework.CACHE_KEY}_$id"
        if (pages[id] == null) {
            prefs.getCache(cacheKey)?.let { runCatching { Coursework.fromJson(it) }.getOrNull() }?.let { pages[id] = it }
        }
        val saved = pages[id]
        if (!force && saved != null && System.currentTimeMillis() - saved.updatedAt < FRESH_MS) return
        if (!force && prefs.getRejectedLogins() > 0) {
            failure = id to REJECTED
            return
        }

        loadingKeys += id
        failure = null
        try {
            val fetched =
                if (id == null) etlabSource(account.college).fetchCoursework(account.username, account.password)
                else semesterSource(account.college).fetchSemesterMarks(account.username, account.password, id)
            if (!account.isSameStudentAs(prefs.getAccount())) return
            pages[id] = fetched
            prefs.saveCache(cacheKey, fetched.toJson())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isRejectedLogin) prefs.addRejectedLogin(account)
            failure = id to friendlyError(e)
        } finally {
            loadingKeys -= id
        }
    }
}
