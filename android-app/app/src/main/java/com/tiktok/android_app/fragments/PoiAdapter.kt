package com.tiktok.android_app.fragments

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R

class PoiAdapter(
    private val items: List<Pair<String, String>>,
    private val onClick: (String, String) -> Unit,
    private val selectable: Boolean = true  // 是否显示选中样式，true=显示（用于data最终POI列表），false=不显示（用于cluster地区列表）
) : RecyclerView.Adapter<PoiAdapter.VH>() {

    private var selectedPosition: Int = -1

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.poi_title)
        val addr: TextView = view.findViewById(R.id.poi_address)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_poi, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val (t, a) = items[position]
        holder.title.text = t
        holder.addr.text = a

        // 根据 selectable 参数决定是否显示选中样式
        if (selectable && position == selectedPosition) {
            holder.itemView.setBackgroundResource(R.drawable.bg_poi_selected)
            holder.title.setTextColor(holder.itemView.context.getColor(R.color.tiktok_pink))
        } else {
            holder.itemView.setBackgroundResource(R.drawable.bg_poi_normal)
            holder.title.setTextColor(holder.itemView.context.getColor(R.color.black))
        }

        holder.itemView.setOnClickListener {
            // 如果不是可选中的列表，直接触发点击回调
            if (!selectable) {
                onClick(t, a)
                return@setOnClickListener
            }

            val currentSelected = if (selectedPosition == position) position else -1
            onClick(t, a)
            // 注意：selectedPosition 的更新由外部控制
        }
    }

    override fun getItemCount(): Int = items.size

    /**
     * 设置选中位置
     */
    fun setSelectedPosition(position: Int) {
        val oldPosition = selectedPosition
        selectedPosition = position
        if (oldPosition >= 0 && oldPosition < itemCount) {
            notifyItemChanged(oldPosition)
        }
        if (position >= 0 && position < itemCount) {
            notifyItemChanged(position)
        }
    }

    /**
     * 获取当前选中位置
     */
    fun getSelectedPosition(): Int = selectedPosition

    /**
     * 清除选中状态
     */
    fun clearSelection() {
        val oldPosition = selectedPosition
        selectedPosition = -1
        if (oldPosition >= 0 && oldPosition < itemCount) {
            notifyItemChanged(oldPosition)
        }
    }
}
