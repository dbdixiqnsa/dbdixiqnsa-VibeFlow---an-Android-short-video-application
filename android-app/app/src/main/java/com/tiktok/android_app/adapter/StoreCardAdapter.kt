package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.model.StoreCard

/**
 * 商家卡片 Adapter - 用于横向滑动展示
 */
class StoreCardAdapter(
    private var stores: List<StoreCard>,
    private val onEnterStore: ((StoreCard) -> Unit)? = null
) : RecyclerView.Adapter<StoreCardAdapter.StoreViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoreViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ai_store_card, parent, false)
        return StoreViewHolder(view)
    }

    override fun onBindViewHolder(holder: StoreViewHolder, position: Int) {
        holder.bind(stores[position])
    }

    override fun getItemCount(): Int = stores.size

    fun updateData(newStores: List<StoreCard>) {
        stores = newStores
        notifyDataSetChanged()
    }

    inner class StoreViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val btnEnterStore: Button = itemView.findViewById(R.id.btnEnterStore)
        private val ivStoreLogo: ImageView = itemView.findViewById(R.id.ivStoreLogo)
        private val tvStoreName: TextView = itemView.findViewById(R.id.tvStoreName)
        private val tvStoreDesc: TextView = itemView.findViewById(R.id.tvStoreDesc)

        fun bind(store: StoreCard) {
            tvStoreName.text = store.name
            tvStoreDesc.text = store.description ?: ""

            // 加载店铺Logo
            if (!store.logoUrl.isNullOrEmpty()) {
                Glide.with(itemView.context)
                    .load(store.logoUrl)
                    .centerCrop()
                    .placeholder(R.drawable.default_user_photo)
                    .into(ivStoreLogo)
            } else {
                ivStoreLogo.setImageResource(R.drawable.default_user_photo)
            }

            // 点击进入店铺按钮
            btnEnterStore.setOnClickListener {
                onEnterStore?.invoke(store)
            }
        }
    }
}
