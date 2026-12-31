package com.stride.resolutiontracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.YearMonth

class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                notes TEXT DEFAULT '',
                category TEXT DEFAULT 'Health',
                points INTEGER NOT NULL DEFAULT 25,
                reminder_enabled INTEGER NOT NULL DEFAULT 1,
                reminder_hour INTEGER NOT NULL DEFAULT 6,
                reminder_minute INTEGER NOT NULL DEFAULT 0,
                start_date TEXT NOT NULL,
                alarm_urgent INTEGER NOT NULL DEFAULT 0,
                repeat_mask INTEGER NOT NULL DEFAULT 127,
                is_active INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_COMPLETIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                task_id INTEGER NOT NULL,
                completed_date TEXT NOT NULL,
                points_earned INTEGER NOT NULL,
                completed_at INTEGER NOT NULL,
                source TEXT DEFAULT 'app',
                UNIQUE(task_id, completed_date)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations go here
    }

    fun seedStarterTasksIfNeeded() {
        val prefs = PrefsManager(appContext)
        if (prefs.isSeeded) return
        val existingCount = getAllTasks().size
        if (existingCount == 0) {
            val today = LocalDate.now().toString()
            val tomorrow = LocalDate.now().plusDays(1).toString()
            val jan1 = LocalDate.of(2027, 1, 1)
            val gymStart = if (LocalDate.now().isBefore(jan1)) jan1.toString() else today

            insertTask(
                TaskItem(
                    title = "Go to gym",
                    notes = "45 min workout — no excuses",
                    category = "Fitness",
                    points = 50,
                    reminderEnabled = true,
                    reminderHour = 6,
                    reminderMinute = 0,
                    startDate = gymStart,
                    alarmUrgent = true,
                    repeatDaysMask = TaskItem.ALL_DAYS
                )
            )
            insertTask(
                TaskItem(
                    title = "Drink water (500 ml)",
                    notes = "Hydrate right away — tap Done in notification",
                    category = "Health",
                    points = 15,
                    reminderEnabled = true,
                    reminderHour = 9,
                    reminderMinute = 0,
                    startDate = today,
                    alarmUrgent = false,
                    repeatDaysMask = TaskItem.ALL_DAYS
                )
            )
            insertTask(
                TaskItem(
                    title = "Read 20 pages",
                    notes = "Evening focus before bed",
                    category = "Study",
                    points = 30,
                    reminderEnabled = true,
                    reminderHour = 21,
                    reminderMinute = 0,
                    startDate = tomorrow,
                    alarmUrgent = false,
                    repeatDaysMask = TaskItem.ALL_DAYS
                )
            )
        }
        prefs.isSeeded = true
    }

    fun insertTask(task: TaskItem): Long {
        val cv = taskToValues(task)
        return writableDatabase.insert(TABLE_TASKS, null, cv)
    }

    fun updateTask(task: TaskItem): Int {
        val cv = taskToValues(task)
        return writableDatabase.update(
            TABLE_TASKS, cv, "id = ?", arrayOf(task.id.toString())
        )
    }

    fun deleteTask(taskId: Long) {
        writableDatabase.delete(TABLE_COMPLETIONS, "task_id = ?", arrayOf(taskId.toString()))
        writableDatabase.delete(TABLE_TASKS, "id = ?", arrayOf(taskId.toString()))
    }

    fun getTask(taskId: Long): TaskItem? {
        readableDatabase.rawQuery("SELECT * FROM $TABLE_TASKS WHERE id = ?", arrayOf(taskId.toString())).use { c ->
            return if (c.moveToFirst()) cursorToTask(c, false) else null
        }
    }

    fun getAllTasks(dateForStatus: LocalDate = LocalDate.now()): List<TaskItem> {
        val completedIds = getCompletedTaskIds(dateForStatus.toString())
        val list = mutableListOf<TaskItem>()
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_TASKS WHERE is_active = 1 ORDER BY reminder_hour ASC, reminder_minute ASC, id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(c.getColumnIndexOrThrow("id"))
                list.add(cursorToTask(c, completedIds.contains(id)))
            }
        }
        return list
    }

    fun getTasksForDate(date: LocalDate = LocalDate.now()): List<TaskItem> {
        return getAllTasks(date).filter { it.isScheduledForDate(date) }
    }

    fun getUpcomingTasks(date: LocalDate = LocalDate.now()): List<TaskItem> {
        return getAllTasks(date).filter { !it.isScheduledForDate(date) }
    }

    fun isTaskCompleted(taskId: Long, date: String = LocalDate.now().toString()): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_COMPLETIONS WHERE task_id = ? AND completed_date = ? LIMIT 1",
            arrayOf(taskId.toString(), date)
        ).use { c ->
            return c.moveToFirst()
        }
    }

    fun getCompletedTaskIds(date: String): Set<Long> {
        val ids = mutableSetOf<Long>()
        readableDatabase.rawQuery(
            "SELECT task_id FROM $TABLE_COMPLETIONS WHERE completed_date = ?",
            arrayOf(date)
        ).use { c ->
            while (c.moveToNext()) {
                ids.add(c.getLong(0))
            }
        }
        return ids
    }

    fun markTaskCompleted(
        taskId: Long,
        date: LocalDate = LocalDate.now(),
        source: String = "app"
    ): CompletionResult {
        val task = getTask(taskId)
        val prefs = PrefsManager(appContext)
        val ym = YearMonth.from(date)
        if (task == null) {
            return CompletionResult(
                alreadyCompleted = false,
                taskTitle = "Task",
                pointsEarned = 0,
                monthlyPoints = getMonthlyPoints(ym),
                monthlyGoal = prefs.monthlyGoal,
                streakDays = getCurrentStreak()
            )
        }
        val dateStr = date.toString()
        if (isTaskCompleted(taskId, dateStr)) {
            return CompletionResult(
                alreadyCompleted = true,
                taskTitle = task.title,
                pointsEarned = 0,
                monthlyPoints = getMonthlyPoints(ym),
                monthlyGoal = prefs.monthlyGoal,
                streakDays = getCurrentStreak()
            )
        }

        val cv = ContentValues().apply {
            put("task_id", taskId)
            put("completed_date", dateStr)
            put("points_earned", task.points)
            put("completed_at", System.currentTimeMillis())
            put("source", source)
        }
        writableDatabase.insertWithOnConflict(TABLE_COMPLETIONS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)

        return CompletionResult(
            alreadyCompleted = false,
            taskTitle = task.title,
            pointsEarned = task.points,
            monthlyPoints = getMonthlyPoints(ym),
            monthlyGoal = prefs.monthlyGoal,
            streakDays = getCurrentStreak()
        )
    }

    fun unmarkTaskCompleted(taskId: Long, date: LocalDate = LocalDate.now()) {
        writableDatabase.delete(
            TABLE_COMPLETIONS,
            "task_id = ? AND completed_date = ?",
            arrayOf(taskId.toString(), date.toString())
        )
    }

    fun getTodayPoints(date: LocalDate = LocalDate.now()): Int {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(points_earned), 0) FROM $TABLE_COMPLETIONS WHERE completed_date = ?",
            arrayOf(date.toString())
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getMonthlyPoints(yearMonth: YearMonth = YearMonth.now()): Int {
        val prefix = "${yearMonth}-%"
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(points_earned), 0) FROM $TABLE_COMPLETIONS WHERE completed_date LIKE ?",
            arrayOf(prefix)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getMonthlyCompletedCount(yearMonth: YearMonth = YearMonth.now()): Int {
        val prefix = "${yearMonth}-%"
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_COMPLETIONS WHERE completed_date LIKE ?",
            arrayOf(prefix)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getMonthlyDailySummaries(yearMonth: YearMonth = YearMonth.now()): List<DailySummary> {
        val prefix = "${yearMonth}-%"
        val list = mutableListOf<DailySummary>()
        readableDatabase.rawQuery(
            """
            SELECT completed_date, COALESCE(SUM(points_earned), 0), COUNT(*)
            FROM $TABLE_COMPLETIONS
            WHERE completed_date LIKE ?
            GROUP BY completed_date
            ORDER BY completed_date DESC
            """.trimIndent(),
            arrayOf(prefix)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(DailySummary(c.getString(0), c.getInt(1), c.getInt(2)))
            }
        }
        return list
    }

    fun getCurrentStreak(): Int {
        val dates = mutableSetOf<LocalDate>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT completed_date FROM $TABLE_COMPLETIONS ORDER BY completed_date DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                runCatching { LocalDate.parse(c.getString(0)) }.getOrNull()?.let { dates.add(it) }
            }
        }
        if (dates.isEmpty()) return 0
        val today = LocalDate.now()
        var cursor = if (dates.contains(today)) today else today.minusDays(1)
        var streak = 0
        while (dates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun taskToValues(task: TaskItem) = ContentValues().apply {
        put("title", task.title.trim())
        put("notes", task.notes.trim())
        put("category", task.category)
        put("points", task.points.coerceAtLeast(1))
        put("reminder_enabled", if (task.reminderEnabled) 1 else 0)
        put("reminder_hour", task.reminderHour.coerceIn(0, 23))
        put("reminder_minute", task.reminderMinute.coerceIn(0, 59))
        put("start_date", task.startDate)
        put("alarm_urgent", if (task.alarmUrgent) 1 else 0)
        put("repeat_mask", task.repeatDaysMask)
        put("is_active", if (task.isActive) 1 else 0)
    }

    private fun cursorToTask(c: Cursor, completed: Boolean): TaskItem = TaskItem(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        title = c.getString(c.getColumnIndexOrThrow("title")),
        notes = c.getString(c.getColumnIndexOrThrow("notes")) ?: "",
        category = c.getString(c.getColumnIndexOrThrow("category")) ?: "Health",
        points = c.getInt(c.getColumnIndexOrThrow("points")),
        reminderEnabled = c.getInt(c.getColumnIndexOrThrow("reminder_enabled")) == 1,
        reminderHour = c.getInt(c.getColumnIndexOrThrow("reminder_hour")),
        reminderMinute = c.getInt(c.getColumnIndexOrThrow("reminder_minute")),
        startDate = c.getString(c.getColumnIndexOrThrow("start_date")),
        alarmUrgent = c.getInt(c.getColumnIndexOrThrow("alarm_urgent")) == 1,
        repeatDaysMask = c.getInt(c.getColumnIndexOrThrow("repeat_mask")),
        isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) == 1,
        isCompletedOnDate = completed
    )

    companion object {
        private const val DB_NAME = "stride_2027.db"
        private const val DB_VERSION = 1
        private const val TABLE_TASKS = "tasks"
        private const val TABLE_COMPLETIONS = "completions"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppDatabase(context).also { INSTANCE = it }
            }
        }
    }
}
