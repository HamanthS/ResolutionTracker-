package com.stride.resolutiontracker.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.stride.resolutiontracker.data.DailySummary
import com.stride.resolutiontracker.databinding.ItemHistoryDayBinding
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.VH>() {

    private val items = mutableListOf<DailySummary>()
    private val fmt = DateTimeFormatter.ofPattern("EEE, MMM d")

    fun submit(list: List<DailySummary>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(ItemHistoryDayBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val dateLabel = runCatching { LocalDate.parse(item.date).format(fmt) }.getOrDefault(item.date)
        holder.b.tvHistoryDate.text = dateLabel
        holder.b.tvHistoryCount.text = "${item.completedCount} task${if (item.completedCount == 1) "" else "s"} completed"
        holder.b.tvHistoryPoints.text = "+${item.totalPoints} pts"
    }

    class VH(val b: ItemHistoryDayBinding) : RecyclerView.ViewHolder(b.root)
}
