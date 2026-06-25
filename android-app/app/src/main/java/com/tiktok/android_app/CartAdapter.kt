package com.tiktok.android_app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.content.Intent
import com.tiktok.android_app.utils.UnifiedToast
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.utils.ImageLoader

data class CartItem(
    val id: Long,
    val skuId: Long?,  // 可以为 null，表示无规格商品
    val productId: Long?,
    val storeId: Long? = null,
    val storeName: String,
    val storeLogoUrl: String? = null,
    val imageUrl: String?,
    val productName: String,
    val spec: String,
    val price: String,
    var quantity: Int,
    var selected: Boolean = true
)

class CartAdapter(
    val items: MutableList<CartItem>,
    private val onQtyChanged: (CartItem) -> Unit,
    private val onSelectionChanged: (CartItem) -> Unit,
    private val onRemove: (CartItem) -> Unit
) : RecyclerView.Adapter<CartAdapter.VH>() {
    // track which item is expanded (shows +/-). -1 = none
    private var expandedPosition: Int = -1

    fun collapseExpanded() {
        val prev = expandedPosition
        if (prev != -1) {
            expandedPosition = -1
            try { notifyItemChanged(prev) } catch (_: Exception) {}
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val shopName: TextView = view.findViewById(R.id.itemShopName)
        val shopArrow: ImageView = view.findViewById(R.id.itemShopArrow)
        val image: ImageView = view.findViewById(R.id.itemProductImage)
        val checkbox: ImageView = view.findViewById(R.id.itemCheckbox)
        val name: TextView = view.findViewById(R.id.itemProductName)
        val spec: TextView = view.findViewById(R.id.itemProductSpec)
        val price: TextView = view.findViewById(R.id.itemProductPrice)
        val qty: TextView = view.findViewById(R.id.itemProductNameQty)
        val qtyMinus: TextView = view.findViewById(R.id.itemQtyMinus)
        val qtyPlus: TextView = view.findViewById(R.id.itemQtyPlus)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_cart_product, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cartItem = items[position]
        holder.shopName.text = cartItem.storeName
        holder.name.text = cartItem.productName
        holder.spec.text = cartItem.spec
        holder.price.text = cartItem.price
        holder.qty.text = "×${cartItem.quantity}"
        // show +/- only for expandedPosition
        val isExpanded = position == expandedPosition
        holder.qtyMinus.visibility = if (isExpanded) View.VISIBLE else View.GONE
        holder.qtyPlus.visibility = if (isExpanded) View.VISIBLE else View.GONE

        // clicking qty expands this item and collapses previous
        holder.qty.setOnClickListener {
            val prev = expandedPosition
            if (prev != position) {
                expandedPosition = position
                try { notifyItemChanged(prev) } catch (_: Exception) {}
                try { notifyItemChanged(position) } catch (_: Exception) {}
            }
            holder.qty.requestFocus()
        }

        holder.qtyMinus.setOnClickListener {
            if (cartItem.quantity > 1) {
                cartItem.quantity -= 1
                holder.qty.text = "×${cartItem.quantity}"
                onQtyChanged.invoke(cartItem)
                // keep focus on qty after click
                try { holder.qty.requestFocus() } catch (_: Exception) {}
            } else {
                // quantity would become 0 => confirm deletion
                try {
                    val ctx = holder.itemView.context
                    val builder = com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
                        .setMessage("数量减少到0将删除该商品，是否删除？")
                        .setPositiveButton("删除") { _, _ ->
                            // notify activity to remove
                            onRemove.invoke(cartItem)
                        }
                        .setNegativeButton("取消") { dialog, _ ->
                            dialog.dismiss()
                        }
                    val dialog = builder.create()
                    // apply rounded white background to dialog window for a nicer look
                    try {
                        val gd = android.graphics.drawable.GradientDrawable()
                        gd.setColor(android.graphics.Color.WHITE)
                        gd.cornerRadius = ctx.resources.displayMetrics.density * 12f
                        dialog.window?.setBackgroundDrawable(gd)
                    } catch (_: Exception) {}
                    dialog.show()
                } catch (_: Exception) {
                    // fallback: remove directly
                    onRemove.invoke(cartItem)
                }
            }
        }
        holder.qtyPlus.setOnClickListener {
            cartItem.quantity += 1
            holder.qty.text = "×${cartItem.quantity}"
            onQtyChanged.invoke(cartItem)
            // keep focus on qty after click
            try { holder.qty.requestFocus() } catch (_: Exception) {}
        }
        if (!cartItem.imageUrl.isNullOrBlank()) {
            try { ImageLoader.loadImage(holder.image.context, cartItem.imageUrl, holder.image) } catch (_: Exception) { holder.image.setImageResource(R.drawable.goods) }
        } else {
            holder.image.setImageResource(R.drawable.goods)
        }

        // checkbox state
        try {
            if (cartItem.selected) {
                holder.checkbox.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_checked)
            } else {
                holder.checkbox.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_unchecked)
            }
        } catch (_: Exception) {}
        holder.checkbox.setOnClickListener {
            cartItem.selected = !cartItem.selected
            try { notifyItemChanged(position) } catch (_: Exception) {}
            onSelectionChanged.invoke(cartItem)
        }
        // clicks that should open product detail: image, name, qty, price
        val ctx = holder.itemView.context
        val openProduct: () -> Unit = {
            val pid = cartItem.productId ?: 0L
            if (pid != null && pid > 0L) {
                try {
                    val intent = Intent(ctx, ProductDetailActivity::class.java)
                    intent.putExtra("productId", pid)
                    ctx.startActivity(intent)
                } catch (e: Exception) {
                    try { UnifiedToast.showError(ctx, "无法打开商品详情", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
                }
            } else {
                try { UnifiedToast.showCenter(ctx, "商品信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
            }
        }
        try { holder.image.setOnClickListener { openProduct() } } catch (_: Exception) {}
        try { holder.name.setOnClickListener { openProduct() } } catch (_: Exception) {}
        try { holder.price.setOnClickListener { openProduct() } } catch (_: Exception) {}

        // shop name opens store page if storeId present
        try {
            holder.shopName.setOnClickListener {
                val sid = cartItem.storeId ?: 0L
                if (sid != null && sid > 0L) {
                    try {
                        val intent = Intent(ctx, StoreActivity::class.java)
                        intent.putExtra("storeId", sid)
                        intent.putExtra("storeName", cartItem.storeName)
                        intent.putExtra("storeLogoUrl", cartItem.storeLogoUrl ?: "")
                        ctx.startActivity(intent)
                    } catch (e: Exception) {
                        try { UnifiedToast.showError(ctx, "无法打开店铺", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
                    }
                } else {
                    try { UnifiedToast.showCenter(ctx, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
        try {
            holder.shopArrow.setOnClickListener {
                val sid = cartItem.storeId ?: 0L
                if (sid != null && sid > 0L) {
                    try {
                        val intent = Intent(ctx, StoreActivity::class.java)
                        intent.putExtra("storeId", sid)
                        intent.putExtra("storeName", cartItem.storeName)
                        ctx.startActivity(intent)
                    } catch (e: Exception) {
                        try { UnifiedToast.showError(ctx, "无法打开店铺", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
                    }
                } else {
                    try { UnifiedToast.showCenter(ctx, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        holder.itemView.setOnClickListener {
            // placeholder: in real app open product detail or edit SKU
        }
        // long-press to increment qty (simple demo)
        holder.itemView.setOnLongClickListener {
            cartItem.quantity += 1
            holder.qty.text = "×${cartItem.quantity}"
            onQtyChanged.invoke(cartItem)
            true
        }
    }

    fun updateItems(newItems: List<CartItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}

