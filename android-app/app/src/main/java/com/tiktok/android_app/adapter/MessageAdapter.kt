package com.tiktok.android_app.adapter

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.tiktok.android_app.VideoPlayActivity
import com.tiktok.android_app.model.Message
import com.tiktok.android_app.R
import com.tiktok.android_app.utils.ImageLoader
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * 简单的消息适配器，支持左右气泡（发送/接收）
 * 注释使用中文，便于维护。
 */
class MessageAdapter(
    private val messages: MutableList<Message>,
    private val currentUserId: Long,
    // 根据 userId 提供头像 URL（可选）
    private val avatarProvider: (Long) -> String? = { null },
    // 头像点击回调（可选）
    private val onAvatarClick: ((Long) -> Unit)? = null,
    // 发送者名称提供者（用于视频分享卡片显示发送者）
    private val senderNameProvider: ((Long) -> String?)? = null,
    // 视频信息刷新回调（用于定时更新点赞数和视频状态）
    private val onVideoInfoRefresh: ((Long, (VideoRefreshInfo) -> Unit) -> Unit)? = null
) : RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

    private val gson = Gson()

    // 缓存视频刷新信息
    private val videoRefreshInfoCache = mutableMapOf<Long, VideoRefreshInfo>()

    /**
     * 视频刷新信息数据类
     */
    data class VideoRefreshInfo(
        val likeCount: Int,
        val status: Int          // 视频状态: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除
    ) {
        fun isPlayable(): Boolean {
            // 只有已完成状态(2)才能播放
            return status == 2
        }
    }

    /**
     * 刷新指定位置的视频信息
     */
    fun refreshVideoInfo(position: Int) {
        if (position < 0 || position >= messages.size) return
        val msg = messages[position]
        if (msg.messageType != MESSAGE_TYPE_VIDEO_SHARE) return

        try {
            val jsonContent = gson.fromJson(msg.content, JsonObject::class.java)
            val videoId = jsonContent?.get("videoId")?.asLong ?: return

            android.util.Log.d("MessageAdapter", "refreshVideoInfo called for videoId: $videoId, position: $position")

            if (onVideoInfoRefresh == null) {
                android.util.Log.w("MessageAdapter", "onVideoInfoRefresh is null!")
                return
            }

            onVideoInfoRefresh.invoke(videoId) { info ->
                android.util.Log.d("MessageAdapter", "Video $videoId refreshed: likeCount=${info.likeCount}, status=${info.status}, isPlayable=${info.isPlayable()}")
                videoRefreshInfoCache[videoId] = info
                notifyItemChanged(position, PAYLOAD_VIDEO_INFO_UPDATE)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 刷新所有视频分享消息
     */
    fun refreshAllVideoShares() {
        messages.forEachIndexed { index, msg ->
            if (msg.messageType == MESSAGE_TYPE_VIDEO_SHARE) {
                refreshVideoInfo(index)
            }
        }
    }

    /**
     * 直接更新视频信息缓存（用于批量查询后更新）
     */
    fun updateVideoRefreshInfo(videoId: Long, info: VideoRefreshInfo) {
        videoRefreshInfoCache[videoId] = info
        // 找到所有使用该videoId的消息并刷新
        messages.forEachIndexed { index, msg ->
            if (msg.messageType == MESSAGE_TYPE_VIDEO_SHARE) {
                try {
                    val jsonContent = gson.fromJson(msg.content, JsonObject::class.java)
                    val msgVideoId = jsonContent?.get("videoId")?.asLong
                    if (msgVideoId == videoId) {
                        notifyItemChanged(index, PAYLOAD_VIDEO_INFO_UPDATE)
                    }
                } catch (e: Exception) {
                    // ignore
                }
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_SENT = 1
        private const val VIEW_TYPE_RECEIVED = 2
        private const val VIEW_TYPE_SYSTEM = 3
        private const val MESSAGE_TYPE_VIDEO_SHARE = 3  // 视频分享消息类型
        private const val PAYLOAD_VIDEO_INFO_UPDATE = "video_info_update"
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val layoutRes = when (viewType) {
            VIEW_TYPE_SENT -> R.layout.item_message_sent
            VIEW_TYPE_RECEIVED -> R.layout.item_message_received
            VIEW_TYPE_SYSTEM -> R.layout.item_message_system
            else -> R.layout.item_message_sent
        }

        val view = try {
            LayoutInflater.from(parent.context).inflate(layoutRes, parent, false)
        } catch (e: Exception) {
            LayoutInflater.from(parent.context).inflate(R.layout.item_message_sent, parent, false)
        }

        return MessageViewHolder(view)
    }

    override fun getItemCount(): Int = messages.size

    override fun getItemViewType(position: Int): Int {
        val msg = messages[position]
        return when {
            msg.messageType == 99 -> VIEW_TYPE_SYSTEM
            msg.senderId == currentUserId -> VIEW_TYPE_SENT
            else -> VIEW_TYPE_RECEIVED
        }
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.contains(PAYLOAD_VIDEO_INFO_UPDATE)) {
            // 只刷新视频信息（点赞数、状态）
            val msg = messages[position]
            if (msg.messageType == MESSAGE_TYPE_VIDEO_SHARE) {
                updateVideoShareInfo(holder, msg)
                return
            }
        }
        // 完整绑定
        onBindViewHolder(holder, position)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val msg = messages[position]
        val viewType = getItemViewType(position)

        // 处理视频分享消息
        if (msg.messageType == MESSAGE_TYPE_VIDEO_SHARE) {
            bindVideoShareMessage(holder, msg, position)
            return
        }

        // 普通文本消息：AI 思考中时隐藏气泡、显示 loading；有回复时隐藏 loading、显示气泡
        val isAiThinking = viewType == VIEW_TYPE_RECEIVED && msg.senderId == 0L && msg.content.isEmpty()
        val tv = holder.textView
        if (isAiThinking) {
            holder.ivAiLoading?.let { loading ->
                loading.visibility = View.VISIBLE
                Glide.with(loading.context)
                    .load(R.raw.loading)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(loading)
            }
            tv.visibility = View.GONE
            holder.videoShareLayout?.visibility = View.GONE
        } else {
            holder.ivAiLoading?.visibility = View.GONE
            tv.text = msg.content
            tv.visibility = View.VISIBLE
            holder.videoShareLayout?.visibility = View.GONE
        }

        // 普通消息还要显示头像
        if (viewType != VIEW_TYPE_SYSTEM) {
            holder.avatarImageView?.let { iv ->
                // senderId == 0L 表示 AI 消息，加载 GIF 动图
                if (msg.senderId == 0L) {
                    Glide.with(iv.context)
                        .load(R.raw.ai_photo)
                        .apply(RequestOptions().centerCrop())
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .into(iv)
                } else {
                    val avatarUrl = avatarProvider(msg.senderId) ?: ""
                    ImageLoader.loadCircleImageFromCacheFirst(iv.context, avatarUrl, iv)
                }

                onAvatarClick?.let { callback ->
                    iv.setOnClickListener {
                        callback(msg.senderId)
                    }
                }
            }
        }

        // 时间头显示逻辑
        bindTimeHeader(holder, msg, position)
    }

    /**
     * 绑定视频分享消息
     */
    private fun bindVideoShareMessage(holder: MessageViewHolder, msg: Message, position: Int) {
        // 隐藏普通文本，显示视频分享卡片
        holder.textView.visibility = View.GONE
        holder.videoShareLayout?.visibility = View.VISIBLE

        try {
            // 解析JSON内容
            val jsonContent = gson.fromJson(msg.content, JsonObject::class.java)
            val videoId = jsonContent?.get("videoId")?.asLong ?: 0L
            val videoUrl = jsonContent?.get("videoUrl")?.asString ?: ""
            val videoCover = jsonContent?.get("videoCover")?.asString ?: ""
            val likeCount = jsonContent?.get("likeCount")?.asInt ?: 0
            val duration = jsonContent?.get("duration")?.asInt ?: 0

            // 获取缓存的刷新信息（如果有）
            val refreshInfo = videoRefreshInfoCache[videoId]
            val displayLikeCount = refreshInfo?.likeCount ?: likeCount
            val isPlayable = refreshInfo?.isPlayable() ?: true

            // 生成封面URL：优先使用cover字段，否则使用视频URL生成截图
            val coverUrl = if (!videoCover.isNullOrBlank()) {
                videoCover
            } else if (!videoUrl.isNullOrBlank()) {
                generateVideoSnapshot(videoUrl)
            } else {
                null
            }

            // 加载视频封面
            if (coverUrl != null && holder.ivVideoCover != null) {
                val context = holder.ivVideoCover.context
                // 使用Glide加载截图
                Glide.with(context)
                    .load(coverUrl)
                    .apply(RequestOptions()
                        .placeholder(R.drawable.ic_video_placeholder)
                        .error(R.drawable.ic_video_placeholder)
                        .centerCrop())
                    .into(holder.ivVideoCover)
            } else {
                holder.ivVideoCover?.setImageResource(R.drawable.ic_video_placeholder)
            }

            // 设置点赞数
            holder.tvLikeCount?.text = formatCount(displayLikeCount)

            // 设置时长
            holder.tvDuration?.text = formatDuration(duration)

            // 设置视频无法播放状态
            holder.tvVideoUnavailable?.visibility = if (isPlayable) View.GONE else View.VISIBLE

            // 禁止点击无法播放的视频
            holder.videoShareLayout?.isClickable = isPlayable
            holder.videoShareLayout?.isFocusable = isPlayable

            // 点击卡片跳转到视频播放页面
            val context = holder.itemView.context
            holder.videoShareLayout?.setOnClickListener {
                if (!isPlayable) {
                    // 视频不可播放，不做操作
                    return@setOnClickListener
                }
                // 传递视频ID数组（单个视频）和视频URL给播放页面
                val intent = Intent(context, VideoPlayActivity::class.java).apply {
                    putExtra("video_id", videoId)
                    putExtra(VideoPlayActivity.EXTRA_VIDEO_IDS, longArrayOf(videoId))
                    putExtra(VideoPlayActivity.EXTRA_CURRENT_POSITION, 0)
                    // 传递视频URL用于直接播放
                    if (videoUrl.isNotBlank()) {
                        putExtra("video_url", videoUrl)
                    }
                }
                context.startActivity(intent)
            }

        } catch (e: Exception) {
            e.printStackTrace()
            // 解析失败，隐藏卡片，显示原始内容
            holder.videoShareLayout?.visibility = View.GONE
            holder.textView.visibility = View.VISIBLE
            holder.textView.text = msg.content
        }

        // 显示头像
        holder.avatarImageView?.let { iv ->
            // senderId == 0L 表示 AI 消息，加载 GIF 动图
            if (msg.senderId == 0L) {
                Glide.with(iv.context)
                    .load(R.raw.ai)
                    .apply(RequestOptions().centerCrop())
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(iv)
            } else {
                val avatarUrl = avatarProvider(msg.senderId) ?: ""
                ImageLoader.loadCircleImageFromCacheFirst(iv.context, avatarUrl, iv)
            }

            onAvatarClick?.let { callback ->
                iv.setOnClickListener {
                    callback(msg.senderId)
                }
            }
        }

        // 时间头
        bindTimeHeader(holder, msg, position)
    }

    /**
     * 更新视频分享信息（用于局部刷新）
     */
    private fun updateVideoShareInfo(holder: MessageViewHolder, msg: Message) {
        try {
            val jsonContent = gson.fromJson(msg.content, JsonObject::class.java)
            val videoId = jsonContent?.get("videoId")?.asLong ?: 0L
            val likeCount = jsonContent?.get("likeCount")?.asInt ?: 0

            // 获取缓存的刷新信息
            val refreshInfo = videoRefreshInfoCache[videoId]
            val displayLikeCount = refreshInfo?.likeCount ?: likeCount
            val isPlayable = refreshInfo?.isPlayable() ?: true

            // 更新点赞数
            holder.tvLikeCount?.text = formatCount(displayLikeCount)

            // 更新视频无法播放状态
            holder.tvVideoUnavailable?.visibility = if (isPlayable) View.GONE else View.VISIBLE

            // 禁止点击无法播放的视频
            holder.videoShareLayout?.isClickable = isPlayable
            holder.videoShareLayout?.isFocusable = isPlayable
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 格式化数字（千位以上显示w）
     */
    private fun formatCount(count: Int): String {
        return when {
            count >= 10000 -> String.format("%.1fw", count / 10000.0)
            count >= 1000 -> String.format("%.1fk", count / 1000.0)
            else -> count.toString()
        }
    }

    /**
     * 格式化时长（秒转为mm:ss）
     */
    private fun formatDuration(seconds: Int): String {
        val minutes = seconds / 60
        val secs = seconds % 60
        return String.format("%02d:%02d", minutes, secs)
    }

    /**
     * 通过视频URL生成截图URL（阿里云OSS）
     */
    private fun generateVideoSnapshot(videoUrl: String): String {
        val separator = if (videoUrl.contains("?")) "&" else "?"
        return "$videoUrl$separator=x-oss-process=video/snapshot,t_0,f_jpg"
    }

    /**
     * 绑定时间头
     */
    private fun bindTimeHeader(holder: MessageViewHolder, msg: Message, position: Int) {
        try {
            val showTime = shouldShowTimeForPosition(position)
            if (showTime) {
                val formatted = formatMessageTime(msg.createdAt)
                holder.timeTextView?.visibility = View.VISIBLE
                holder.timeTextView?.text = formatted
            } else {
                holder.timeTextView?.visibility = View.GONE
                holder.timeTextView?.text = ""
            }
        } catch (_: Exception) {
            holder.timeTextView?.visibility = View.GONE
        }
    }

    fun addMessage(message: Message) {
        synchronized(messages) {
            messages.add(message)
        }
        notifyItemInserted(messages.size - 1)
    }

    fun removeSystemMessages() {
        synchronized(messages) {
            messages.removeAll { it.messageType == 99 }
        }
    }

    class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val textView: TextView = itemView.findViewById(R.id.tvMessageText)
            ?: itemView.findViewById(R.id.tvMessage)
            ?: throw IllegalStateException("TextView not found in layout")

        val avatarImageView: ImageView? = try {
            itemView.findViewById(R.id.ivAvatar)
        } catch (e: Exception) {
            null
        }

        val timeTextView: TextView? = try {
            itemView.findViewById(R.id.tvMessageTime)
        } catch (e: Exception) {
            null
        }

        // 视频分享卡片组件
        val videoShareLayout: FrameLayout? = try {
            itemView.findViewById(R.id.layoutVideoShare)
        } catch (e: Exception) {
            null
        }

        val ivVideoCover: ImageView? = try {
            itemView.findViewById(R.id.ivVideoCover)
        } catch (e: Exception) {
            null
        }

        val tvLikeCount: TextView? = try {
            itemView.findViewById(R.id.tvLikeCount)
        } catch (e: Exception) {
            null
        }

        val tvDuration: TextView? = try {
            itemView.findViewById(R.id.tvDuration)
        } catch (e: Exception) {
            null
        }

        // 视频无法播放提示
        val tvVideoUnavailable: TextView? = try {
            itemView.findViewById(R.id.tvVideoUnavailable)
        } catch (e: Exception) {
            null
        }

        // AI 思考中 loading 动图（仅 item_message_received 有）
        val ivAiLoading: ImageView? = try {
            itemView.findViewById(R.id.ivAiLoading)
        } catch (e: Exception) {
            null
        }
    }
    
    // Helper: 判断是否需要在 position 处显示时间头
    private fun shouldShowTimeForPosition(position: Int): Boolean {
        if (position < 0 || position >= messages.size) return false
        if (position == 0) return true
        val curr = messages[position]
        val prev = messages[position - 1]
        val currMillis = parseIsoToMillis(curr.createdAt) ?: return true
        val prevMillis = parseIsoToMillis(prev.createdAt) ?: return true
        val diff = currMillis - prevMillis
        return diff >= TimeUnit.MINUTES.toMillis(5)
    }

    // Helper: 格式化消息时间，规则：当天 -> HH:mm；一周内 -> 星期X HH:mm；否则 -> yyyy-MM-dd HH:mm
    private fun formatMessageTime(iso: String): String {
        val millis = parseIsoToMillis(iso) ?: return ""
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis

        val now = Calendar.getInstance()

        val sdfTime = SimpleDateFormat("HH:mm", Locale.getDefault())
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        // 同一天
        if (cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)) {
            return sdfTime.format(Date(millis))
        }

        // 一周以内（与当前时间差小于7天）
        val weekAgo = now.timeInMillis - TimeUnit.DAYS.toMillis(7)
        if (millis >= weekAgo) {
            val weekdayNames = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
            val weekday = weekdayNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
            return "$weekday ${sdfTime.format(Date(millis))}"
        }

        // 更早的日期
        return "${sdfDate.format(Date(millis))} ${sdfTime.format(Date(millis))}"
    }

    // Helper: 尝试解析多种 ISO 时间格式为毫秒
    private fun parseIsoToMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return try {
            // 尝试多种常见的 ISO / 时间格式（有无毫秒、有无时区 Z）
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.getDefault())
                    // 当 pattern 包含 'Z' 时按 UTC 解析，否则使用默认时区（服务器可能返回本地时间）
                    if (p.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                    val dt = sdf.parse(iso)
                    if (dt != null) return dt.time
                } catch (_: Exception) {
                    // continue
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
}

