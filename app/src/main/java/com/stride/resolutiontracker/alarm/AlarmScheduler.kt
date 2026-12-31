package com.stride.resolutiontracker.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.data.TaskItem
import com.stride.resolutiontracker.receiver.AlarmReceiver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object AlarmScheduler {

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"

    fun scheduleTask(context: Context, task: TaskItem) {
        cancelTask(context, task.id)
        if (!task.isActive || !task.reminderEnabled || task.repeatDaysMask == 0) return

        val nextTrigger = computeNextTriggerMillis(task) ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.stride.resolutiontracker.ALARM_${task.id}"
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_IS_SNOOZE, false)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            task.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactSafe(alarmManager, nextTrigger, pi)
    }

    fun scheduleSnooze(context: Context, taskId: Long, minutes: Int = 10) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.stride.resolutiontracker.SNOOZE_${taskId}"
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            (taskId.toInt() + 100_000),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafe(alarmManager, triggerAt, pi)
    }

    fun cancelTask(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val mainIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.stride.resolutiontracker.ALARM_${taskId}"
        }
        val mainPi = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            mainIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        mainPi?.let { alarmManager.cancel(it) }

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.stride.resolutiontracker.SNOOZE_${taskId}"
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            (taskId.toInt() + 100_000),
            snoozeIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        snoozePi?.let { alarmManager.cancel(it) }
    }

    fun rescheduleAll(context: Context) {
        val db = AppDatabase.getInstance(context)
        db.getAllTasks().forEach { task ->
            if (task.reminderEnabled) {
                scheduleTask(context, task)
            } else {
                cancelTask(context, task.id)
            }
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun scheduleExactSafe(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pi: PendingIntent
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun computeNextTriggerMillis(task: TaskItem): Long? {
        val now = LocalDateTime.now()
        val taskTime = LocalTime.of(task.reminderHour.coerceIn(0, 23), task.reminderMinute.coerceIn(0, 59))
        val startDate = runCatching { LocalDate.parse(task.startDate) }.getOrDefault(LocalDate.now())
        var candidateDate = if (startDate.isAfter(now.toLocalDate())) startDate else now.toLocalDate()

        for (i in 0..370) {
            val d = candidateDate.plusDays(i.toLong())
            if (task.isScheduledForDate(d)) {
                val dt = LocalDateTime.of(d, taskTime)
                if (dt.isAfter(now.plusSeconds(5))) {
                    return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
        }
        return null
    }
}
