package com.stride.resolutiontracker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stride.resolutiontracker.alarm.AlarmScheduler
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.notification.NotificationHelper
import com.stride.resolutiontracker.widget.TaskWidgetProvider
import java.time.LocalDate

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            if (taskId > 0) NotificationHelper.notificationIdFor(taskId) else -1
        )
        if (taskId <= 0L) return

        when (intent.action) {
            ACTION_MARK_DONE -> {
                val db = AppDatabase.getInstance(context)
                val result = db.markTaskCompleted(taskId, LocalDate.now(), source = "notification")
                if (notificationId > 0) {
                    NotificationHelper.showCompletedConfirmation(context, notificationId, result)
                }
                TaskWidgetProvider.updateAllWidgets(context)
                context.sendBroadcast(Intent(ACTION_DATA_CHANGED).setPackage(context.packageName))
            }

            ACTION_SNOOZE -> {
                if (notificationId > 0) {
                    NotificationHelper.cancelNotification(context, notificationId)
                }
                AlarmScheduler.scheduleSnooze(context, taskId, minutes = 10)
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.stride.resolutiontracker.ACTION_MARK_DONE"
        const val ACTION_SNOOZE = "com.stride.resolutiontracker.ACTION_SNOOZE"
        const val ACTION_DATA_CHANGED = "com.stride.resolutiontracker.ACTION_DATA_CHANGED"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
