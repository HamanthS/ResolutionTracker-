package com.stride.resolutiontracker.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

data class TaskItem(
    val id: Long = 0,
    val title: String,
    val notes: String = "",
    val category: String = "Health",
    val points: Int = 25,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 6,
    val reminderMinute: Int = 0,
    val startDate: String = LocalDate.now().toString(),
    val alarmUrgent: Boolean = false,
    val repeatDaysMask: Int = ALL_DAYS,
    val isActive: Boolean = true,
    val isCompletedOnDate: Boolean = false
) {
    fun isScheduledForDate(date: LocalDate): Boolean {
        if (!isActive) return false
        val start = runCatching { LocalDate.parse(startDate) }.getOrNull()
        if (start != null && date.isBefore(start)) return false
        val bit = dayOfWeekToBit(date.dayOfWeek)
        return (repeatDaysMask and bit) != 0
    }

    fun formattedTime(): String {
        val amPm = if (reminderHour < 12) "AM" else "PM"
        val hour12 = when {
            reminderHour == 0 -> 12
            reminderHour > 12 -> reminderHour - 12
            else -> reminderHour
        }
        return String.format(Locale.getDefault(), "%d:%02d %s", hour12, reminderMinute, amPm)
    }

    fun repeatSummary(): String {
        if (repeatDaysMask == ALL_DAYS) return "Every day"
        if (repeatDaysMask == WEEKDAYS) return "Weekdays"
        if (repeatDaysMask == WEEKENDS) return "Weekends"
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val selected = mutableListOf<String>()
        for (i in 0..6) {
            if ((repeatDaysMask and (1 shl i)) != 0) selected.add(names[i])
        }
        return if (selected.isEmpty()) "No days" else selected.joinToString(", ")
    }

    companion object {
        const val ALL_DAYS = 127 // 0b1111111
        const val WEEKDAYS = 31  // Mon-Fri
        const val WEEKENDS = 96  // Sat-Sun

        fun dayOfWeekToBit(day: DayOfWeek): Int = when (day) {
            DayOfWeek.MONDAY -> 1
            DayOfWeek.TUESDAY -> 2
            DayOfWeek.WEDNESDAY -> 4
            DayOfWeek.THURSDAY -> 8
            DayOfWeek.FRIDAY -> 16
            DayOfWeek.SATURDAY -> 32
            DayOfWeek.SUNDAY -> 64
        }

        val CATEGORIES = listOf("Fitness", "Health", "Study", "Work", "Mind", "Habit")
    }
}

data class DailySummary(
    val date: String,
    val totalPoints: Int,
    val completedCount: Int
)

data class CompletionResult(
    val alreadyCompleted: Boolean,
    val taskTitle: String,
    val pointsEarned: Int,
    val monthlyPoints: Int,
    val monthlyGoal: Int,
    val streakDays: Int
)
