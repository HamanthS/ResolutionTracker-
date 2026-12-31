package com.stride.resolutiontracker.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stride.resolutiontracker.MainActivity
import com.stride.resolutiontracker.R
import com.stride.resolutiontracker.data.CompletionResult
import com.stride.resolutiontracker.data.TaskItem
import com.stride.resolutiontracker.receiver.NotificationActionReceiver

object NotificationHelper {

    const val CHANNEL_REMINDERS = "stride_reminders"
    const val CHANNEL_ALARMS = "stride_alarms"
    const val CHANNEL_FEEDBACK = "stride_feedback"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Daily Task Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Interactive task reminders with Mark Done & Snooze buttons"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 150, 250)
            setSound(
                reminderSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmChannel = NotificationChannel(
            CHANNEL_ALARMS,
            "Urgent Resolution Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Strong alarm alerts for strict daily resolutions (e.g. Gym at 6:00 AM)"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
            setBypassDnd(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setSound(
                alarmSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val feedbackChannel = NotificationChannel(
            CHANNEL_FEEDBACK,
            "Points & Completion Updates",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quiet confirmation when you mark a task done from the notification shade"
            enableVibration(false)
            setSound(null, null)
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(feedbackChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showTaskReminder(context: Context, task: TaskItem, monthlyPoints: Int, monthlyGoal: Int) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val channelId = if (task.alarmUrgent) CHANNEL_ALARMS else CHANNEL_REMINDERS
        val notificationId = notificationIdFor(task.id)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_DONE
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val donePi = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = if (task.notes.isNotBlank()) {
            "${task.notes}  •  +${task.points} pts"
        } else {
            "${task.category}  •  +${task.points} pts  •  Goal: $monthlyPoints / $monthlyGoal"
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_check)
            .setContentTitle(task.title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "${if (task.notes.isNotBlank()) task.notes + "\n" else ""}Reward: +${task.points} pts  •  Month: $monthlyPoints / $monthlyGoal pts"
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (task.alarmUrgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppPi)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setColor(ContextCompat.getColor(context, R.color.brand_primary))
            .addAction(
                R.drawable.ic_notification_check,
                "Done (+${task.points} pts)",
                donePi
            )
            .addAction(
                R.drawable.ic_snooze,
                "Snooze 10m",
                snoozePi
            )

        if (task.alarmUrgent) {
            builder.setOngoing(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }

    fun showCompletedConfirmation(context: Context, notificationId: Int, result: CompletionResult) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java)
        val openAppPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (result.alreadyCompleted) {
            "Already completed: ${result.taskTitle}"
        } else {
            "Awesome! +${result.pointsEarned} pts earned"
        }
        val pct = ((result.monthlyPoints.toFloat() / result.monthlyGoal.coerceAtLeast(1)) * 100).toInt().coerceAtMost(100)
        val text = "${result.taskTitle} done • Month: ${result.monthlyPoints}/${result.monthlyGoal} ($pct%) • ${result.streakDays}d streak"

        val builder = NotificationCompat.Builder(context, CHANNEL_FEEDBACK)
            .setSmallIcon(R.drawable.ic_notification_check)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppPi)
            .setAutoCancel(true)
            .setOngoing(false)
            .setTimeoutAfter(6000)
            .setColor(ContextCompat.getColor(context, R.color.brand_success))

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Ignore
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    fun notificationIdFor(taskId: Long): Int = (taskId.toInt() and 0x7FFF) + 1000
}
