package com.stride.resolutiontracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.stride.resolutiontracker.MainActivity
import com.stride.resolutiontracker.R
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.data.PrefsManager
import com.stride.resolutiontracker.notification.NotificationHelper
import com.stride.resolutiontracker.receiver.NotificationActionReceiver
import java.time.LocalDate
import java.time.YearMonth

class TaskWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_COMPLETE -> {
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (taskId > 0) {
                    val db = AppDatabase.getInstance(context)
                    if (db.isTaskCompleted(taskId, LocalDate.now().toString())) {
                        db.unmarkTaskCompleted(taskId, LocalDate.now())
                    } else {
                        val result = db.markTaskCompleted(taskId, LocalDate.now(), source = "widget")
                        NotificationHelper.showCompletedConfirmation(
                            context,
                            NotificationHelper.notificationIdFor(taskId),
                            result
                        )
                    }
                    updateAllWidgets(context)
                    context.sendBroadcast(
                        Intent(NotificationActionReceiver.ACTION_DATA_CHANGED).setPackage(context.packageName)
                    )
                }
            }

            ACTION_WIDGET_REFRESH -> {
                updateAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_COMPLETE = "com.stride.resolutiontracker.ACTION_WIDGET_COMPLETE"
        const val ACTION_WIDGET_REFRESH = "com.stride.resolutiontracker.ACTION_WIDGET_REFRESH"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TaskWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_task_list)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val db = AppDatabase.getInstance(context)
            val prefs = PrefsManager(context)
            val today = LocalDate.now()
            val monthlyPts = db.getMonthlyPoints(YearMonth.from(today))
            val monthlyGoal = prefs.monthlyGoal
            val pct = ((monthlyPts.toFloat() / monthlyGoal.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
            val todayTasks = db.getTasksForDate(today)
            val doneCount = todayTasks.count { it.isCompletedOnDate }

            val views = RemoteViews(context.packageName, R.layout.widget_tasks)
            views.setTextViewText(R.id.widget_points_text, "$monthlyPts / $monthlyGoal pts")
            views.setTextViewText(R.id.widget_subtitle_text, "$doneCount/${todayTasks.size} done today • $pct%")
            views.setProgressBar(R.id.widget_progress, 100, pct, false)

            // Open app when tapping header
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_header, openPi)

            // Quick add opens main activity with add flag
            val addIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_ADD_DIALOG, true)
            }
            val addPi = PendingIntent.getActivity(
                context,
                1,
                addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_add_btn, addPi)

            // Bind RemoteViewsService for scrollable task items
            val serviceIntent = Intent(context, TaskWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_task_list, serviceIntent)
            views.setEmptyView(R.id.widget_task_list, R.id.widget_empty_view)

            // Pending intent template for row clicks (must be MUTABLE for fill-in extras)
            val clickIntent = Intent(context, TaskWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_COMPLETE
            }
            val clickPi = PendingIntent.getBroadcast(
                context,
                2,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_task_list, clickPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
