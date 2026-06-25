package com.tiktok.android_app.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.CategoryItem

class CategoryAdapter(private var items: List<CategoryItem>) : RecyclerView.Adapter<CategoryAdapter.VH>() {

    private var selectedPosition = 0
    var onCategorySelected: ((CategoryItem) -> Unit)? = null

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.categoryName)
        val count: TextView = v.findViewById(R.id.categoryCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_category, parent, false)
        return VH(v)
    }

    private var internalList: MutableList<CategoryItem> = items.toMutableList()

    override fun getItemCount(): Int = internalList.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val categoryItem = internalList[position]
        holder.name.text = categoryItem.name
        holder.count.text = "(${categoryItem.productCount})"

        // Set background based on selection (selected = white, default = transparent)
        holder.itemView.setBackgroundResource(
            if (position == selectedPosition) android.R.color.white else android.R.color.transparent
        )

        holder.itemView.setOnClickListener {
            val oldPosition = selectedPosition
            selectedPosition = position
            notifyItemChanged(oldPosition)
            notifyItemChanged(selectedPosition)
            onCategorySelected?.invoke(categoryItem)
        }
    }

    fun updateItems(newItems: List<CategoryItem>) {
        internalList.clear()
        internalList.addAll(newItems)
        notifyDataSetChanged()
    }

    // Set selected category by CategoryItem and trigger callback if needed
    fun setSelectedCategory(category: CategoryItem) {
        val newPosition = internalList.indexOfFirst { it.id == category.id && it.type == category.type }
        if (newPosition >= 0) {
            val oldPosition = selectedPosition
            selectedPosition = newPosition
            notifyItemChanged(oldPosition)
            notifyItemChanged(selectedPosition)
            onCategorySelected?.invoke(category)
        }
    }
}