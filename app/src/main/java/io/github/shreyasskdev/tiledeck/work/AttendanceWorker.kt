package io.github.shreyasskdev.tiledeck.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.etlabSource
import io.github.shreyasskdev.tiledeck.data.isRejectedLogin
import io.github.shreyasskdev.tiledeck.ui.refreshAttendanceWidgets
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class AttendanceWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AttendancePrefs(applicationContext)
        val username = prefs.getUsername() ?: return Result.failure()
        val password = prefs.getPassword() ?: return Result.failure()
        // The password was probably changed. More wrong tries could lock the student out of Etlab,
        // so wait until they sign in again.
        if (prefs.getRejectedLogins() >= MAX_REJECTED_LOGINS) return Result.failure()

        return try {
            val repo = etlabSource()
            val fetchResult = repo.fetchAttendance(username, password)
            if (prefs.saveRefresh(username, fetchResult)) refreshAttendanceWidgets(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when {
                e.isRejectedLogin -> {
                    prefs.addRejectedLogin()
                    Result.failure()
                }
                runAttemptCount < 2 -> Result.retry()
                else -> Result.failure()
            }
        }
    }

    companion object {
        private const val MAX_REJECTED_LOGINS = 3
        private const val PERIODIC_WORK_NAME = "attendance_periodic_refresh"

        fun schedulePeriodic(context: Context, intervalMinutes: Long? = null) {
            val prefs = AttendancePrefs(context.applicationContext)
            val minutes = intervalMinutes ?: prefs.getRefreshIntervalMinutes()
            val clampedInterval = minutes.coerceAtLeast(15L) // WorkManager minimum is 15 minutes

            val request = PeriodicWorkRequestBuilder<AttendanceWorker>(clampedInterval, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}