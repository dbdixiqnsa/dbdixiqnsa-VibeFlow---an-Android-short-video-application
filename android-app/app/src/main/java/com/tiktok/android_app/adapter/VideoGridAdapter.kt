package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.tiktok.android_app.R
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.utils.NumberFormatter

/**
 * 视频网格Adapter
 * 用于"我"页面作品栏显示视频网格
 */
class VideoGridAdapter(
    private var videos: MutableList<VideoItem> = mutableListOf(),
    private val onVideoClick: ((VideoItem) -> Unit)? = null,
    private val onVideoLongClick: ((VideoItem) -> Unit)? = null
) : RecyclerView.Adapter<VideoGridAdapter.VideoViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_video_grid, parent, false)
        return VideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
        val video = videos[position]
        holder.bind(video)
    }

    override fun getItemCount(): Int = videos.size

    /**
     * 添加更多视频到列表末尾
     */
    fun addVideos(newVideos: List<VideoItem>) {
        val startPosition = videos.size
        videos.addAll(newVideos)
        notifyItemRangeInserted(startPosition, newVideos.size)
    }

    /**
     * 清除所有视频
     */
    fun clearVideos() {
        val size = videos.size
        videos.clear()
        notifyItemRangeRemoved(0, size)
    }

    /**
     * 设置视频列表（替换整个列表，用于刷新）
     * 会直接替换数据，不会先清空再添加，避免闪烁
     */
    fun setVideos(newVideos: List<VideoItem>) {
        videos.clear()
        videos.addAll(newVideos)
        notifyDataSetChanged()
    }

    /**
     * 获取所有视频
     */
    fun getVideos(): List<VideoItem> = videos

    inner class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val videoCover: ImageView = itemView.findViewById(R.id.videoCover)
        private val statusLabelContainer: LinearLayout = itemView.findViewById(R.id.statusLabelContainer)
        private val pendingAuditLabel: TextView = itemView.findViewById(R.id.pendingAuditLabel)
        private val rateLimitLabel: TextView = itemView.findViewById(R.id.rateLimitLabel)
        private val likeCountContainer: LinearLayout = itemView.findViewById(R.id.likeCountContainer)
        private val likeCount: TextView = itemView.findViewById(R.id.likeCount)
        private val duration: TextView = itemView.findViewById(R.id.duration)

        fun bind(video: VideoItem) {
            // 加载封面图片：优先使用cover，如果没有则使用视频URL生成截图
            val coverUrl = if (!video.cover.isNullOrBlank()) {
                video.cover
            } else if (!video.videoUrl.isNullOrBlank()) {
                // 使用阿里云OSS的视频截图功能，从第0秒提取一帧
                val videoUrl = video.videoUrl
                if (videoUrl.contains("oss-cn-") || videoUrl.contains("aliyuncs.com")) {
                    // 如果是阿里云OSS的视频URL，添加截图参数
                    val separator = if (videoUrl.contains("?")) "&" else "?"
                    "$videoUrl${separator}x-oss-process=video/snapshot,t_0,f_jpg"
                } else {
                    null
                }
            } else {
                null
            }

            if (coverUrl != null) {
                // 先显示加载动画
                videoCover.setImageResource(R.drawable.ic_loading_spinner)
                
                Glide.with(itemView.context)
                    .load(coverUrl)
                    .apply(RequestOptions()
                        .placeholder(R.drawable.ic_loading_spinner)
                        .error(R.drawable.ic_video_placeholder)
                        .centerCrop()
                    )
                    .into(videoCover)
            } else {
                videoCover.setImageResource(R.drawable.ic_video_placeholder)
            }

            // 设置点赞数
            likeCount.text = formatCount(video.likeCount)

            // 设置时长
            duration.text = formatDuration(video.duration)

            // 处理审核状态和限流等级
            handleStatusLabels(video)

            // 点击事件
            itemView.setOnClickListener {
                onVideoClick?.invoke(video)
            }

            // 长按事件（仅在回调非空时才设置，否则长按不会消费触摸，短按才能正常工作）
            if (onVideoLongClick != null) {
                itemView.setOnLongClickListener {
                    onVideoLongClick.invoke(video)
                    true
                }
            }
        }

        private fun handleStatusLabels(video: VideoItem) {
            var hasStatusLabel = false

            // 处理审核状态 (0-待审核, 1-审核中, 2-通过, 3-拒绝)
            when (video.auditStatus) {
                0, 1 -> {  // 待审核或审核中
                    pendingAuditLabel.visibility = View.VISIBLE
                    pendingAuditLabel.text = if (video.auditStatus == 0) "待审核" else "审核中"
                    pendingAuditLabel.setBackgroundResource(android.R.color.holo_orange_light)
                    hasStatusLabel = true
                }
                3 -> {  // 审核拒绝
                    pendingAuditLabel.visibility = View.VISIBLE
                    pendingAuditLabel.text = "审核拒绝"
                    pendingAuditLabel.setBackgroundResource(android.R.color.holo_red_light)
                    hasStatusLabel = true
                }
                else -> {
                    pendingAuditLabel.visibility = View.GONE
                }
            }

            // 处理限流等级 (1.0-10.0, 超过5.0表示限流)
            val rateLimit = video.rateLimitLevel ?: 1.0
            if (rateLimit > 5.0) {
                rateLimitLabel.visibility = View.VISIBLE
                rateLimitLabel.text = "限流${rateLimit.toInt()}级"
                hasStatusLabel = true
            } else {
                rateLimitLabel.visibility = View.GONE
            }

            // 根据是否有状态标签显示容器
            statusLabelContainer.visibility = if (hasStatusLabel) View.VISIBLE else View.GONE
        }

        /**
         * 格式化数字（千/万）
         */
        private fun formatCount(count: Long): String {
            return NumberFormatter.formatCount(count)
        }

        /**
         * 格式化时长（秒转为 MM:SS）
         * 数据库中duration单位是秒
         */
        private fun formatDuration(durationSec: Long): String {
            val minutes = durationSec / 60
            val seconds = durationSec % 60
            return String.format("%02d:%02d", minutes, seconds)
        }
    }
}
