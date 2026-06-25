package com.tiktok.android_app.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.ProductItem
import com.tiktok.android_app.utils.ImageLoader

class RankingAdapter(private var items: List<ProductItem>, private val itemClick: ((ProductItem) -> Unit)? = null) : RecyclerView.Adapter<RankingAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.itemImage)
        val title: TextView = v.findViewById(R.id.itemTitle)
        val price: TextView = v.findViewById(R.id.itemPrice)
        // ranking badge views (icon for top-3, text for others)
        val rankIcon: ImageView? = v.findViewById(R.id.rankIcon)
        val rankText: TextView? = v.findViewById(R.id.rankText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_ranking_product, parent, false)
        // ensure the item view is clickable/focusable so touch events are delivered
        v.isClickable = true
        v.isFocusable = true
        return VH(v)
    }

    private var internalList: MutableList<ProductItem> = items.toMutableList()

    override fun getItemCount(): Int = internalList.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val productItem = internalList[position]
        holder.title.text = productItem.title
        holder.price.text = productItem.price
        if (!productItem.imageUrl.isNullOrBlank()) {
            ImageLoader.loadImage(holder.img.context, productItem.imageUrl, holder.img)
        } else {
            holder.img.setImageResource(R.drawable.goods)
        }

        // set badge drawable for top-3, otherwise show numeric text badge
        when (position) {
            0 -> {
                holder.rankIcon?.setImageResource(R.drawable.rank_1)
                holder.rankIcon?.visibility = View.VISIBLE
                holder.rankText?.visibility = View.GONE
            }
            1 -> {
                holder.rankIcon?.setImageResource(R.drawable.rank_2)
                holder.rankIcon?.visibility = View.VISIBLE
                holder.rankText?.visibility = View.GONE
            }
            2 -> {
                holder.rankIcon?.setImageResource(R.drawable.rank_3)
                holder.rankIcon?.visibility = View.VISIBLE
                holder.rankText?.visibility = View.GONE
            }
            else -> {
                holder.rankIcon?.visibility = View.GONE
                holder.rankText?.visibility = View.VISIBLE
                holder.rankText?.text = "${position + 1}"
            }
        }
        holder.itemView.setOnClickListener { itemClick?.invoke(productItem) }
    }

    fun updateItems(newItems: List<ProductItem>) {
        internalList.clear()
        internalList.addAll(newItems)
        notifyDataSetChanged()
    }
}