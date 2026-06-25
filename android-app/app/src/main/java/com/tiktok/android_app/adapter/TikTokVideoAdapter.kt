package com.tiktok.android_app.adapter

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.widget.CircleImageView
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.feed.InfiniteVideoFeed
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.player.PreloadManager
import com.tiktok.android_app.player.TikTokVideoPlayer
import com.tiktok.android_app.utils.NumberFormatter

/**
 * TikTok无限视频适配器
 * 支持无限循环播放和智能预缓存
 */
class TikTokVideoAdapter(
    private val context: Context,
    private val videoFeed: InfiniteVideoFeed,
    private val onVideoInteraction: (Video, String) -> Unit,
    private val onDoubleTapLike: (Video) -> Unit = {}
) : RecyclerView.Adapter<TikTokVideoAdapter.VideoViewHolder>() {

    companion object {
        private const val TAG = "TikTokVideoAdapter"
    }

    // 预缓存管理器
    private val preloadManager = PreloadManager.getInstance(context)

    // 当前播放的ViewHolder
    private var currentPlayingHolder: VideoViewHolder? = null

    // 当前播放位置
    private var currentPosition = 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tiktok_video, parent, false)
        return VideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
        val video = videoFeed.getVideoAt(position)
        if (video != null) {
            holder.bind(video, position)
        }
    }

    override fun getItemCount(): Int {
        return videoFeed.getVideoCount()
    }

    /**
     * 播放指定位置的视频
     */
    fun playVideoAt(position: Int) {
        // 停止当前播放
        currentPlayingHolder?.let { holder ->
            holder.videoPlayer.pause()
            holder.videoPlayer.release()
        }

        // 播放新视频
        currentPosition = position
        notifyItemChanged(position) // 触发重新绑定

        // 启动预缓存
        preloadNearbyVideos(position)
    }

    /**
     * 预缓存附近视频
     */
    private fun preloadNearbyVideos(centerPosition: Int) {
        val videos = (centerPosition - 5..centerPosition + 5).mapNotNull { pos ->
            videoFeed.getVideoAt(pos)
        }
        preloadManager.preloadVideos(videos, centerPosition)
    }

    /**
     * 获取当前播放位置
     */
    fun getCurrentPosition(): Int {
        return currentPosition
    }

    /**
     * 释放资源
     */
    fun release() {
        currentPlayingHolder?.videoPlayer?.release()
        preloadManager.cancelAllPreloads()
    }

    inner class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val videoPlayer: TikTokVideoPlayer = itemView.findViewById(R.id.videoPlayer)

        // 用户信息区域
        private val userName: TextView = itemView.findViewById(R.id.userName)
        private val videoDescription: TextView = itemView.findViewById(R.id.videoDescription)
        private val musicInfo: TextView = itemView.findViewById(R.id.musicInfo)
        private val expandButton: LinearLayout = itemView.findViewById(R.id.expandButton)
        private val expandText: TextView = itemView.findViewById(R.id.expandText)
        private val expandIcon: ImageView = itemView.findViewById(R.id.expandIcon)

        // 右侧交互按钮
        private val userAvatar: CircleImageView = itemView.findViewById(R.id.userAvatar)
        private val btnFollow: ImageView = itemView.findViewById(R.id.btnFollow)
        private val btnLike: ImageView = itemView.findViewById(R.id.btnLike)
        private val likeAnimationView: ImageView = itemView.findViewById(R.id.likeAnimationView)
        private val tvLikeCount: TextView = itemView.findViewById(R.id.tvLikeCount)
        private val btnComment: ImageView = itemView.findViewById(R.id.btnComment)
        private val tvCommentCount: TextView = itemView.findViewById(R.id.tvCommentCount)
        private val btnFavorite: ImageView = itemView.findViewById(R.id.btnFavorite)
        private val tvFavoriteCount: TextView = itemView.findViewById(R.id.tvFavoriteCount)
        private val btnShare: ImageView = itemView.findViewById(R.id.btnShare)
        private val tvShareCount: TextView = itemView.findViewById(R.id.tvShareCount)

        // 音乐唱片
        private val musicDisc: LinearLayout = itemView.findViewById(R.id.musicDisc)

        // 双击点赞效果
        private val doubleTapLikeEffect: ImageView = itemView.findViewById(R.id.doubleTapLikeEffect)

        private var currentVideo: Video? = null
        private var isDescriptionExpanded = false

        fun bind(video: Video, position: Int) {
            currentVideo = video
            val author = video.author ?: return

            // 设置用户信息
            userName.text = "@${author.nickname}"
            videoDescription.text = video.description
            musicInfo.text = "原创音乐 - ${author.nickname}创作"

            // 设置展开按钮点击事件
            expandButton.setOnClickListener {
                toggleDescriptionExpansion()
            }

            // 检查是否需要显示展开按钮
            updateExpandButtonVisibility()

            // 加载用户头像
            Glide.with(context)
                .load(author.avatar)
                .circleCrop()
                .into(userAvatar)

            // 设置关注按钮：已关注用户隐藏关注按钮
            if (author.isFollowed) {
                btnFollow.visibility = android.view.View.GONE
            } else {
                btnFollow.visibility = android.view.View.VISIBLE
            }

            // 设置关注按钮点击事件
            btnFollow.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "follow")
                }
            }

            // 设置点赞按钮
            btnLike.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "like")
                }
            }

            // 设置评论按钮
            btnComment.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "comment")
                }
            }

            // 设置收藏按钮
            btnFavorite.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "favorite")
                }
            }

            // 设置分享按钮
            btnShare.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "share")
                }
            }

            // 设置统计数据
            tvLikeCount.text = formatCount(video.likeCount)
            tvCommentCount.text = formatCount(video.commentCount)
            tvFavoriteCount.text = formatCount(video.favoriteCount)
            tvShareCount.text = formatCount(video.shareCount)

            // 设置视频
            videoPlayer.setVideo(video)

            // 设置播放监听器
            videoPlayer.onVideoPrepared = {
                Log.d(TAG, "视频准备完成: ${video.title}")
            }

            videoPlayer.onVideoError = { error ->
                Log.e(TAG, "视频播放错误: ${video.title}", error)
            }

            videoPlayer.onPlaybackStateChanged = { isPlaying ->
                Log.d(TAG, "播放状态改变: ${video.title}, playing=$isPlaying")
            }

            // 如果是当前播放位置，开始播放
            if (position == currentPosition) {
                currentPlayingHolder = this
                videoPlayer.play()
            } else {
                videoPlayer.pause()
            }
        }

        /**
         * 切换视频描述的展开/收起状态
         */
        private fun toggleDescriptionExpansion() {
            isDescriptionExpanded = !isDescriptionExpanded
            if (isDescriptionExpanded) {
                videoDescription.maxLines = Int.MAX_VALUE
                expandText.text = "收起"
                expandIcon.rotation = 180f
            } else {
                videoDescription.maxLines = 2
                expandText.text = "展开"
                expandIcon.rotation = 0f
            }
        }

        /**
         * 更新展开按钮的显示状态
         */
        private fun updateExpandButtonVisibility() {
            val needsExpansion = videoDescription.text.length > 50
            expandButton.visibility = if (needsExpansion) View.VISIBLE else View.GONE
        }

        /**
         * 格式化计数显示
         */
        private fun formatCount(count: Long): String {
            return NumberFormatter.formatCount(count)
        }
    }
}
