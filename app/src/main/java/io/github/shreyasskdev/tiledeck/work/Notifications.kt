package io.github.shreyasskdev.tiledeck.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.data.Notice
import io.github.shreyasskdev.tiledeck.data.NoticeKind
import io.github.shreyasskdev.tiledeck.ui.MainActivity
import java.time.LocalTime

/** Each kind has its own channel, so it can also be silenced in Android's settings. */
private val NoticeKind.channelName: String
    get() = when (this) {
        NoticeKind.Absence -> "New absences"
        NoticeKind.LowAttendance -> "Low attendance"
        NoticeKind.Assignment -> "Assignments due"
    }

/** False when the student, or Android on their behalf, doesn't let the app notify. */
fun canNotify(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

@SuppressLint("MissingPermission")   // canNotify() asks
internal fun notify(context: Context, notices: List<Notice>) {
    if (notices.isEmpty() || !canNotify(context)) return
    val manager = NotificationManagerCompat.from(context)
    NoticeKind.entries.forEach { kind ->
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(kind.name, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(kind.channelName).build()
        )
    }
    val open = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    notices.forEach { notice ->
        manager.notify(
            notice.id, 0,
            NotificationCompat.Builder(context, notice.kind.name)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(notice.title)
                .setContentText(notice.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notice.body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setSilent(isNight(LocalTime.now()))
                .build(),
        )
    }
}

/** Takes every notification away, for when another student signs in. */
internal fun clearNotifications(context: Context) = NotificationManagerCompat.from(context).cancelAll()
