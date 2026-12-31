package com.stride.resolutiontracker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stride.resolutiontracker.alarm.AlarmScheduler
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.data.PrefsManager
import com.stride.resolutiontracker.notification.NotificationHelper
import com.stride.resolutiontracker.widget.TaskWidgetProvider
import java.time.LocalDate
import java.time.YearMonth

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        if (taskId <= 0L) return

        val db = AppDatabase.getInstance(context)
        val task = db.getTask(taskId) ?: return
        val today = LocalDate.now()

        // Always reschedule next regular occurrence
        if (!isSnooze && task.reminderEnabled) {
            AlarmScheduler.scheduleTask(context, task)
        }

        // Do not notify if already completed today
        if (db.isTaskCompleted(taskId, today.toString())) return

        // For regular alarm, verify it's scheduled for today
        if (!isSnooze && !task.isScheduledForDate(today)) return

        val monthlyPoints = db.getMonthlyPoints(YearMonth.from(today))
        val monthlyGoal = PrefsManager(context).monthlyGoal
        NotificationHelper.showTaskReminder(context, task, monthlyPoints, monthlyGoal)
        TaskWidgetProvider.updateAllWidgets(context)
    }
}
