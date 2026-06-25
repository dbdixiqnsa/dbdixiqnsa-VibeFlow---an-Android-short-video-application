package com.tiktok.android_app.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.model.ProductCard

/**
 * 商品卡片 Adapter - 用于横向滑动展示
 */
class ProductCardAdapter(
    private var products: List<ProductCard>,
    private val onAddToCart: ((ProductCard) -> Unit)? = null,
    private val onAddToCartComplete: ((ProductCard, Boolean) -> Unit)? = null,
    private val onViewDetail: ((ProductCard) -> Unit)? = null
) : RecyclerView.Adapter<ProductCardAdapter.ProductViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ai_product_card, parent, false)
        return ProductViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProductViewHolder, position: Int) {
        holder.bind(products[position])
    }

    override fun getItemCount(): Int = products.size

    fun updateData(newProducts: List<ProductCard>) {
        products = newProducts
        notifyDataSetChanged()
    }

    inner class ProductViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivProductImage: ImageView = itemView.findViewById(R.id.ivProductImage)
        private val tvProductPrice: TextView = itemView.findViewById(R.id.tvProductPrice)
        private val tvProductTitle: TextView = itemView.findViewById(R.id.tvProductTitle)
        private val tvStoreName: TextView = itemView.findViewById(R.id.tvStoreName)
        private val btnAddToCart: LinearLayout = itemView.findViewById(R.id.btnAddToCart)
        private val btnViewDetail: LinearLayout = itemView.findViewById(R.id.btnViewDetail)
        private val productUnavailableOverlay: View = itemView.findViewById(R.id.productUnavailableOverlay)
        private val ivAddToCartIcon: ImageView = itemView.findViewById(R.id.ivAddToCartIcon)
        private val tvAddToCartText: TextView = itemView.findViewById(R.id.tvAddToCartText)
        private val ivViewDetailIcon: ImageView = itemView.findViewById(R.id.ivViewDetailIcon)
        private val tvViewDetailText: TextView = itemView.findViewById(R.id.tvViewDetailText)

        fun bind(product: ProductCard) {
            tvProductTitle.text = product.title
            tvProductPrice.text = product.price
            tvStoreName.text = product.storeName

            // 加载商品图片
            if (!product.imageUrl.isNullOrEmpty()) {
                Glide.with(itemView.context)
                    .load(product.imageUrl)
                    .centerCrop()
                    .placeholder(R.drawable.ic_video_placeholder)
                    .into(ivProductImage)
            } else {
                ivProductImage.setImageResource(R.drawable.ic_video_placeholder)
            }

            // 处理商品不可用状态
            if (!product.isAvailable) {
                // 显示商品不存在悬浮提示
                productUnavailableOverlay.visibility = View.VISIBLE

                // 将按钮变为灰色不可点击状态
                btnAddToCart.isEnabled = false
                btnAddToCart.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_glass_button_disabled)
                ivAddToCartIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(itemView.context, R.color.gray_light))
                tvAddToCartText.setTextColor(ContextCompat.getColor(itemView.context, R.color.gray_light))

                btnViewDetail.isEnabled = false
                btnViewDetail.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_glass_button_disabled)
                ivViewDetailIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(itemView.context, R.color.gray_light))
                tvViewDetailText.setTextColor(ContextCompat.getColor(itemView.context, R.color.gray_light))
            } else {
                // 商品可用状态
                productUnavailableOverlay.visibility = View.GONE

                // 恢复按钮正常状态
                btnAddToCart.isEnabled = true
                btnAddToCart.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_glass_button)
                ivAddToCartIcon.imageTintList = null
                tvAddToCartText.setTextColor(ContextCompat.getColor(itemView.context, R.color.white))

                btnViewDetail.isEnabled = true
                btnViewDetail.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_glass_button)
                ivViewDetailIcon.imageTintList = null
                tvViewDetailText.setTextColor(ContextCompat.getColor(itemView.context, R.color.white))
            }

            // 点击加购按钮
            btnAddToCart.setOnClickListener {
                if (product.isAvailable) {
                    // 直接调用加购回调
                    onAddToCart?.invoke(product)

                    // 通知加购完成
                    onAddToCartComplete?.invoke(product, true)
                }
            }

            // 点击查看详情按钮
            btnViewDetail.setOnClickListener {
                if (product.isAvailable) {
                    onViewDetail?.invoke(product)
                }
            }
        }
    }
}
