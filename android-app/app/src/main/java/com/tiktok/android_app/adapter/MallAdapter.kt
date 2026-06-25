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

class MallAdapter(
    private val items: List<MallProduct>,
    private val onItemClick: ((MallProduct) -> Unit)? = null
) : RecyclerView.Adapter<MallAdapter.ProductViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_mall_product, parent, false)
        return ProductViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProductViewHolder, position: Int) {
        val item = items[position]

        holder.title.text = item.title
        // 如果存在 SKU，则优先显示第一个 SKU 的价格；否则显示 basePrice（字符串已包含货币符号）
        val displayPrice = try {
            if (!item.skus.isNullOrEmpty()) {
                item.skus[0].price
            } else {
                item.basePrice
            }
        } catch (e: Exception) {
            item.basePrice
        }
        holder.price.text = displayPrice

        // 为了实现瀑布流（商品高度可变），根据 position 生成一个稳定的高度集合（dp），并应用到图片控件。
        try {
            val density = holder.itemView.resources.displayMetrics.density
            val candidateHeightsDp = listOf(120, 140, 160, 180, 200)
            val chosenDp = candidateHeightsDp[position % candidateHeightsDp.size]
            val lp = holder.image.layoutParams
            lp.height = (chosenDp * density).toInt()
            holder.image.layoutParams = lp
            holder.image.scaleType = ImageView.ScaleType.CENTER_CROP
        } catch (e: Exception) {
            // 忽略高度设置失败，使用布局中的默认高度
        }

        // 加载商品图片
        loadProductImage(holder.image, item)

        holder.itemView.setOnClickListener { onItemClick?.invoke(item) }
    }

    override fun getItemCount(): Int = items.size

    private fun loadProductImage(imageView: ImageView, product: MallProduct) {
        try {
            // 优先使用封面图片，如果没有则使用第一张图片
            val imageUrl = product.coverImage ?: product.images?.firstOrNull()

            if (imageUrl != null) {
                // 使用Glide加载网络图片
                Glide.with(imageView.context)
                    .load(imageUrl)
                    .apply(RequestOptions()
                        .placeholder(R.drawable.goods) // 默认占位图
                        .error(R.drawable.goods) // 加载失败时的图片
                        .centerCrop()
                    )
                    .into(imageView)
            } else {
                // 没有图片URL，使用默认图片
                imageView.setImageResource(R.drawable.goods)
            }
        } catch (e: Exception) {
            // 加载失败时使用默认图片
            imageView.setImageResource(R.drawable.goods)
        }
    }

    class ProductViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.productImage)
        val title: TextView = view.findViewById(R.id.productTitle)
        val price: TextView = view.findViewById(R.id.productPrice)
    }
}


