package io.github.shreyasskdev.tiledeck.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.Coursework
import io.github.shreyasskdev.tiledeck.data.assignmentNotice
import io.github.shreyasskdev.tiledeck.data.assignmentsToRemind
import io.github.shreyasskdev.tiledeck.data.etlabSource
import io.github.shreyasskdev.tiledeck.data.isRejectedLogin
import io.github.shreyasskdev.tiledeck.data.nextReminder
import io.github.shreyasskdev.tiledeck.data.reminderKey
import io.github.shreyasskdev.tiledeck.widget.readableName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

private const val TAG = "AssignmentReminders"
private const val WORK_NAME = "assignment_reminder"
private const val REMINDED_KEY = "reminded_assignments"

/** New assignments are rare, so Etlab isn't asked for them on every refresh. */
private const val FRESH_MS = 3 * 60 * 60_000L

/** The app and a background job can get here at the same moment. */
private val lock = Mutex()

/** Gets the assignments again if they are old, then reminds of what is due and plans the next reminder. */
suspend fun updateAssignmentReminders(context: Context) = lock.withLock {
    val appContext = context.applicationContext
    val prefs = AttendancePrefs(appContext)
    if (prefs.getNoticePrefs().assignments) fetchIfOld(prefs)
    remind(appContext, prefs)
}

private suspend fun fetchIfOld(prefs: AttendancePrefs) {
    val account = prefs.getAccount() ?: return
    if (prefs.getRejectedLogins() > 0) return
    val saved = prefs.getCoursework()
    if (saved != null && System.currentTimeMillis() - saved.updatedAt in 0 until FRESH_MS) return
    try {
        val fetched = etlabSource(account.college).fetchCoursework(account.username, account.password)
        if (account.isSameStudentAs(prefs.getAccount())) prefs.saveCache(Coursework.CACHE_KEY, fetched.toJson())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The saved list is still good for reminders.
        Log.w(TAG, "Couldn't get the assignments", e)
        if (e.isRejectedLogin) prefs.addRejectedLogin(account)
    }
}

private fun remind(context: Context, prefs: AttendancePrefs) {
    val work = WorkManager.getInstance(context)
    val assignments = prefs.getCoursework()?.assignments.orEmpty()
    if (!prefs.getNoticePrefs().assignments || prefs.getAccount() == null) {
        work.cancelUniqueWork(WORK_NAME)
        return
    }

    val now = LocalDateTime.now()
    val reminded = prefs.getCache(REMINDED_KEY)?.lines()?.toSet().orEmpty()
    val due = assignmentsToRemind(assignments, now, reminded)
    // While notifications are blocked nothing is shown, so it doesn't count as reminded either.
    if (due.isNotEmpty() && canNotify(context)) {
        notify(context, due.map { assignmentNotice(it, now.toLocalDate(), ::readableName) })
        val known = assignments.map { it.reminderKey }.toSet()
        prefs.saveCache(REMINDED_KEY, (reminded.intersect(known) + due.map { it.reminderKey }).joinToString("\n"))
    }

    // Last, because from inside AssignmentReminderWorker this replaces, and so cancels, the running job.
    val next = nextReminder(assignments, now)
    if (next == null) {
        work.cancelUniqueWork(WORK_NAME)
    } else {
        // A minute late rather than a second early, which would find nothing to remind of yet.
        val delay = Duration.between(now, next).toMillis() + 60_000L
        work.enqueueUniqueWork(
            WORK_NAME, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AssignmentReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
        )
    }
}

/**
 * Runs at 6 pm on the day before something is due. It works from the saved list: asking Etlab here
 * would send every student's phone to the college's server in the same minute.
 */
class AssignmentReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        lock.withLock { remind(applicationContext, AttendancePrefs(applicationContext)) }
        return Result.success()
    }
}
