package io.github.shreyasskdev.tiledeck.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.TooManyLoginsException
import io.github.shreyasskdev.tiledeck.data.etlabSource
import io.github.shreyasskdev.tiledeck.data.isRejectedLogin
import io.github.shreyasskdev.tiledeck.ui.refreshAttendanceWidgets
import kotlinx.coroutines.CancellationException
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class AttendanceWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AttendancePrefs(applicationContext)
        val account = prefs.getAccount() ?: return Result.failure()
        if (prefs.updatesStopped()) return Result.failure()
        if (canSkipAtNight(LocalTime.now(), System.currentTimeMillis() - prefs.getLastUpdated())) {
            refreshAttendanceWidgets(applicationContext)   // they show how old the numbers are
            return Result.success()
        }

        return try {
            val repo = etlabSource(account.college)
            val fetchResult = repo.fetchAttendance(account.username, account.password)
            if (prefs.saveRefresh(account, fetchResult)) refreshAttendanceWidgets(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when {
                e.isRejectedLogin -> {
                    prefs.addRejectedLogin(account)
                    if (prefs.updatesStopped()) refreshAttendanceWidgets(applicationContext)   // they say so too
                    Result.failure()
                }
                e is TooManyLoginsException -> Result.failure()   // the next regular refresh is soon enough
                runAttemptCount < 2 -> Result.retry()
                else -> Result.failure()
            }
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "attendance_periodic_refresh"

        fun schedulePeriodic(context: Context, intervalMinutes: Long? = null) {
            val prefs = AttendancePrefs(context.applicationContext)
            val minutes = intervalMinutes ?: prefs.getRefreshIntervalMinutes()
            val clampedInterval = minutes.coerceAtLeast(15L) // WorkManager minimum is 15 minutes

            val request = PeriodicWorkRequestBuilder<AttendanceWorker>(clampedInterval, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                // This is planned right after a fetch, so the first run can wait. Without it everybody
                // who signs in would fetch everything twice.
                .setInitialDelay(clampedInterval, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}