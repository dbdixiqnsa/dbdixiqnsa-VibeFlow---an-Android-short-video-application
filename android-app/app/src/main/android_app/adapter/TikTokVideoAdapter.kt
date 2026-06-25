package com.tiktok.android_app.adapter

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.feed.InfiniteVideoFeed
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.player.PreloadManager
import com.tiktok.android_app.player.TikTokVideoPlayer

/**
 * TikTok无限视频适配器
 * 支持无限循环播放和智能预缓存
 */
class TikTokVideoAdapter(
    private val context: Context,
    private val videoFeed: InfiniteVideoFeed,
    private val onVideoInteraction: (Video, String) -> Unit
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
        private val userAvatar: ImageView = itemView.findViewById(R.id.userAvatar)
        private val userName: TextView = itemView.findViewById(R.id.userName)
        private val videoTitle: TextView = itemView.findViewById(R.id.videoTitle)
        private val likeButton: ImageView = itemView.findViewById(R.id.likeButton)
        private val commentButton: ImageView = itemView.findViewById(R.id.commentButton)
        private val shareButton: ImageView = itemView.findViewById(R.id.shareButton)

        private var currentVideo: Video? = null

        fun bind(video: Video, position: Int) {
            currentVideo = video

            // 设置用户信息
            userName.text = video.author.nickname
            videoTitle.text = video.title

            // 加载用户头像
            Glide.with(context)
                .load(video.author.avatar)
                .circleCrop()
                .into(userAvatar)

            // 设置视频
            val cachedPath = preloadManager.getCachedVideoPath(video.videoUrl)
            if (cachedPath != null) {
                // 使用缓存的视频
                videoPlayer.setVideo(video.copy(videoUrl = cachedPath))
            } else {
                // 使用原始URL
                videoPlayer.setVideo(video)
            }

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

            // 设置交互按钮
            likeButton.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "like")
                }
            }

            commentButton.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "comment")
                }
            }

            shareButton.setOnClickListener {
                currentVideo?.let { v ->
                    onVideoInteraction(v, "share")
                }
            }

            // 如果是当前播放位置，开始播放
            if (position == currentPosition) {
                currentPlayingHolder = this
                videoPlayer.play()
            } else {
                videoPlayer.pause()
            }
        }
    }
}
