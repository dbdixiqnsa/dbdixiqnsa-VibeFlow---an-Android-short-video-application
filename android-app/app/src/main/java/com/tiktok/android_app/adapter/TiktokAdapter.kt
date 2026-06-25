package com.tiktok.android_app.adapter

import android.animation.ValueAnimator
import android.content.ContentValues.TAG
import android.content.Context
import android.content.res.ColorStateList
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.media3.common.util.UnstableApi
import com.tiktok.android_app.R
import com.tiktok.android_app.MainActivity
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.widget.ExoVideoView
import com.tiktok.android_app.manager.VideoCachePreloadManager
import com.tiktok.android_app.utils.BehaviorReporter
import com.tiktok.android_app.utils.NumberFormatter
import com.bumptech.glide.Glide
import com.tiktok.android_app.adapter.TiktokAdapter.Companion.PAYLOAD_COMMENT_COUNT
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.ApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * TikTok风格的ViewPager2适配器
 * 支持视频预加载和缓存
 */
@UnstableApi
class TiktokAdapter(
    private val context: Context,
    private val videoList: MutableList<Video>,
    private val onCommentClickCallback: (Video) -> Unit,
    private val onAvatarClickCallback: ((Video) -> Unit)? = null,
    private val onShareClickCallback: ((Video) -> Unit)? = null,
    private val onLoginRequiredCallback: (() -> Unit)? = null,
    private val onReportClickCallback: ((Video) -> Unit)? = null
) : RecyclerView.Adapter<TiktokAdapter.TiktokViewHolder>() {

    // 防抖：记录每个视频的最后操作时间（毫秒）
    private val lastLikeTime = mutableMapOf<Long, Long>()
    private val lastFavoriteTime = mutableMapOf<Long, Long>()
    // 防抖时间窗口（毫秒）
    private val debounceInterval = 500L

    private val screenHeight: Int
    private val screenWidth: Int
    private val favoriteDefaultColor by lazy { ContextCompat.getColor(context, R.color.favorite_default) }
    private val favoriteActiveColor by lazy { ContextCompat.getColor(context, R.color.favorite_active) }

    init {
        val displayMetrics = context.resources.displayMetrics
        screenHeight = displayMetrics.heightPixels
        screenWidth = displayMetrics.widthPixels
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TiktokViewHolder {
        val itemView = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_video, parent, false)
        return TiktokViewHolder(itemView)
    }

    override fun onBindViewHolder(holder: TiktokViewHolder, position: Int) {
        val video = videoList[position]
        
        // 设置用户信息
        setupUserInfo(holder, video)
        
        // 设置操作按钮数据和点击事件
        updateLikeButton(holder, video)
        updateCommentButton(holder, video)
        updateFavoriteButton(holder, video)
        updateShareButton(holder, video)
        
        holder.btnLike.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                onLikeClick(current)
                // 上报点赞行为
                BehaviorReporter.reportLike(current.videoId)
            }
        }
        holder.btnComment.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                playActionButtonTapAnimation(holder.btnComment)
                onCommentClick(current)
            }
        }
        holder.btnFavorite.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                playActionButtonTapAnimation(holder.btnFavorite)
                onFavoriteClick(current)
                // 上报收藏行为
                BehaviorReporter.reportCollect(current.videoId)
            }
        }
        holder.btnShare.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                playActionButtonTapAnimation(holder.btnShare)
                onShareClick(current)
            }
        }
        holder.btnFollow.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                onFollowClick(current)
            }
        }

        // 设置举报按钮点击事件
        holder.musicDisc.setOnClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                onReportClickCallback?.invoke(current)
            }
        }
        
        // 设置展开按钮点击事件
        holder.expandButton.setOnClickListener { onExpandClick(holder, video) }
        
        // 视频标题设置（如果需要的话）
        holder.currentPosition = position
        
        // 延迟设置视频数据，避免同时创建太多播放器
        holder.itemView.post {
            holder.videoView.setVideoData(video)
            // 不自动播放，等待MainActivity明确调用start()
        }
        
        // 设置触摸事件处理双击（使用和左右侧触摸区相同的逻辑）
        // 消费所有触摸事件，防止ExoVideoView的默认点击行为干扰
        holder.videoView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // 记录触摸开始时间
                    (context as? MainActivity)?.recordVideoTouchDown(event)
                    Log.d("VideoTouch", "ACTION_DOWN processed")
                    true // 消费事件
                }
                MotionEvent.ACTION_UP -> {
                    // 处理可能的双击
                    val isDoubleTap = (context as? MainActivity)?.handleVideoTouchUp() ?: false
                    Log.d("VideoTouch", "ACTION_UP processed, isDoubleTap: $isDoubleTap")
                    true // 总是消费事件，我们自己处理单击逻辑
                }
                else -> true // 消费所有事件
            }
        }

        // 设置长按事件处理举报
        holder.videoView.setOnLongClickListener {
            resolveVideoForHolder(holder)?.let { current ->
                onReportClickCallback?.invoke(current)
            }
            true
        }
    }

    override fun onBindViewHolder(holder: TiktokViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) {
            // 如果没有payload，使用默认的绑定方法
            onBindViewHolder(holder, position)
        } else {
            // 处理payload更新
            val video = videoList[position]
            for (payload in payloads) {
                when (payload) {
                    "like_update" -> {
                        // 只更新点赞相关的UI
                        updateLikeButton(holder, video)
                    }
                    "favorite_update" -> {
                        updateFavoriteButton(holder, video)
                    }
                    "follow_update" -> {
                        // 只更新关注相关的UI
                        setupUserInfo(holder, video)
                    }
                    PAYLOAD_COMMENT_COUNT -> {
                        // 只更新评论数
                        updateCommentButton(holder, video)
                    }
                    PAYLOAD_UPDATE_STATS -> {
                        // 更新所有统计数据
                        updateLikeButton(holder, video)
                        updateCommentButton(holder, video)
                        updateFavoriteButton(holder, video)
                        updateShareButton(holder, video)
                    }
                }
            }
        }
    }

    override fun onViewDetachedFromWindow(holder: TiktokViewHolder) {
        super.onViewDetachedFromWindow(holder)

        // 重置所有动画状态
        resetLikeVisualState(holder)

        val video = videoList[holder.currentPosition]
        // 取消预加载
        VideoCachePreloadManager.getInstance(context)
            .removePreloadTask(video.videoUrl ?: "")
    }

    override fun getItemCount(): Int = videoList.size

    /**
     * 添加视频
     */
    fun addVideos(videos: List<Video>) {
        val startPosition = videoList.size
        videoList.addAll(videos)
        notifyItemRangeInserted(startPosition, videos.size)
    }

    /**
     * 在指定位置插入视频
     */
    fun insertVideo(position: Int, video: Video) {
        videoList.add(position, video)
        notifyItemInserted(position)
    }

    /**
     * 播放指定位置的视频
     */
    fun playVideo(position: Int) {
        if (position >= 0 && position < videoList.size) {
            val video = videoList[position]
            Log.d("TiktokAdapter", "播放视频: position=$position, videoUrl=${video.videoUrl}")
            
            // 设置视频数据并开始播放
            // 这里需要在MainActivity中通过ViewHolder来调用
        }
    }
    
    /**
     * 获取视频列表
     */
    fun getVideos(): List<Video> = videoList

    /**
     * 更新指定位置的视频统计数据
     */
    fun updateVideoStats(position: Int, video: Video) {
        if (position < 0 || position >= videoList.size) return
        videoList[position] = video
        // 通知更新UI
        notifyItemChanged(position, PAYLOAD_UPDATE_STATS)
    }

    /**
     * 移除指定位置的视频
     * @param position 要移除的视频位置
     */
    fun removeVideo(position: Int) {
        if (position < 0 || position >= videoList.size) return
        videoList.removeAt(position)
        notifyItemRemoved(position)
    }

    /**
     * 根据视频ID移除视频
     * @param videoId 要移除的视频ID
     * @return true 如果找到并移除了视频
     */
    fun removeVideoById(videoId: Long): Boolean {
        val position = videoList.indexOfFirst { it.videoId == videoId }
        if (position >= 0) {
            videoList.removeAt(position)
            notifyItemRemoved(position)
            return true
        }
        return false
    }

    companion object {
        private const val PAYLOAD_COMMENT_COUNT = "comment_count"
        private const val PAYLOAD_UPDATE_STATS = "update_stats"
    }

    // 双击爱心动画方法已移除，使用统一的点赞逻辑
    private fun setupUserInfo(holder: TiktokViewHolder, video: Video) {
        val author = video.author ?: return
        
        // 设置用户头像
        com.tiktok.android_app.utils.ImageLoader.loadImage(
            holder.userAvatar.context,
            author.avatar ?: "",
            holder.userAvatar
        )
        
        // 设置头像点击事件，跳转到用户主页
        holder.userAvatar.setOnClickListener {
            onAvatarClickCallback?.invoke(video)
        }
        
        // 设置用户名
        holder.userName.text = "@${author.nickname}"
        
        // 设置关注按钮
        updateFollowButton(holder, video)
        
        // 设置视频描述和展开功能
        setupDescriptionWithExpand(holder, video)
    }
    
    /**
     * 更新关注按钮
     */
    private fun updateFollowButton(holder: TiktokViewHolder, video: Video) {
        val author = video.author ?: run {
            holder.btnFollow.visibility = android.view.View.GONE
            return
        }
        if (author.isFollowed) {
            // 已关注用户，隐藏关注按钮
            holder.btnFollow.visibility = android.view.View.GONE
        } else {
            // 未关注用户，显示关注按钮
            holder.btnFollow.visibility = android.view.View.VISIBLE
            holder.btnFollow.setImageResource(R.drawable.ic_follow_plus)
        }
    }
    
    /**
     * 设置视频描述和展开功能
     */
    private fun setupDescriptionWithExpand(holder: TiktokViewHolder, video: Video) {
        // 构建完整的文本：描述 + 标签
        val descriptionText = video.description
        // tags 已经是 List<String> 类型
        val tagsList = video.tags
        val tagsText = if (tagsList.isNotEmpty()) tagsList.joinToString("") { "#$it" } else ""
        val fullText = descriptionText + tagsText

        // 使用 SpannableString 来设置标签颜色
        val spannable = android.text.SpannableString(fullText)

        // 如果有描述，设置描述文本颜色为白色
        if (descriptionText.isNotEmpty()) {
            spannable.setSpan(
                android.text.style.ForegroundColorSpan(android.graphics.Color.WHITE),
                0,
                descriptionText.length,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        // 如果有标签，设置标签颜色为橙红色
        if (tagsText.isNotEmpty()) {
            val tagsStart = descriptionText.length
            spannable.setSpan(
                android.text.style.ForegroundColorSpan(0xFFFF6600.toInt()), // 橙红色
                tagsStart,
                fullText.length,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        holder.videoDescription.text = spannable

        // 重置展开状态
        holder.isExpanded = false

        // 检查文本是否需要展开功能
        holder.videoDescription.post {
            val lineCount = holder.videoDescription.lineCount
            if (lineCount > 2) {
                // 文本超过2行，显示展开按钮
                holder.expandButton.visibility = View.VISIBLE
                updateExpandButton(holder)
            } else {
                // 文本不超过2行，隐藏展开按钮
                holder.expandButton.visibility = View.GONE
            }
        }
    }
    
    /**
     * 展开按钮点击事件
     */
    @Suppress("UNUSED_PARAMETER")
    private fun onExpandClick(holder: TiktokViewHolder, video: Video) {
        holder.isExpanded = !holder.isExpanded
        
        if (holder.isExpanded) {
            // 展开：显示完整文本
            holder.videoDescription.maxLines = Integer.MAX_VALUE
            holder.videoDescription.ellipsize = null
        } else {
            // 收起：限制为2行
            holder.videoDescription.maxLines = 2
            holder.videoDescription.ellipsize = android.text.TextUtils.TruncateAt.END
        }
        
        updateExpandButton(holder)
    }
    
    /**
     * 更新展开按钮的显示状态
     */
    private fun updateExpandButton(holder: TiktokViewHolder) {
        if (holder.isExpanded) {
            holder.expandText.text = "收起"
            holder.expandIcon.setImageResource(R.drawable.ic_expand_less)
        } else {
            holder.expandText.text = "展开"
            holder.expandIcon.setImageResource(R.drawable.ic_expand_more)
        }
    }
    
    /**
     * 开始音乐碟片旋转动画
     */
    private fun startMusicDiscAnimation(holder: TiktokViewHolder) {
        val rotation = holder.musicDisc.rotation
        holder.musicDisc.animate()
            .rotation(rotation + 360f)
            .setDuration(5000) // 5秒一圈
            .setInterpolator(android.view.animation.LinearInterpolator()) // 匀速旋转
            .withEndAction {
                startMusicDiscAnimation(holder)
            }
            .start()
    }
    
    /**
     * 更新点赞按钮
     */
    private fun updateLikeButton(holder: TiktokViewHolder, video: Video) {
        val previousVideoId = holder.btnLike.getTag(R.id.tag_like_video_id) as? Long
        val previousIsLiked = holder.btnLike.getTag(R.id.tag_like_state) as? Boolean
        val isSameVideo = previousVideoId == video.videoId

        holder.tvLikeCount.text = NumberFormatter.formatCount(video.likeCount)
        holder.btnLike.setImageResource(
            if (video.isLiked) R.drawable.ic_like_filled else R.drawable.ic_like_outline
        )
        holder.btnLike.setTag(R.id.tag_like_video_id, video.videoId)
        holder.btnLike.setTag(R.id.tag_like_state, video.isLiked)

        if (!isSameVideo || previousIsLiked == null) {
            resetLikeVisualState(holder)
            return
        }

        if (previousIsLiked != video.isLiked) {
            if (video.isLiked) {
                playLikeActivateAnimation(holder)
            } else {
                playLikeDeactivateAnimation(holder)
            }
        } else {
            resetLikeVisualState(holder)
        }
    }
    
    /**
     * 更新评论按钮
     */
    private fun updateCommentButton(holder: TiktokViewHolder, video: Video) {
        holder.tvCommentCount.text = NumberFormatter.formatCount(video.commentCount)
    }

    /**
     * 更新收藏按钮
     */
    private fun updateFavoriteButton(holder: TiktokViewHolder, video: Video) {
        val previousVideoId = holder.btnFavorite.getTag(R.id.tag_favorite_video_id) as? Long
        val previousState = holder.btnFavorite.getTag(R.id.tag_favorite_state) as? Boolean
        val isSameVideo = previousVideoId == video.videoId

        holder.tvFavoriteCount.text = NumberFormatter.formatCount(video.favoriteCount)
        holder.btnFavorite.setTag(R.id.tag_favorite_video_id, video.videoId)
        holder.btnFavorite.setTag(R.id.tag_favorite_state, video.isFavorited)

        applyFavoriteTint(holder, if (video.isFavorited) favoriteActiveColor else favoriteDefaultColor)
        holder.btnFavorite.alpha = if (video.isFavorited) 1f else 0.9f

        if (!isSameVideo || previousState == null) {
            resetFavoriteVisualState(holder, video.isFavorited)
            return
        }

        if (previousState != video.isFavorited) {
            if (video.isFavorited) {
                playFavoriteActivateAnimation(holder)
            } else {
                playFavoriteDeactivateAnimation(holder)
            }
        } else {
            resetFavoriteVisualState(holder, video.isFavorited)
        }
    }
    
    /**
     * 更新分享按钮
     */
    private fun updateShareButton(holder: TiktokViewHolder, video: Video) {
        holder.tvShareCount.text = NumberFormatter.formatCount(video.shareCount)
    }
    
    /**
     * 点赞点击（公开方法供外部调用）
     */
    fun performLikeClick(video: Video) {
        onLikeClick(video)
    }

    /**
     * 更新评论数（公开方法供外部调用）
     */
    fun updateCommentCount(videoId: Long, commentCount: Long) {
        val position = videoList.indexOfFirst { it.videoId == videoId }
        if (position >= 0) {
            videoList[position].commentCount = commentCount
            notifyItemChanged(position, PAYLOAD_COMMENT_COUNT)
        }
    }

    // 双击爱心动画方法已移除，使用统一的点赞逻辑

    /**
     * 重新播放点赞动画（用于已点赞视频的双击）
     */
    fun replayLikeAnimation(holder: TiktokViewHolder) {
        playLikeActivateAnimation(holder)
    }

    /**
     * 切换视频播放/暂停状态
     */
    fun toggleVideoPlayback(holder: TiktokViewHolder) {
        holder.videoView.handleVideoTap()
    }

    /**
     * 暂停所有视频播放器
     * @param recyclerView RecyclerView 引用，用于获取 ViewHolder
     */
    fun pauseAllVideos(recyclerView: RecyclerView) {
        try {
            for (i in 0 until recyclerView.childCount) {
                try {
                    val itemView = recyclerView.getChildAt(i)
                    val holder = itemView.tag as? TiktokViewHolder
                    holder?.videoView?.pause()
                } catch (e: Exception) {
                    Log.w(TAG, "暂停位置 $i 的视频失败: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "暂停所有视频失败: ${e.message}")
        }
    }

    /**
     * 点赞点击
     */
    private fun onLikeClick(video: Video) {
        // 时间窗口防抖检查：500ms内只能点击一次
        val currentTime = System.currentTimeMillis()
        val lastTime = lastLikeTime[video.videoId] ?: 0L
        if (currentTime - lastTime < debounceInterval) {
            Log.d("TiktokAdapter", "Like debounced, ignoring click within $debounceInterval ms")
            return
        }
        // 更新最后点击时间
        lastLikeTime[video.videoId] = currentTime

        // 检查登录状态
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            Log.w("TiktokAdapter", "User not logged in, cannot like video")
            // 显示提示（如果有回调的话）
            onLoginRequiredCallback?.invoke()
            return
        }

        // 先本地更新数据
        val newLikeCount = if (video.isLiked) {
            (video.likeCount - 1).coerceAtLeast(0)
        } else {
            video.likeCount + 1
        }

        val newIsLiked = !video.isLiked

        // 立即更新本地数据
        val position = videoList.indexOfFirst { it.videoId == video.videoId }
        if (position != -1) {
            videoList[position].likeCount = newLikeCount
            videoList[position].isLiked = newIsLiked
            notifyItemChanged(position, "like_update")
        }

        // 调用后端API更新点赞状态
        sendLikeRequest(video.videoId, newIsLiked)
    }

    /**
     * 发送点赞请求到后端
     */
    private fun sendLikeRequest(videoId: Long, isLiked: Boolean) {
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            Log.w("TiktokAdapter", "User not logged in, cannot like video")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val apiService = ApiClient.createService(VideoApiService::class.java)
                val response = apiService.likeVideo(videoId, userId)
                if (!response.isSuccessful) {
                    Log.e("TiktokAdapter", "Like API failed: ${response.code()}")
                } else {
                    val body = response.body()
                    if (body?.code == 200) {
                        Log.d("TiktokAdapter", "Like successful: isLiked=$isLiked")
                    } else {
                        Log.e("TiktokAdapter", "Like API error: ${body?.message}")
                    }
                }
            } catch (e: Exception) {
                Log.e("TiktokAdapter", "Like API error", e)
            }
        }
    }
    
    /**
     * 评论点击
     */
    private fun onCommentClick(video: Video) {
        // 通过回调通知外部处理评论点击
        onCommentClickCallback(video)
    }

    /**
     * 收藏点击
     */
    private fun onFavoriteClick(video: Video) {
        // 时间窗口防抖检查：500ms内只能点击一次
        val currentTime = System.currentTimeMillis()
        val lastTime = lastFavoriteTime[video.videoId] ?: 0L
        if (currentTime - lastTime < debounceInterval) {
            Log.d("TiktokAdapter", "Favorite debounced, ignoring click within $debounceInterval ms")
            return
        }
        // 更新最后点击时间
        lastFavoriteTime[video.videoId] = currentTime

        // 检查登录状态
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            Log.w("TiktokAdapter", "User not logged in, cannot collect video")
            onLoginRequiredCallback?.invoke()
            return
        }

        // 先本地更新数据
        val newFavoriteCount = if (video.isFavorited) {
            (video.favoriteCount - 1).coerceAtLeast(0)
        } else {
            video.favoriteCount + 1
        }

        val newIsFavorited = !video.isFavorited

        // 立即更新本地数据
        val position = videoList.indexOfFirst { it.videoId == video.videoId }
        if (position != -1) {
            videoList[position].favoriteCount = newFavoriteCount
            videoList[position].isFavorited = newIsFavorited
            notifyItemChanged(position, "favorite_update")
        }

        // 调用后端API
        sendCollectRequest(video.videoId, newIsFavorited, position)
    }

    /**
     * 发送收藏请求到后端
     */
    private fun sendCollectRequest(videoId: Long, isCollected: Boolean, position: Int) {
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            Log.w("TiktokAdapter", "User not logged in, cannot collect video")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val apiService = ApiClient.createService(VideoApiService::class.java)
                val response = apiService.collectVideo(videoId, userId)
                if (!response.isSuccessful) {
                    Log.e("TiktokAdapter", "Collect API failed: ${response.code()}")
                } else {
                    val body = response.body()
                    // 直接从body获取数据（不再有data包装）
                    if (body != null) {
                        Log.d("TiktokAdapter", "Collect successful: isCollected=${body.isCollected}, collectCount=${body.collectCount}")
                    } else {
                        Log.e("TiktokAdapter", "Collect response body is null")
                    }
                }
            } catch (e: Exception) {
                Log.e("TiktokAdapter", "Collect API error", e)
            }
        }
    }

    /**
     * 分享点击 - 显示分享类型选择底部弹窗
     */
    @Suppress("UNUSED_PARAMETER")
    private fun onShareClick(video: Video) {
        // 检查登录状态
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            Log.w("TiktokAdapter", "User not logged in, cannot share video")
            onLoginRequiredCallback?.invoke()
            return
        }

        // 如果有回调则使用回调（由Activity处理UI显示和分享成功处理）
        onShareClickCallback?.invoke(video)

        // 如果没有回调，则使用默认行为（不应该发生，因为MainActivity设置了回调）
        if (onShareClickCallback == null) {
            Log.w("TiktokAdapter", "No share callback configured, showing login prompt")
            onLoginRequiredCallback?.invoke()
        }
    }

    /**
     * 分享成功后更新本地分享数（供外部调用）
     */
    fun updateShareCountOnSuccess(videoId: Long, newShareCount: Long) {
        val position = videoList.indexOfFirst { it.videoId == videoId }
        if (position != -1) {
            videoList[position].shareCount = newShareCount
            notifyItemChanged(position, "share_update")
            Log.d("TiktokAdapter", "Share count updated: videoId=$videoId, newCount=$newShareCount")
        }
    }

    /**
     * 根据当前ViewHolder获取最新的视频数据，避免闭包持有旧引用
     */
    private fun resolveVideoForHolder(holder: TiktokViewHolder): Video? {
        val position = holder.bindingAdapterPosition
        if (position == RecyclerView.NO_POSITION) {
            return null
        }
        return videoList.getOrNull(position)
    }
    
    /**
     * 关注点击
     */
    private fun onFollowClick(video: Video) {
        val author = video.author ?: return
        // 切换关注状态
        val newFollowState = !author.isFollowed
        val updatedAuthor = author.copy(isFollowed = newFollowState)
        val updatedVideo = video.copy(author = updatedAuthor)
        
        // 更新列表中的数据
        val position = videoList.indexOfFirst { it.videoId == video.videoId }
        if (position != -1) {
            videoList[position] = updatedVideo
            // 使用payload来避免重新绑定整个ViewHolder
            notifyItemChanged(position, "follow_update")
        }
        
        // 这里可以调用API更新关注状态
        // updateFollowStatus(video.author.userId, newFollowState)
    }

    /**
     * ViewHolder
     */
    class TiktokViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var currentPosition: Int = 0
        val videoView: ExoVideoView = itemView.findViewById(R.id.videoPlayerView)
        val rightInteractionArea: LinearLayout = itemView.findViewById(R.id.rightInteractionArea)

        // 用户信息区域
        val userInfoContainer: LinearLayout = itemView.findViewById(R.id.userInfoContainer)
        val userAvatar: com.tiktok.android_app.widget.CircleImageView = itemView.findViewById(R.id.userAvatar)
        val userName: TextView = itemView.findViewById(R.id.userName)
        val btnFollow: ImageView = itemView.findViewById(R.id.btnFollow)
        val videoDescription: TextView = itemView.findViewById(R.id.videoDescription)
        val musicInfo: TextView = itemView.findViewById(R.id.musicInfo)

        // 展开/收起功能
        val descriptionContainer: android.widget.LinearLayout = itemView.findViewById(R.id.descriptionContainer)
        val expandButton: android.widget.LinearLayout = itemView.findViewById(R.id.expandButton)
        val expandText: TextView = itemView.findViewById(R.id.expandText)
        val expandIcon: ImageView = itemView.findViewById(R.id.expandIcon)

        // 右侧交互按钮
        val btnLike: ImageView = itemView.findViewById(R.id.btnLike)
        val tvLikeCount: TextView = itemView.findViewById(R.id.tvLikeCount)
        val likeAnimationView: ImageView = itemView.findViewById(R.id.likeAnimationView)
        val btnComment: ImageView = itemView.findViewById(R.id.btnComment)
        val tvCommentCount: TextView = itemView.findViewById(R.id.tvCommentCount)
        val btnFavorite: ImageView = itemView.findViewById(R.id.btnFavorite)
        val tvFavoriteCount: TextView = itemView.findViewById(R.id.tvFavoriteCount)
        val btnShare: ImageView = itemView.findViewById(R.id.btnShare)
        val tvShareCount: TextView = itemView.findViewById(R.id.tvShareCount)
        val musicDisc: LinearLayout = itemView.findViewById(R.id.musicDisc)

        // 双击点赞效果
        val doubleTapLikeEffect: ImageView = itemView.findViewById(R.id.doubleTapLikeEffect)

        // 展开状态
        var isExpanded = false

        // 视频播放状态追踪
        var isVideoCompleted = false  // 标记视频是否已经完成过（第一次播放完成）
        var lastPlayedVideoId: Long = -1  // 上次播放的视频ID

        init {
            itemView.tag = this
        }
    }

    private fun applyFavoriteTint(holder: TiktokViewHolder, @ColorInt color: Int) {
        ImageViewCompat.setImageTintList(holder.btnFavorite, ColorStateList.valueOf(color))
    }

    private fun playFavoriteActivateAnimation(holder: TiktokViewHolder) {
        holder.btnFavorite.animate().cancel()
        holder.btnFavorite.scaleX = 0.8f
        holder.btnFavorite.scaleY = 0.8f
        holder.btnFavorite.alpha = 0.9f
        holder.btnFavorite.animate()
            .scaleX(1.05f)
            .scaleY(1.05f)
            .alpha(1f)
            .setDuration(200L)
            .setInterpolator(OvershootInterpolator())
            .withEndAction {
                holder.btnFavorite.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(140L)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()

        ValueAnimator.ofArgb(favoriteDefaultColor, favoriteActiveColor).apply {
            duration = 220L
            addUpdateListener { animator ->
                val color = animator.animatedValue as Int
                applyFavoriteTint(holder, color)
            }
        }.start()
    }

    private fun playFavoriteDeactivateAnimation(holder: TiktokViewHolder) {
        holder.btnFavorite.animate().cancel()
        holder.btnFavorite.scaleX = 1f
        holder.btnFavorite.scaleY = 1f
        holder.btnFavorite.alpha = 1f
        holder.btnFavorite.animate()
            .scaleX(0.85f)
            .scaleY(0.85f)
            .setDuration(140L)
            .withEndAction {
                holder.btnFavorite.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(0.9f)
                    .setDuration(160L)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()

        ValueAnimator.ofArgb(favoriteActiveColor, favoriteDefaultColor).apply {
            duration = 200L
            addUpdateListener { animator ->
                val color = animator.animatedValue as Int
                applyFavoriteTint(holder, color)
            }
        }.start()
    }

    private fun resetFavoriteVisualState(holder: TiktokViewHolder, isActivated: Boolean) {
        holder.btnFavorite.animate().cancel()
        holder.btnFavorite.scaleX = 1f
        holder.btnFavorite.scaleY = 1f
        holder.btnFavorite.alpha = if (isActivated) 1f else 0.9f
        applyFavoriteTint(holder, if (isActivated) favoriteActiveColor else favoriteDefaultColor)
    }

    private fun playActionButtonTapAnimation(button: ImageView) {
        button.animate().cancel()
        button.scaleX = 0.85f
        button.scaleY = 0.85f
        button.animate()
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(180L)
            .setInterpolator(OvershootInterpolator())
            .withEndAction {
                button.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(120L)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()
    }

    private fun playLikeActivateAnimation(holder: TiktokViewHolder) {
        holder.likeAnimationView.apply {
            animate().cancel()
            visibility = View.VISIBLE
            alpha = 0f
            scaleX = 0.2f
            scaleY = 0.2f
            animate()
                .alpha(1f)
                .scaleX(1.1f)
                .scaleY(1.1f)
                .setDuration(180L)
                .setInterpolator(OvershootInterpolator())
                .withEndAction {
                    animate()
                        .alpha(0f)
                        .scaleX(0.85f)
                        .scaleY(0.85f)
                        .setDuration(150L)
                        .withEndAction {
                            visibility = View.GONE
                            scaleX = 0.5f
                            scaleY = 0.5f
                        }
                        .start()
                }
                .start()
        }

        holder.btnLike.animate().cancel()
        holder.btnLike.scaleX = 0.8f
        holder.btnLike.scaleY = 0.8f
        holder.btnLike.animate()
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(200L)
            .setInterpolator(OvershootInterpolator())
            .withEndAction {
                holder.btnLike.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(120L)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()
    }

    private fun playLikeDeactivateAnimation(holder: TiktokViewHolder) {
        holder.likeAnimationView.animate().cancel()
        holder.likeAnimationView.alpha = 0f
        holder.likeAnimationView.visibility = View.GONE

        holder.btnLike.animate().cancel()
        holder.btnLike.scaleX = 1f
        holder.btnLike.scaleY = 1f
        holder.btnLike.animate()
            .scaleX(0.85f)
            .scaleY(0.85f)
            .setDuration(120L)
            .withEndAction {
                holder.btnLike.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(160L)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()
    }

    private fun resetLikeVisualState(holder: TiktokViewHolder) {
        holder.btnLike.animate().cancel()
        holder.btnLike.scaleX = 1f
        holder.btnLike.scaleY = 1f

        holder.likeAnimationView.animate().cancel()
        holder.likeAnimationView.visibility = View.GONE
        holder.likeAnimationView.alpha = 0f
        holder.likeAnimationView.scaleX = 0.5f
        holder.likeAnimationView.scaleY = 0.5f
    }

    /**
     * 解析 JSON 字符串格式的 tags 为列表
     * 后端返回的 tags 可能是 JSON 字符串格式（如 "[\"生活\", \"日常\"]"）
     * @param tagsJson JSON 字符串或 null
     * @return 标签列表
     */
    private fun parseTagsFromJson(tagsJson: String?): List<String> {
        if (tagsJson.isNullOrBlank()) {
            return emptyList()
        }

        return try {
            // 尝试解析为 JSON 数组
            val jsonArray = JSONArray(tagsJson)
            val tagsList = mutableListOf<String>()
            for (i in 0 until jsonArray.length()) {
                tagsList.add(jsonArray.getString(i))
            }
            tagsList
        } catch (e: Exception) {
            // 如果解析失败，返回空列表
            emptyList()
        }
    }
}
