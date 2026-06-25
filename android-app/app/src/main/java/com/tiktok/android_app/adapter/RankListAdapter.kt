package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.tiktok.android_app.R
import com.tiktok.android_app.model.MallProduct

class RankListAdapter(
    private val items: MutableList<MallProduct>,
    private val onItemClick: ((MallProduct) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_PRODUCT = 0
        private const val VIEW_TYPE_FOOTER = 1
    }

    private var showFooter: Boolean = false

    override fun getItemViewType(position: Int): Int {
        return if (showFooter && position == items.size) VIEW_TYPE_FOOTER else VIEW_TYPE_PRODUCT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_FOOTER -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_rank_footer, parent, false)
                FooterViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_rank_product, parent, false)
                RankViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is RankViewHolder -> {
                val item = items[position]
                val rank = position + 1

                // 设置排名
                holder.tvRank.text = rank.toString()

                // 根据排名设置不同的背景样式
                when (rank) {
                    1 -> {
                        holder.tvRank.setBackgroundResource(R.drawable.bg_rank_first)
                    }
                    2 -> {
                        holder.tvRank.setBackgroundResource(R.drawable.bg_rank_second)
                    }
                    3 -> {
                        holder.tvRank.setBackgroundResource(R.drawable.bg_rank_third)
                    }
                    else -> {
                        holder.tvRank.setBackgroundResource(0)
                        holder.tvRank.setBackgroundColor(holder.itemView.context.getColor(R.color.gray_light))
                    }
                }

                // 设置标题
                holder.tvProductTitle.text = item.title

                // 设置价格
                val displayPrice = try {
                    if (!item.skus.isNullOrEmpty()) {
                        item.skus[0].price
                    } else {
                        item.basePrice
                    }
                } catch (e: Exception) {
                    item.basePrice
                }
                holder.tvProductPrice.text = displayPrice

                // 设置销量
                val salesCount = item.sales ?: 0
                holder.tvSales.text = formatSales(salesCount)

                // 加载商品图片
                loadProductImage(holder.ivProductImage, item)

                holder.itemView.setOnClickListener { onItemClick?.invoke(item) }
            }
        }
    }

    override fun getItemCount(): Int = if (showFooter) items.size + 1 else items.size

    fun addItems(newItems: List<MallProduct>) {
        val startPosition = items.size
        items.addAll(newItems)
        notifyItemRangeInserted(startPosition, newItems.size)
    }

    fun clearItems() {
        val size = items.size
        items.clear()
        notifyItemRangeRemoved(0, size)
    }

    fun getItems(): List<MallProduct> = items

    private fun formatSales(sales: Long): String {
        return when {
            sales >= 10000 -> String.format("%.1f万+", sales / 10000.0)
            sales >= 1000 -> String.format("%d+", sales)
            else -> "$sales"
        }
    }

    private fun loadProductImage(imageView: ImageView, product: MallProduct) {
        try {
            val imageUrl = product.coverImage ?: product.images?.firstOrNull()

            if (imageUrl != null) {
                Glide.with(imageView.context)
                    .load(imageUrl)
                    .apply(RequestOptions()
                        .placeholder(R.drawable.goods)
                        .error(R.drawable.goods)
                        .centerCrop()
                    )
                    .into(imageView)
            } else {
                imageView.setImageResource(R.drawable.goods)
            }
        } catch (e: Exception) {
            imageView.setImageResource(R.drawable.goods)
        }
    }

    class RankViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvRank: TextView = view.findViewById(R.id.tvRank)
        val ivProductImage: ImageView = view.findViewById(R.id.ivProductImage)
        val tvProductTitle: TextView = view.findViewById(R.id.tvProductTitle)
        val tvProductPrice: TextView = view.findViewById(R.id.tvProductPrice)
        val tvSales: TextView = view.findViewById(R.id.tvSales)
    }

    class FooterViewHolder(view: View) : RecyclerView.ViewHolder(view)

    fun setShowFooter(show: Boolean) {
        if (showFooter != show) {
            showFooter = show
            if (show) {
                notifyItemInserted(items.size)
            } else {
                notifyItemRemoved(items.size)
            }
        }
    }
}
