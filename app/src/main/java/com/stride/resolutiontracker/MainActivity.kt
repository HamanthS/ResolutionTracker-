package com.stride.resolutiontracker

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.stride.resolutiontracker.alarm.AlarmScheduler
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.data.PrefsManager
import com.stride.resolutiontracker.data.TaskItem
import com.stride.resolutiontracker.databinding.ActivityMainBinding
import com.stride.resolutiontracker.databinding.DialogAddEditTaskBinding
import com.stride.resolutiontracker.databinding.DialogGoalTargetBinding
import com.stride.resolutiontracker.notification.NotificationHelper
import com.stride.resolutiontracker.receiver.NotificationActionReceiver
import com.stride.resolutiontracker.ui.HistoryAdapter
import com.stride.resolutiontracker.ui.TaskAdapter
import com.stride.resolutiontracker.widget.TaskWidgetProvider
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var db: AppDatabase
    private lateinit var prefs: PrefsManager

    private lateinit var todayAdapter: TaskAdapter
    private lateinit var upcomingAdapter: TaskAdapter
    private lateinit var historyAdapter: HistoryAdapter

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "Notifications enabled! You're all set.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Enable notifications so daily reminders can pop up.", Toast.LENGTH_LONG).show()
        }
        refreshSettingsStatus()
    }

    private val dataChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshAll()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsManager(this)
        AppCompatDelegate.setDefaultNightMode(prefs.themeMode)
        super.onCreate(savedInstanceState)

        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.rootContainer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, 0)
            b.bottomNav.setPadding(0, 0, 0, bars.bottom)
            insets
        }

        db = AppDatabase.getInstance(this)
        db.seedStarterTasksIfNeeded()
        NotificationHelper.createChannels(this)
        AlarmScheduler.rescheduleAll(this)

        setupRecyclerViews()
        setupNavigation()
        setupButtons()

        requestNotificationPermissionIfNeeded()

        if (intent?.getBooleanExtra(EXTRA_OPEN_ADD_DIALOG, false) == true) {
            showTaskDialog(null)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_ADD_DIALOG, false)) {
            showTaskDialog(null)
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(NotificationActionReceiver.ACTION_DATA_CHANGED)
        ContextCompat.registerReceiver(
            this,
            dataChangedReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshAll()
    }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(dataChangedReceiver) }
    }

    private fun setupRecyclerViews() {
        todayAdapter = TaskAdapter(
            onToggleComplete = { toggleTask(it) },
            onEdit = { showTaskDialog(it) },
            onTestNotify = { sendTaskNotificationNow(it) }
        )
        upcomingAdapter = TaskAdapter(
            onToggleComplete = { toggleTask(it) },
            onEdit = { showTaskDialog(it) },
            onTestNotify = { sendTaskNotificationNow(it) }
        )
        historyAdapter = HistoryAdapter()

        b.rvTodayTasks.layoutManager = LinearLayoutManager(this)
        b.rvTodayTasks.adapter = todayAdapter

        b.rvUpcomingTasks.layoutManager = LinearLayoutManager(this)
        b.rvUpcomingTasks.adapter = upcomingAdapter

        b.rvHistory.layoutManager = LinearLayoutManager(this)
        b.rvHistory.adapter = historyAdapter
    }

    private fun setupNavigation() {
        b.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_today -> {
                    b.viewToday.visibility = View.VISIBLE
                    b.viewProgress.visibility = View.GONE
                    b.viewSettings.visibility = View.GONE
                    b.fabAddTask.show()
                    true
                }
                R.id.nav_progress -> {
                    b.viewToday.visibility = View.GONE
                    b.viewProgress.visibility = View.VISIBLE
                    b.viewSettings.visibility = View.GONE
                    b.fabAddTask.hide()
                    refreshProgressView()
                    true
                }
                R.id.nav_settings -> {
                    b.viewToday.visibility = View.GONE
                    b.viewProgress.visibility = View.GONE
                    b.viewSettings.visibility = View.VISIBLE
                    b.fabAddTask.hide()
                    refreshSettingsStatus()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupButtons() {
        b.fabAddTask.setOnClickListener { showTaskDialog(null) }
        b.btnEditGoal.setOnClickListener { showEditGoalDialog() }
        b.cardHeroGoal.setOnClickListener { showEditGoalDialog() }

        // Theme chips (Light / Dark / Auto)
        when (prefs.themeMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> b.chipThemeLight.isChecked = true
            AppCompatDelegate.MODE_NIGHT_YES -> b.chipThemeDark.isChecked = true
            else -> b.chipThemeSystem.isChecked = true
        }
        b.chipGroupTheme.setOnCheckedStateChangeListener { _, checkedIds ->
            val mode = when (checkedIds.firstOrNull()) {
                R.id.chip_theme_light -> AppCompatDelegate.MODE_NIGHT_NO
                R.id.chip_theme_dark -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            if (prefs.themeMode != mode) {
                prefs.themeMode = mode
                AppCompatDelegate.setDefaultNightMode(mode)
            }
        }

        b.btnAllowNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(this)
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
                startActivity(intent)
            }
        }

        b.btnExactAlarm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Exact alarms are automatically enabled on your Android version.", Toast.LENGTH_SHORT).show()
            }
        }

        b.btnBatterySettings.setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        b.btnPinWidget.setOnClickListener {
            val manager = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, TaskWidgetProvider::class.java)
            if (manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(provider, null, null)
            } else {
                Toast.makeText(
                    this,
                    "Long-press your home screen → Widgets → Stride 2027.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        b.btnTestNotification.setOnClickListener {
            val task = db.getAllTasks().firstOrNull() ?: TaskItem(
                id = 9999,
                title = "Drink water (test)",
                notes = "Tap Done right in this notification shade!",
                category = "Health",
                points = 15
            )
            sendTaskNotificationNow(task)
        }
    }

    private fun refreshAll() {
        val today = LocalDate.now()
        val ym = YearMonth.from(today)
        val monthName = today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        b.tvHeaderDate.text = today.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
        b.tvHeroMonthLabel.text = "$monthName Goal"

        val monthlyPts = db.getMonthlyPoints(ym)
        val goalPts = prefs.monthlyGoal
        val todayPts = db.getTodayPoints(today)
        val streak = db.getCurrentStreak()
        val pct = ((monthlyPts.toFloat() / goalPts.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)

        b.tvHeroPoints.text = "$monthlyPts"
        b.tvHeroGoalTotal.text = "/ $goalPts pts"
        b.progressMonthly.progress = pct
        b.tvHeroPercent.text = "$pct%"
        b.tvTodayPtsBadge.text = "+$todayPts today"
        b.tvStreakBadge.text = "🔥 $streak day${if (streak == 1) "" else "s"}"

        val todayTasks = db.getTasksForDate(today)
        val upcomingTasks = db.getUpcomingTasks(today)

        todayAdapter.submit(todayTasks)
        upcomingAdapter.submit(upcomingTasks)

        b.tvTodayEmpty.visibility = if (todayTasks.isEmpty()) View.VISIBLE else View.GONE
        b.tvUpcomingHeader.visibility = if (upcomingTasks.isNotEmpty()) View.VISIBLE else View.GONE
        b.rvUpcomingTasks.visibility = if (upcomingTasks.isNotEmpty()) View.VISIBLE else View.GONE

        val doneCount = todayTasks.count { it.isCompletedOnDate }
        b.tvTodayCount.text = "$doneCount / ${todayTasks.size} done"

        refreshProgressView()
        refreshSettingsStatus()
        TaskWidgetProvider.updateAllWidgets(this)
    }

    private fun refreshProgressView() {
        val today = LocalDate.now()
        val ym = YearMonth.from(today)
        val monthlyPts = db.getMonthlyPoints(ym)
        val goalPts = prefs.monthlyGoal
        val remaining = (goalPts - monthlyPts).coerceAtLeast(0)
        val pct = ((monthlyPts.toFloat() / goalPts.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
        val completedCount = db.getMonthlyCompletedCount(ym)
        val streak = db.getCurrentStreak()

        b.tvProgressMonth.text = today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        b.tvProgressScore.text = "$monthlyPts / $goalPts pts ($pct%)"
        b.progressStatsBar.progress = pct
        b.tvProgressMotivation.text = when {
            monthlyPts >= goalPts -> "Goal crushed! Amazing discipline this month!"
            pct >= 75 -> "Almost there — just $remaining pts to hit your goal!"
            pct >= 40 -> "Strong momentum! $remaining pts remaining this month."
            else -> "Every check-in counts — $remaining pts to reach your goal."
        }
        b.tvStatCompleted.text = "$completedCount"
        b.tvStatStreak.text = "${streak}d"
        b.tvStatRemaining.text = "$remaining"

        val summaries = db.getMonthlyDailySummaries(ym)
        historyAdapter.submit(summaries)
        b.tvHistoryEmpty.visibility = if (summaries.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun refreshSettingsStatus() {
        val notifOk = NotificationHelper.hasNotificationPermission(this)
        b.tvNotifStatus.text = if (notifOk) "Enabled" else "Action needed — tap Allow"
        b.tvNotifStatus.setTextColor(
            ContextCompat.getColor(this, if (notifOk) R.color.brand_success else R.color.brand_warning)
        )

        val alarmOk = AlarmScheduler.canScheduleExactAlarms(this)
        b.tvAlarmStatus.text = if (alarmOk) "Exact alarms active" else "Tap to enable exact timing"
        b.tvAlarmStatus.setTextColor(
            ContextCompat.getColor(this, if (alarmOk) R.color.brand_success else R.color.brand_warning)
        )
    }

    private fun toggleTask(task: TaskItem) {
        val today = LocalDate.now()
        if (task.isCompletedOnDate) {
            db.unmarkTaskCompleted(task.id, today)
            Toast.makeText(this, "Unmarked: ${task.title}", Toast.LENGTH_SHORT).show()
        } else {
            val result = db.markTaskCompleted(task.id, today, source = "app")
            NotificationHelper.cancelNotification(this, NotificationHelper.notificationIdFor(task.id))
            Toast.makeText(
                this,
                "+${result.pointsEarned} pts! Total: ${result.monthlyPoints}/${result.monthlyGoal}",
                Toast.LENGTH_SHORT
            ).show()
        }
        refreshAll()
    }

    private fun sendTaskNotificationNow(task: TaskItem) {
        if (!NotificationHelper.hasNotificationPermission(this)) {
            requestNotificationPermissionIfNeeded()
            Toast.makeText(this, "Allow notifications first to test interactive Done button.", Toast.LENGTH_LONG).show()
            return
        }
        val ym = YearMonth.now()
        NotificationHelper.showTaskReminder(
            this,
            task,
            db.getMonthlyPoints(ym),
            prefs.monthlyGoal
        )
        Toast.makeText(
            this,
            "Pull down your notification shade and tap Done (+${task.points} pts)!",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showEditGoalDialog() {
        val dialogBinding = DialogGoalTargetBinding.inflate(LayoutInflater.from(this))
        dialogBinding.etGoalTarget.setText(prefs.monthlyGoal.toString())

        MaterialAlertDialogBuilder(this)
            .setTitle("Monthly Point Goal")
            .setView(dialogBinding.root)
            .setPositiveButton("Save Goal") { _, _ ->
                val target = dialogBinding.etGoalTarget.text.toString().toIntOrNull()
                if (target != null && target >= 50) {
                    prefs.monthlyGoal = target
                    refreshAll()
                    Toast.makeText(this, "Monthly goal updated to $target pts!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Please enter at least 50 points.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTaskDialog(existing: TaskItem?) {
        val dialog = BottomSheetDialog(this)
        val dbind = DialogAddEditTaskBinding.inflate(LayoutInflater.from(this))
        dialog.setContentView(dbind.root)

        var selectedHour = existing?.reminderHour ?: 6
        var selectedMinute = existing?.reminderMinute ?: 0
        var selectedDate = runCatching { LocalDate.parse(existing?.startDate) }.getOrDefault(LocalDate.now())
        var selectedCategory = existing?.category ?: "Fitness"
        var selectedMask = existing?.repeatDaysMask ?: TaskItem.ALL_DAYS

        dbind.tvSheetTitle.text = if (existing == null) "New Resolution / Task" else "Edit Task"
        dbind.etTitle.setText(existing?.title ?: "")
        dbind.etNotes.setText(existing?.notes ?: "")
        dbind.etPoints.setText((existing?.points ?: 25).toString())
        dbind.switchReminder.isChecked = existing?.reminderEnabled ?: true
        dbind.switchUrgentAlarm.isChecked = existing?.alarmUrgent ?: false

        // Populate category chips
        TaskItem.CATEGORIES.forEach { cat ->
            val chip = Chip(this).apply {
                text = cat
                isCheckable = true
                isChecked = (cat == selectedCategory)
                setOnClickListener { selectedCategory = cat }
            }
            dbind.chipGroupCategory.addView(chip)
        }

        // Quick point presets
        dbind.chipPts10.setOnClickListener { dbind.etPoints.setText("10") }
        dbind.chipPts25.setOnClickListener { dbind.etPoints.setText("25") }
        dbind.chipPts50.setOnClickListener { dbind.etPoints.setText("50") }
        dbind.chipPts100.setOnClickListener { dbind.etPoints.setText("100") }

        fun updateDateLabel() {
            dbind.btnPickDate.text = "Start: ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}"
        }

        fun updateTimeLabel() {
            val amPm = if (selectedHour < 12) "AM" else "PM"
            val h12 = when {
                selectedHour == 0 -> 12
                selectedHour > 12 -> selectedHour - 12
                else -> selectedHour
            }
            dbind.btnPickTime.text = String.format(Locale.getDefault(), "Time: %d:%02d %s", h12, selectedMinute, amPm)
        }

        updateDateLabel()
        updateTimeLabel()

        dbind.btnPickDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    selectedDate = LocalDate.of(y, m + 1, d)
                    updateDateLabel()
                },
                selectedDate.year,
                selectedDate.monthValue - 1,
                selectedDate.dayOfMonth
            ).show()
        }

        dbind.btnPickTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, h, min ->
                    selectedHour = h
                    selectedMinute = min
                    updateTimeLabel()
                },
                selectedHour,
                selectedMinute,
                false
            ).show()
        }

        // Day-of-week chips
        val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
        val dayChips = mutableListOf<Chip>()
        dayLabels.forEachIndexed { idx, label ->
            val bit = 1 shl idx
            val chip = Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = (selectedMask and bit) != 0
                setOnCheckedChangeListener { _, isChecked ->
                    selectedMask = if (isChecked) selectedMask or bit else selectedMask and bit.inv()
                }
            }
            dayChips.add(chip)
            dbind.chipGroupDays.addView(chip)
        }

        if (existing != null) {
            dbind.btnDeleteTask.visibility = View.VISIBLE
            dbind.btnDeleteTask.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Delete Task")
                    .setMessage("Remove \"${existing.title}\" and its scheduled reminder?")
                    .setPositiveButton("Delete") { _, _ ->
                        AlarmScheduler.cancelTask(this, existing.id)
                        db.deleteTask(existing.id)
                        refreshAll()
                        dialog.dismiss()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        } else {
            dbind.btnDeleteTask.visibility = View.GONE
        }

        dbind.btnSaveTask.setOnClickListener {
            val title = dbind.etTitle.text.toString().trim()
            if (title.isEmpty()) {
                dbind.etTitle.error = "Enter a task name"
                return@setOnClickListener
            }
            val pts = dbind.etPoints.text.toString().toIntOrNull()?.coerceIn(1, 5000) ?: 25
            val mask = if (selectedMask == 0) TaskItem.ALL_DAYS else selectedMask

            val task = TaskItem(
                id = existing?.id ?: 0,
                title = title,
                notes = dbind.etNotes.text.toString().trim(),
                category = selectedCategory,
                points = pts,
                reminderEnabled = dbind.switchReminder.isChecked,
                reminderHour = selectedHour,
                reminderMinute = selectedMinute,
                startDate = selectedDate.toString(),
                alarmUrgent = dbind.switchUrgentAlarm.isChecked,
                repeatDaysMask = mask,
                isActive = true
            )

            val savedId = if (existing == null) {
                db.insertTask(task)
            } else {
                db.updateTask(task)
                existing.id
            }

            val savedTask = task.copy(id = savedId)
            AlarmScheduler.scheduleTask(this, savedTask)
            refreshAll()
            dialog.dismiss()
            Toast.makeText(
                this,
                if (savedTask.reminderEnabled) "Saved! Reminder set for ${savedTask.formattedTime()}."
                else "Saved!",
                Toast.LENGTH_SHORT
            ).show()
        }

        dialog.show()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_DIALOG = "extra_open_add_dialog"
    }
}
