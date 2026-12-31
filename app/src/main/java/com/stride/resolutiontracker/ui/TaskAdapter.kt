package com.stride.resolutiontracker.ui

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.stride.resolutiontracker.R
import com.stride.resolutiontracker.data.TaskItem
import com.stride.resolutiontracker.databinding.ItemTaskBinding

class TaskAdapter(
    private val onToggleComplete: (TaskItem) -> Unit,
    private val onEdit: (TaskItem) -> Unit,
    private val onTestNotify: (TaskItem) -> Unit
) : RecyclerView.Adapter<TaskAdapter.VH>() {

    private val items = mutableListOf<TaskItem>()

    fun submit(newItems: List<TaskItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    inner class VH(private val b: ItemTaskBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(task: TaskItem) {
            val ctx = b.root.context
            b.tvTaskTitle.text = task.title
            b.tvPointsChip.text = "+${task.points} pts"

            val metaParts = mutableListOf<String>()
            metaParts.add(task.category)
            if (task.reminderEnabled) {
                val alarmTag = if (task.alarmUrgent) "Alarm" else "Notify"
                metaParts.add("${task.formattedTime()} ($alarmTag)")
            } else {
                metaParts.add("No reminder")
            }
            metaParts.add(task.repeatSummary())
            b.tvTaskMeta.text = metaParts.joinToString("  •  ")

            if (task.notes.isNotBlank()) {
                b.tvTaskNotes.visibility = View.VISIBLE
                b.tvTaskNotes.text = task.notes
            } else {
                b.tvTaskNotes.visibility = View.GONE
            }

            if (task.isCompletedOnDate) {
                b.btnCheck.setImageResource(R.drawable.ic_check_filled)
                b.tvTaskTitle.paintFlags = b.tvTaskTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                b.tvTaskTitle.alpha = 0.55f
                b.tvTaskMeta.alpha = 0.55f
                b.cardTask.alpha = 0.85f
                b.tvPointsChip.setBackgroundResource(R.drawable.bg_points_chip_done)
                b.tvPointsChip.setTextColor(ContextCompat.getColor(ctx, R.color.brand_success))
            } else {
                b.btnCheck.setImageResource(R.drawable.ic_check_empty)
                b.tvTaskTitle.paintFlags = b.tvTaskTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                b.tvTaskTitle.alpha = 1f
                b.tvTaskMeta.alpha = 1f
                b.cardTask.alpha = 1f
                b.tvPointsChip.setBackgroundResource(R.drawable.bg_points_chip)
                b.tvPointsChip.setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary))
            }

            b.btnCheck.setOnClickListener { onToggleComplete(task) }
            b.cardTask.setOnClickListener { onEdit(task) }
            b.btnQuickNotify.setOnClickListener { onTestNotify(task) }
        }
    }
}
