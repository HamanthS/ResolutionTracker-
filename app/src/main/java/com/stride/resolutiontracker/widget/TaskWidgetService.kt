package com.stride.resolutiontracker.widget

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.stride.resolutiontracker.R
import com.stride.resolutiontracker.data.AppDatabase
import com.stride.resolutiontracker.data.TaskItem
import java.time.LocalDate

class TaskWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TaskWidgetFactory(applicationContext)
    }
}

private class TaskWidgetFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var tasks: List<TaskItem> = emptyList()

    override fun onCreate() {
        loadTasks()
    }

    override fun onDataSetChanged() {
        loadTasks()
    }

    private fun loadTasks() {
        tasks = AppDatabase.getInstance(context).getTasksForDate(LocalDate.now())
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val task = tasks[position]
        val rv = RemoteViews(context.packageName, R.layout.widget_task_row)
        rv.setTextViewText(R.id.widget_row_title, task.title)
        rv.setTextViewText(R.id.widget_row_meta, "${task.formattedTime()} • +${task.points} pts")
        rv.setImageViewResource(
            R.id.widget_row_check,
            if (task.isCompletedOnDate) R.drawable.ic_check_filled else R.drawable.ic_check_empty
        )
        rv.setInt(
            R.id.widget_row_title,
            "setPaintFlags",
            if (task.isCompletedOnDate) (Paint.ANTI_ALIAS_FLAG or Paint.STRIKE_THRU_TEXT_FLAG)
            else Paint.ANTI_ALIAS_FLAG
        )

        val fillIn = Intent().apply {
            putExtra(TaskWidgetProvider.EXTRA_TASK_ID, task.id)
        }
        rv.setOnClickFillInIntent(R.id.widget_row_root, fillIn)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = tasks[position].id
    override fun hasStableIds(): Boolean = true
}
