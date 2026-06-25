package com.tiktok.android_app.widget

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.AttributeSet
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Video
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import com.tiktok.android_app.utils.DevModeConfig
import com.tiktok.android_app.utils.NumberFormatter

/**
 * TikTok风格的自定义视频播放器
 * 支持网络视频播放、自动播放、暂停、循环、双击点赞等功能
 */
class TikTokVideoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr), TextureView.SurfaceTextureListener {

    private lateinit var textureView: TextureView
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var gestureDetector: GestureDetector
    private var currentVideo: Video? = null
    private var isPlaying = false
    private var isPrepared = false
    private var surface: Surface? = null
    private var videoWidth: Int = 0
    private var videoHeight: Int = 0
    private var containerWidth: Int = 0
    private var containerHeight: Int = 0
    
    // UI组件
    lateinit var thumbImageView: ImageView
    lateinit var titleText: TextView
    lateinit var playerContainer: FrameLayout
    lateinit var loadingIndicator: View
    
    // 右侧操作按钮
    lateinit var ivLike: ImageView
    lateinit var tvLikeCount: TextView
    lateinit var ivComment: ImageView
    lateinit var tvCommentCount: TextView
    lateinit var ivShare: ImageView
    lateinit var tvShareCount: TextView
    
    // 用户信息
    lateinit var ivUserAvatar: ImageView
    lateinit var tvUsername: TextView

    init {
        setupViews()
        setupTextureView()
        setupGestureDetector()
        setupClickListeners()
    }
    
    private fun setupViews() {
        // 设置深色背景（抖音风格）
        setBackgroundColor(0xFF000000.toInt())
        
        // 创建TextureView
        textureView = TextureView(context).apply {
            layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                // 确保视频在容器中居中显示
                gravity = android.view.Gravity.CENTER
            }
        }
        addView(textureView)
        
        // 创建缩略图ImageView
        thumbImageView = ImageView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        addView(thumbImageView)
        
        // 创建标题TextView
        titleText = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        addView(titleText)
        
        // 创建播放器容器
        playerContainer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        
        // 创建右侧操作按钮
        ivLike = ImageView(context).apply {
            layoutParams = LayoutParams(48, 48)
            setImageResource(R.drawable.ic_like_outline)
            visibility = View.GONE
        }
        addView(ivLike)
        
        tvLikeCount = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        addView(tvLikeCount)
        
        ivComment = ImageView(context).apply {
            layoutParams = LayoutParams(48, 48)
            setImageResource(R.drawable.ic_comment)
            visibility = View.GONE
        }
        addView(ivComment)
        
        tvCommentCount = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        addView(tvCommentCount)
        
        ivShare = ImageView(context).apply {
            layoutParams = LayoutParams(48, 48)
            setImageResource(R.drawable.ic_share)
            visibility = View.GONE
        }
        addView(ivShare)
        
        tvShareCount = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        addView(tvShareCount)
        
        // 创建加载指示器
        loadingIndicator = View(context).apply {
            layoutParams = LayoutParams(60, 60)
            setBackgroundColor(0x80000000.toInt())
            visibility = View.GONE
        }
        addView(loadingIndicator)
        
        // 创建用户信息
        ivUserAvatar = ImageView(context).apply {
            layoutParams = LayoutParams(40, 40)
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        addView(ivUserAvatar)
        
        tvUsername = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        addView(tvUsername)
    }

    private fun setupTextureView() {
        textureView.surfaceTextureListener = this
    }

