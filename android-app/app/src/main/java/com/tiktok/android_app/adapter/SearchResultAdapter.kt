package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.tiktok.android_app.R
import com.tiktok.android_app.network.VideoItem

/**
 * 搜索结果视频适配器
 * 显示搜索结果视频列表（网格布局）
 */
class SearchResultAdapter(
    private val onItemClick: (VideoItem) -> Unit
) : ListAdapter<VideoItem, SearchResultAdapter.SearchVideoViewHolder>(SearchVideoDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchVideoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_video, parent, false)
        return SearchVideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: SearchVideoViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SearchVideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val videoCover: ImageView = itemView.findViewById(R.id.videoCover)
        private val userAvatar: ImageView = itemView.findViewById(R.id.userAvatar)
        private val userName: TextView = itemView.findViewById(R.id.userName)
        private val videoTitle: TextView = itemView.findViewById(R.id.videoTitle)

        fun bind(item: VideoItem) {
            // 加载视频封面
            if (!item.cover.isNullOrEmpty()) {
                Glide.with(itemView.context)
                    .load(item.cover)
                    .placeholder(R.drawable.ic_video_placeholder)
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .centerCrop()
                    .into(videoCover)
            } else {
                videoCover.setImageResource(R.drawable.ic_video_placeholder)
            }

            // 加载用户头像 - 优先使用 author 对象
            val avatarUrl = item.avatar ?: item.author?.avatar
            if (!avatarUrl.isNullOrEmpty()) {
                Glide.with(itemView.context)
                    .load(avatarUrl)
                    .placeholder(R.drawable.ic_default_avatar)
                    .circleCrop()
                    .into(userAvatar)
            } else {
                userAvatar.setImageResource(R.drawable.ic_default_avatar)
            }

            // 设置用户名 - 优先使用 author 对象
            val name = item.nickname ?: item.username ?: item.author?.nickname ?: item.author?.username ?: "未知用户"
            userName.text = name

            // 设置视频标题
            videoTitle.text = item.title ?: ""

            // 点击事件
            itemView.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    class SearchVideoDiffCallback : DiffUtil.ItemCallback<VideoItem>() {
        override fun areItemsTheSame(oldItem: VideoItem, newItem: VideoItem): Boolean {
            return oldItem.videoId == newItem.videoId
        }

        override fun areContentsTheSame(oldItem: VideoItem, newItem: VideoItem): Boolean {
            return oldItem.videoId == newItem.videoId &&
                    oldItem.title == newItem.title &&
                    oldItem.cover == newItem.cover
        }
    }
}
