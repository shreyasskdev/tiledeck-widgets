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
import io.github.shreyasskdev.tiledeck.data.EtlabRepository
import io.github.shreyasskdev.tiledeck.data.InvalidCredentialsException
import io.github.shreyasskdev.tiledeck.data.MonthAttendance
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
    return PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 108.dp + navigationBar)
}

private fun friendlyError(e: Exception): String = when (e) {
    is InvalidCredentialsException -> "Etlab rejected your username or password."
    is IOException -> "Couldn't reach Etlab. Check your connection."
    else -> e.message ?: "Something went wrong."
}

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
        val username = prefs.getUsername() ?: return
        val password = prefs.getPassword() ?: return
        if (months[target] == null) {
            prefs.getCache(MonthAttendance.cacheKey(target.year, target.monthValue))
                ?.let { runCatching { MonthAttendance.fromJson(it) }.getOrNull() }
                ?.let { months[target] = it }
        }
        val saved = months[target]
        if (!force && saved != null && System.currentTimeMillis() - saved.updatedAt < FRESH_MS) return

        loadingMonth = target
        failure = null
        try {
            val fetched = EtlabRepository().fetchMonth(username, password, target.year, target.monthValue)
            if (prefs.getUsername() != username) return
            months[target] = fetched
            prefs.saveCache(MonthAttendance.cacheKey(target.year, target.monthValue), fetched.toJson())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = target to friendlyError(e)
        } finally {
            if (loadingMonth == target) loadingMonth = null
        }
    }
}

/** Assignments and marks: the saved copy and the fetch that keeps it current. */
internal class CourseworkState(private val prefs: AttendancePrefs, private val scope: CoroutineScope) {
    var data by mutableStateOf<Coursework?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val signedIn: Boolean get() = prefs.hasCredentials()

    fun retry() {
        if (!loading) scope.launch { load(force = true) }
    }

    fun reset() {
        data = null
        error = null
    }

    suspend fun load(force: Boolean = false) {
        val username = prefs.getUsername() ?: return
        val password = prefs.getPassword() ?: return
        if (data == null) {
            data = prefs.getCache(Coursework.CACHE_KEY)?.let { runCatching { Coursework.fromJson(it) }.getOrNull() }
        }
        val saved = data
        if (!force && saved != null && System.currentTimeMillis() - saved.updatedAt < FRESH_MS) return

        loading = true
        error = null
        try {
            val fetched = EtlabRepository().fetchCoursework(username, password)
            if (prefs.getUsername() != username) return
            data = fetched
            prefs.saveCache(Coursework.CACHE_KEY, fetched.toJson())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loading = false
        }
    }
}
