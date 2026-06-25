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

class HotSellingAdapter(private var items: List<ProductItem>, private val itemClick: ((ProductItem) -> Unit)? = null) : RecyclerView.Adapter<HotSellingAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.itemHotImage)
        val title: TextView = v.findViewById(R.id.itemHotTitle)
        val price: TextView = v.findViewById(R.id.itemHotPrice)
        val sales: TextView = v.findViewById(R.id.itemHotSales)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_hot_product, parent, false)
        // Calculate width for 2 columns
        val params = v.layoutParams
        val totalScreen = parent.resources.displayMetrics.widthPixels
        val totalWidth = totalScreen - (32 * parent.resources.displayMetrics.density).toInt() // subtract padding
        params.width = totalWidth / 2
        v.layoutParams = params
        return VH(v)
    }

    private var internalList: MutableList<ProductItem> = items.toMutableList()

    override fun getItemCount(): Int = internalList.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val productItem = internalList[position]
        holder.title.text = productItem.title
        holder.price.text = productItem.price
        holder.sales.text = "销量 ${productItem.sales ?: 0}"

        if (!productItem.imageUrl.isNullOrBlank()) {
            ImageLoader.loadImage(holder.img.context, productItem.imageUrl, holder.img)
        } else {
            holder.img.setImageResource(R.drawable.goods)
        }
        holder.itemView.setOnClickListener { itemClick?.invoke(productItem) }
    }

    fun updateItems(newItems: List<ProductItem>) {
        internalList.clear()
        internalList.addAll(newItems)
        notifyDataSetChanged()
    }
    
    fun appendItems(newItems: List<ProductItem>) {
        if (newItems.isEmpty()) return
        val start = internalList.size
        internalList.addAll(newItems)
        // notify only the inserted range for smooth append animation
        notifyItemRangeInserted(start, newItems.size)
    }
}