    private fun setupGestureDetector() {
        gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                // 双击点赞
                performDoubleTapLike()
                return true
            }
            
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // 单击暂停/播放
                togglePlayPause()
                return true
            }
        })
    }
    
    private fun setupClickListeners() {
        // 点赞按钮点击事件
        ivLike.setOnClickListener {
            toggleLike()
        }
        
        // 评论按钮点击事件
        ivComment.setOnClickListener {
            // 这里可以打开评论页面
        }
        
        // 分享按钮点击事件
        ivShare.setOnClickListener {
            // 这里可以打开分享功能
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        this.surface = Surface(surface)
        containerWidth = width
        containerHeight = height
        // 减少日志输出，避免主线程阻塞
        
        if (currentVideo != null && !isPrepared) {
            prepareVideo()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        containerWidth = width
        containerHeight = height
        // 减少日志输出，避免主线程阻塞
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        // 优化：不释放 MediaPlayer，只暂停播放
        // 这样可以避免重新创建播放器实例和解码器
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (e: Exception) {
            Log.w("TikTokVideoView", "暂停播放时出错: ${e.message}")
        }
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        // 不需要处理
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)
    }

    /**
     * 设置视频数据
     */
    fun setVideoData(video: Video) {
        // 减少日志输出，避免主线程阻塞
        currentVideo = video
        isPrepared = false
        isPlaying = false
        
        // 设置UI数据
        titleText.text = video.title
        val author = video.author
        tvUsername.text = author?.nickname ?: ""
        tvLikeCount.text = formatCount(video.likeCount)
        tvCommentCount.text = formatCount(video.commentCount)
        tvShareCount.text = formatCount(video.shareCount)
        
        // 设置点赞状态
        updateLikeButton(video.isLiked)
        
        if (surface != null) {
            prepareVideo()
        } else {
        }
    }

    /**
     * 检查视频URL是否可访问
     */
    private suspend fun checkVideoUrlAvailability(url: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "HEAD"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                val responseCode = connection.responseCode
                connection.disconnect()
                
                responseCode == HttpURLConnection.HTTP_OK
            } catch (e: Exception) {
                Log.e("TikTokVideoView", "URL check failed: $url", e)
                false
            }
        }
    }

    /**
     * 准备视频
     */
    private fun prepareVideo() {
        val video = currentVideo ?: return
        // 如果开发配置禁用了视频播放，直接显示缩略图并返回
        if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
            Log.d("TikTokVideoView", "网络视频播放已被禁用（DevMode），显示缩略图: ${video.videoId}")
            showThumbnail()
            return
        }

        // 显示加载指示器
        showLoadingIndicator()
        
        // 先检查URL是否可访问
        CoroutineScope(Dispatchers.Main).launch {
            val isUrlAvailable = checkVideoUrlAvailability(video.videoUrl ?: "")
            if (!isUrlAvailable) {
                Log.e("TikTokVideoView", "Video URL is not accessible: ${video.videoUrl}")
                showThumbnail()
                return@launch
            }
            
            // URL可用，继续准备视频
            prepareVideoInternal()
        }
    }
    
    /**
     * 内部视频准备方法
     */
    private fun prepareVideoInternal() {
        val video = currentVideo ?: return
        
        try {
            // 优化：复用 MediaPlayer 实例，避免重复创建和解码器重新初始化
            if (mediaPlayer == null) {
                Log.d("TikTokVideoView", "创建新的 MediaPlayer 实例")
                mediaPlayer = MediaPlayer()
            } else {
                Log.d("TikTokVideoView", "复用现有 MediaPlayer 实例，停止当前播放")
                // 只停止播放，不重置 MediaPlayer，避免解码器重新创建
                try {
                    if (mediaPlayer!!.isPlaying) {
                        mediaPlayer!!.stop()
                    }
                } catch (e: Exception) {
                    Log.w("TikTokVideoView", "停止播放时出错: ${e.message}")
                }
            }
            
            // 如果开发配置禁用了视频播放，直接显示缩略图并返回
            if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
                Log.d("TikTokVideoView", "网络视频播放被禁用（DevMode），跳过 prepareVideoInternal: ${video.videoId}")
                showThumbnail()
                return
            }

            mediaPlayer?.apply {
                // 设置网络视频播放相关属性
                setAudioStreamType(android.media.AudioManager.STREAM_MUSIC)
                
                // 添加超时设置
                try {
                    setDataSource(video.videoUrl)
                    Log.d("TikTokVideoView", "DataSource set successfully for: ${video.videoUrl}")
                } catch (e: Exception) {
                    Log.e("TikTokVideoView", "Failed to set data source: ${e.message}", e)
                    showThumbnail()
                    return@apply
                }
                
                setSurface(surface)
                
                setOnPreparedListener { mp: MediaPlayer ->
                    Log.d("TikTokVideoView", "OnPrepared called")
                    this@TikTokVideoView.isPrepared = true
                    this@TikTokVideoView.videoWidth = mp.videoWidth
                    this@TikTokVideoView.videoHeight = mp.videoHeight
                    this@TikTokVideoView.adjustVideoSize()
                    Log.d("TikTokVideoView", "Video prepared successfully: ${this@TikTokVideoView.videoWidth}x${this@TikTokVideoView.videoHeight}")
                    
                    // 视频准备完成后自动开始播放
                    Log.d("TikTokVideoView", "About to start video, isPrepared=${this@TikTokVideoView.isPrepared}, isPlaying=${this@TikTokVideoView.isPlaying}")
                    try {
                        mp.start()
                        this@TikTokVideoView.isPlaying = true
                        this@TikTokVideoView.hideThumbnail()
                        Log.d("TikTokVideoView", "Video started successfully")
                    } catch (e: Exception) {
                        Log.e("TikTokVideoView", "Failed to start video: ${e.message}", e)
                        showThumbnail()
                    }
                }
                
                setOnVideoSizeChangedListener { mp: MediaPlayer, width: Int, height: Int ->
                    Log.d("TikTokVideoView", "Video size changed: ${width}x${height}")
                    this@TikTokVideoView.videoWidth = width
                    this@TikTokVideoView.videoHeight = height
                    this@TikTokVideoView.adjustVideoSize()
                }
                
                setOnCompletionListener {
                    Log.d("TikTokVideoView", "Video completed")
                    // 循环播放
                    if (isPlaying) {
                        start()
                    }
                }
                
                setOnErrorListener { mp: MediaPlayer, what: Int, extra: Int ->
                    Log.e("TikTokVideoView", "Playback error: what=$what, extra=$extra")
                    Log.e("TikTokVideoView", "Video URL: ${video.videoUrl}")
                    
                    when (what) {
                        MediaPlayer.MEDIA_ERROR_UNKNOWN -> Log.e("TikTokVideoView", "未知错误")
                        MediaPlayer.MEDIA_ERROR_SERVER_DIED -> Log.e("TikTokVideoView", "媒体服务器死亡")
                    }
                    when (extra) {
                        MediaPlayer.MEDIA_ERROR_IO -> Log.e("TikTokVideoView", "IO错误，可能是网络问题")
                        MediaPlayer.MEDIA_ERROR_MALFORMED -> Log.e("TikTokVideoView", "媒体格式错误")
                        MediaPlayer.MEDIA_ERROR_UNSUPPORTED -> Log.e("TikTokVideoView", "不支持的媒体格式")
                        MediaPlayer.MEDIA_ERROR_TIMED_OUT -> Log.e("TikTokVideoView", "媒体加载超时")
                    }
                    
                    // 发生错误时显示缩略图
                    showThumbnail()
                    true
                }
                
                setOnBufferingUpdateListener { mp: MediaPlayer, percent: Int ->
                    Log.d("TikTokVideoView", "Buffering: $percent%")
                }
                
                setOnInfoListener { mp: MediaPlayer, what: Int, extra: Int ->
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                            Log.d("TikTokVideoView", "Buffering started")
                            showLoadingIndicator()
                        }
                        MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                            Log.d("TikTokVideoView", "Buffering ended")
                            hideThumbnail()
                        }
                        MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                            Log.d("TikTokVideoView", "Video rendering started")
                            hideThumbnail()
                        }
                        MediaPlayer.MEDIA_INFO_UNKNOWN -> {
                            Log.d("TikTokVideoView", "Media info unknown: $extra")
                        }
                    }
                    true
                }
                
                Log.d("TikTokVideoView", "Starting prepareAsync")
                prepareAsync()
                
                // 添加超时处理
                handler.postDelayed({
                    if (!isPrepared) {
                        Log.e("TikTokVideoView", "Video preparation timeout after 10 seconds")
                        showThumbnail()
                    }
                }, 10000) // 10秒超时
            }
            
        } catch (e: IOException) {
            Log.e("TikTokVideoView", "Failed to prepare video", e)
            showThumbnail()
        } catch (e: Exception) {
            Log.e("TikTokVideoView", "Unexpected error preparing video", e)
            showThumbnail()
        }
    }

    /**
     * 调整视频尺寸 - 自适应缩放确保视频完整显示
     * 同比例增大视频，直到水平或竖直方向达到屏幕最大值
     */
    private fun adjustVideoSize() {
        if (videoWidth <= 0 || videoHeight <= 0 || containerWidth <= 0 || containerHeight <= 0) {
            return
        }

        val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
        val containerRatio = containerWidth.toFloat() / containerHeight.toFloat()

        val layoutParams = textureView.layoutParams

        // 计算缩放后的尺寸，确保视频完整显示在容器内
        val scaledWidth: Int
        val scaledHeight: Int

        if (videoRatio > containerRatio) {
            // 视频比容器更宽，以容器宽度为准进行缩放
            scaledWidth = containerWidth
            scaledHeight = (containerWidth / videoRatio).toInt()
        } else {
            // 视频比容器更高，以容器高度为准进行缩放
            scaledHeight = containerHeight
            scaledWidth = (containerHeight * videoRatio).toInt()
        }

        // 设置计算后的尺寸
        layoutParams.width = scaledWidth
        layoutParams.height = scaledHeight

        textureView.layoutParams = layoutParams
        Log.d("TikTokVideoView", "视频自适应缩放 - 原始尺寸: ${videoWidth}x${videoHeight}, " +
                "容器尺寸: ${containerWidth}x${containerHeight}, " +
                "缩放后尺寸: ${scaledWidth}x${scaledHeight}, " +
                "视频比例: ${String.format("%.2f", videoRatio)}, " +
                "容器比例: ${String.format("%.2f", containerRatio)}")
    }

    /**
     * 开始播放
     */
    fun start() {
        Log.d("TikTokVideoView", "Start called: isPrepared=$isPrepared, isPlaying=$isPlaying, mediaPlayer=$mediaPlayer")
        if (isPrepared && !isPlaying) {
            mediaPlayer?.start()
            isPlaying = true
            hideThumbnail()
            Log.d("TikTokVideoView", "Start playing video")
        } else {
            Log.w("TikTokVideoView", "Cannot start video: isPrepared=$isPrepared, isPlaying=$isPlaying")
        }
    }

    /**
     * 暂停播放
     */
    fun pause() {
        if (isPlaying) {
            mediaPlayer?.pause()
            isPlaying = false
            showThumbnail()
            Log.d("TikTokVideoView", "Pause playing video")
        }
    }

    /**
     * 切换播放/暂停状态
     */
    private fun togglePlayPause() {
        if (isPlaying) {
            pause()
        } else {
            start()
        }
    }

    /**
     * 隐藏缩略图
     */
    private fun hideThumbnail() {
        thumbImageView.visibility = View.GONE
        loadingIndicator.visibility = View.GONE
    }

    /**
     * 显示缩略图
     */
    private fun showThumbnail() {
        thumbImageView.visibility = View.VISIBLE
        loadingIndicator.visibility = View.GONE
    }
    
    /**
     * 显示加载指示器
     */
    private fun showLoadingIndicator() {
        loadingIndicator.visibility = View.VISIBLE
        thumbImageView.visibility = View.GONE
    }

    /**
     * 双击点赞
     */
    private fun performDoubleTapLike() {
        Log.d("TikTokVideoView", "Double tap like")
        toggleLike()
    }
    
    /**
     * 切换点赞状态
     */
    private fun toggleLike() {
        val video = currentVideo ?: return
        val newIsLiked = !video.isLiked
        val newLikeCount = if (newIsLiked) video.likeCount + 1 else video.likeCount - 1
        
        // 创建新的Video对象
        val updatedVideo = video.copy(
            isLiked = newIsLiked,
            likeCount = newLikeCount
        )
        
        // 更新当前视频
        currentVideo = updatedVideo
        
        // 更新UI
        updateLikeButton(updatedVideo.isLiked)
        tvLikeCount.text = formatCount(updatedVideo.likeCount)
        
        Log.d("TikTokVideoView", "Like toggled: ${updatedVideo.isLiked}, count: ${updatedVideo.likeCount}")
    }
    
    /**
     * 更新点赞按钮状态
     */
    private fun updateLikeButton(isLiked: Boolean) {
        if (isLiked) {
            ivLike.setColorFilter(context.getColor(android.R.color.holo_red_light))
        } else {
            ivLike.setColorFilter(context.getColor(android.R.color.white))
        }
    }
    
    /**
     * 格式化数字显示
     */
    private fun formatCount(count: Long): String {
        return NumberFormatter.formatCount(count)
    }

    /**
     * 真正释放播放器资源 - 只在应用退出时调用
     */
    fun releasePlayer() {
        try {
            mediaPlayer?.let { mp ->
                try {
                    if (mp.isPlaying) {
                        mp.stop()
                    }
                } catch (e: Exception) {
                    Log.w("TikTokVideoView", "停止播放时出错: ${e.message}")
                }
                try {
                    mp.release()
                } catch (e: Exception) {
                    Log.w("TikTokVideoView", "释放MediaPlayer时出错: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e("TikTokVideoView", "释放资源时出错: ${e.message}")
        } finally {
            mediaPlayer = null
            isPrepared = false
            isPlaying = false
            surface = null
            Log.d("TikTokVideoView", "Release video player resources")
        }
    }
    
    /**
     * 释放资源（保持向后兼容）
     */
    fun release() {
        Log.d("TikTokVideoView", "Release called, pausing player instead of releasing")
        // 优化：不释放 MediaPlayer，只暂停播放
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (e: Exception) {
            Log.w("TikTokVideoView", "暂停播放时出错: ${e.message}")
        }
    }

    /**
     * 是否正在播放
     */
    fun isVideoPlaying(): Boolean = isPlaying

    /**
     * 是否已准备
     */
    fun isVideoPrepared(): Boolean = isPrepared
}