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

class StoreProductAdapter(private val list: List<ProductItem>, private val itemClick: ((ProductItem) -> Unit)? = null) : RecyclerView.Adapter<StoreProductAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.itemImage)
        val title: TextView = v.findViewById(R.id.itemTitle)
        val price: TextView = v.findViewById(R.id.itemPrice)
        val sales: TextView = v.findViewById(R.id.itemSales)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_store_product, parent, false)
        return VH(v)
    }

    private var internalList: MutableList<ProductItem> = list.toMutableList()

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
        val startPosition = internalList.size
        internalList.addAll(newItems)
        notifyItemRangeInserted(startPosition, newItems.size)
    }
}