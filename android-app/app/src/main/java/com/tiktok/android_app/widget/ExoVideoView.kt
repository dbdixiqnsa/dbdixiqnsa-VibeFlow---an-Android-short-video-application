package com.tiktok.android_app.widget

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.ui.PlayerView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.manager.VideoCacheManager
import com.tiktok.android_app.manager.VideoProgressManager
import com.tiktok.android_app.manager.ExoPlayerPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.tiktok.android_app.utils.DevModeConfig

/**
 * 使用Media3 ExoPlayer的简化视频播放器
 * 专注于基本播放功能，用于测试模拟数据
 */
@UnstableApi
class ExoVideoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    
    /**
     * 进度条更新回调接口
     */
    interface ProgressUpdateListener {
        fun onProgressUpdate(currentPosition: Long, duration: Long, progress: Int)
        fun onSeekRequested(position: Long)
    }

    /**
     * 视频播放完成回调接口
     * 用于在视频播放完成时触发行为上报
     */
    interface VideoCompletionListener {
        fun onVideoCompleted(videoId: Long, watchDuration: Int, isLoopReplayed: Boolean)
    }
    
    companion object {
        private const val TAG = "TikTokVideoView"
    }
    
    private var exoPlayer: ExoPlayer? = null
    private var playerView: PlayerView
    private var thumbnailImageView: ImageView
    private var loadingProgressBar: ProgressBar
    private var playOverlayView: ImageView
    private var currentVideo: Video? = null
    private var isPrepared = false
    private var isPlaying = false
    private var isManuallyPaused = false
    private var retryCount = 0
    private val maxRetries = 3
    private var hasTriggeredEndCallback = false // 用于标记是否已经触发过播放完成回调
    private var playerListener: Player.Listener? = null
    
    // 智能缓冲相关变量
    private var isWaitingForBuffer = false
    private var bufferCheckHandler: android.os.Handler? = null
    private var bufferCheckRunnable: Runnable? = null
    private val MIN_BUFFER_PERCENTAGE = 10 // 最小缓冲百分比 - 降低到10%
    private val MIN_BUFFER_DURATION = 2000 // 最小缓冲时长(毫秒) - 降低到2秒
    private var bufferStartTime = 0L
    private var lastPerformanceLogTime = 0L // 性能日志时间戳
    private var lastLoggedPlaybackState: Int? = null
    private var lastPlaybackStateLogTime = 0L
    private val STATE_LOG_THROTTLE_INTERVAL_MS = 2000L
    private val BUFFER_READY_DEBOUNCE_INTERVAL_MS = 1200L
    private var lastPlayerState: Int? = null
    private var lastPlayerStateChangeTime = 0L
    private var recoveringFromCacheError = false
    
    // 进度条相关变量
    private var progressUpdateListener: ProgressUpdateListener? = null
    private var completionListener: VideoCompletionListener? = null
    private var progressUpdateHandler: android.os.Handler? = null
    private var progressUpdateRunnable: Runnable? = null
    private val PROGRESS_UPDATE_INTERVAL = 100L // 进度更新间隔(毫秒)，100毫秒更新一次实现平滑滑动
    
    // 使用 ExoPlayerPool 进行播放器复用
    private val playerPool = ExoPlayerPool.getInstance(context)
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    // 视频缓存管理器
    private lateinit var videoCacheManager: VideoCacheManager
    
    // 视频进度管理器
    private lateinit var videoProgressManager: VideoProgressManager
    
    // 防止重复恢复进度的标志
    private var hasRestoredProgress = false
    private var manualSeekPositionPending: Long? = null
    private val SEEK_CONFIRMATION_THRESHOLD = 300L // 手动拖动进度确认阈值

    // 播放速度状态
    private var currentPlaybackSpeed = 1.0f
    
    // 备用视频源 - 使用更稳定的本地资源
    private val fallbackVideoUrls = listOf(
        "https://sample-videos.com/zip/10/mp4/SampleVideo_1280x720_1mb.mp4",
        "https://www.learningcontainer.com/wp-content/uploads/2020/05/sample-mp4-file.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
    )
    
    init {
        LayoutInflater.from(context).inflate(R.layout.widget_exo_video_view, this, true)
        playerView = findViewById(R.id.playerView)
        thumbnailImageView = findViewById(R.id.thumbnailImageView)
        loadingProgressBar = findViewById(R.id.loadingProgressBar)
        playOverlayView = findViewById(R.id.playOverlayView)
        
        // 确保 PlayerView 初始可见性
        playerView.visibility = View.VISIBLE
        
        // 确保缩略图初始隐藏
        thumbnailImageView.visibility = View.GONE
        
        // 初始化缓冲检查Handler
        bufferCheckHandler = android.os.Handler(android.os.Looper.getMainLooper())
        
        // 初始化进度更新Handler
        progressUpdateHandler = android.os.Handler(android.os.Looper.getMainLooper())
        
        // 初始化视频缓存管理器
        videoCacheManager = VideoCacheManager.getInstance(context)
        
        // 初始化视频进度管理器
        videoProgressManager = VideoProgressManager.getInstance(context)
        
        // 注释掉默认的点击监听器，由外部的双击检测逻辑控制
        // val toggleClickListener = View.OnClickListener { handleVideoTap() }
        // setOnClickListener(toggleClickListener)
        // playerView.setOnClickListener(toggleClickListener)
        // thumbnailImageView.setOnClickListener(toggleClickListener)
        // playOverlayView.setOnClickListener(toggleClickListener)
        
        setupPlayer()
    }
    
    /**
     * 处理视频点击（播放/暂停切换）
     */
    fun handleVideoTap() {
        val player = exoPlayer
        if (player == null) {
            Log.w(TAG, "handleVideoTap: Player is null")
            return
        }

        val shouldPause = (player.isPlaying || player.playWhenReady) && !isManuallyPaused

        if (shouldPause) {
            isManuallyPaused = true
            pause()
            showPlayOverlay()
        } else {
            isManuallyPaused = false
            play()
        }
    }
    
    private fun setupPlayer() {
        try {
            // 动态获取一个可用的播放器
            // 播放器不再与特定videoId绑定，可以动态播放任何视频
            exoPlayer = playerPool.acquirePlayer()

            if (exoPlayer == null) {
                Log.e(TAG, "无法从池中获取播放器")
                return
            }

            // 设置播放器到 PlayerView
            playerView.player = exoPlayer

            // 配置播放器
            exoPlayer?.let { player ->
                // 设置重复模式
                player.repeatMode = Player.REPEAT_MODE_ONE

                // 设置音量为0，避免音频初始化问题
                player.volume = 0f

                // 强制设置播放速度为1.0倍速，解决软件解码速度过快的问题
                currentPlaybackSpeed = 1.0f
                player.setPlaybackSpeed(1.0f)

                // 优化：减少缓冲时间，提高响应速度
                player.playWhenReady = false // 不自动播放，等待明确调用

                // 设置播放器监听器
                setupPlayerListener(player)
            }

            // 配置 PlayerView
            playerView.setKeepContentOnPlayerReset(true)

            // 性能优化配置
            playerView.setShutterBackgroundColor(android.graphics.Color.BLACK) // 设置黑色背景减少闪烁
            playerView.setUseArtwork(false) // 禁用封面图，减少内存使用
            playerView.setUseController(false) // 确保禁用控制器
            playerView.setKeepScreenOn(false) // 不保持屏幕常亮，节省电量

            // 优化：设置视频缩放模式为适应，确保视频完整显示不被裁剪
            playerView.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT

            // 进一步优化渲染性能
            playerView.setControllerAutoShow(false) // 禁用控制器自动显示
            playerView.setControllerHideOnTouch(false) // 禁用触摸隐藏控制器
            playerView.setControllerShowTimeoutMs(0) // 禁用控制器显示超时

        } catch (e: Exception) {
            Log.e("ExoVideoView", "Failed to setup ExoPlayer", e)
            // 如果设置失败，显示缩略图
            showThumbnail()
        }
    }
    
    /**
     * 设置播放器监听器
     */
    private fun setupPlayerListener(player: ExoPlayer) {
        // 移除旧的监听器（如果存在）
        if (playerListener != null) {
            try {
                player.removeListener(playerListener!!)
            } catch (e: Exception) {
                Log.w(TAG, "移除旧监听器失败: ${e.message}")
            }
            playerListener = null
        }
        
        // 创建并添加播放器监听器
        playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val now = System.currentTimeMillis()
                val previousState = lastPlayerState
                val isBufferReadyPair = previousState != null && (
                    (previousState == Player.STATE_BUFFERING && playbackState == Player.STATE_READY) ||
                        (previousState == Player.STATE_READY && playbackState == Player.STATE_BUFFERING)
                    )
                val isRapidToggle = isBufferReadyPair && (now - lastPlayerStateChangeTime) < BUFFER_READY_DEBOUNCE_INTERVAL_MS
                lastPlayerState = playbackState
                lastPlayerStateChangeTime = now
                if (isRapidToggle) {
                    return
                }
                // 性能监控移到后台线程
                bufferCheckHandler?.post {
                    monitorPlaybackPerformance()
                }
                
                // 添加状态名称映射
                val stateName = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> "UNKNOWN($playbackState)"
                }
                val shouldLogState = shouldLogPlaybackState(playbackState)
                
                when (playbackState) {
                    Player.STATE_IDLE -> {
                        isPrepared = false
                    }
                    Player.STATE_BUFFERING -> {
                        showLoading()
                        
                        // 减少频繁的缓冲检查启动
                        if (isPlaying && isPrepared && !isWaitingForBuffer) {
                            bufferCheckHandler?.postDelayed({
                                if (isPlaying && isPrepared && !isWaitingForBuffer) {
                                    startBufferCheck()
                                }
                            }, 500) // 延迟500ms
                        }
                    }
                    Player.STATE_READY -> {
                        isPrepared = true
                        recoveringFromCacheError = false
                        if (shouldLogState) {
                            Log.d(TAG, "✅ 视频准备完成 - 标题: ${currentVideo?.title}")
                        }
                        hideThumbnail()
                        playerView.visibility = View.VISIBLE
                        
                        // 停止之前的缓冲检查
                        stopBufferCheck()
                        
                        // 恢复视频播放进度
                        restoreVideoProgress()
                        
                        // 启动智能缓冲检查，确保有足够缓冲再播放
                        if (isPlaying) {
                            startBufferCheck()
                        } else {
                            // 如果不应该播放，直接隐藏加载动画
                            hideLoading()
                        }
                    }
                    Player.STATE_ENDED -> {
                        // 视频播放完成，触发完成回调
                        // 重要：在循环重播之前触发回调，此时 isPlaying 仍然是 true
                        // 所以需要使用一个标志来区分是否是第一次播放完成
                        currentVideo?.let { video ->
                            val watchDurationSec = (exoPlayer?.duration?.toInt() ?: 0) / 1000
                            // 判断是否是第一次播放完成（通过检查是否刚刚触发了ended状态）
                            // 使用一个临时变量来记录当前是否在循环模式
                            val isFirstPlayComplete = !hasTriggeredEndCallback
                            if (!hasTriggeredEndCallback) {
                                hasTriggeredEndCallback = true
                            }
                            // 通知完成监听器（用于行为上报）
                            completionListener?.onVideoCompleted(
                                video.videoId,
                                watchDurationSec,
                                !isFirstPlayComplete // 如果之前已经触发过，说明是循环重播
                            )
                            Log.d(TAG, "视频播放完成: videoId=${video.videoId}, duration=${watchDurationSec}s, isLoopReplayed=${!isFirstPlayComplete}")
                        }
                        // 循环播放
                        if (isPlaying) {
                            seekTo(0)
                            play()
                        }
                    }
                }
            }
            
            override fun onPlayerError(error: PlaybackException) {
                Log.e("ExoVideoView", "Player error: ${error.message}", error)
                Log.e("ExoVideoView", "Error code: ${error.errorCode}")
                Log.e("ExoVideoView", "Error cause: ${error.cause}")
                
                // 检查错误类型
                when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                        Log.w("ExoVideoView", "网络错误，尝试重试")
                        retryVideoLoad()
                    }
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> {
                        Log.w("ExoVideoView", "媒体格式错误，尝试重试")
                        retryVideoLoad()
                    }
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> {
                        Log.w("ExoVideoView", "文件读取错误，可能是缓存文件损坏，清理缓存并重试")
                        handleCorruptedCache()
                    }
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> {
                        Log.w("ExoVideoView", "解码器初始化失败，尝试使用软件解码器")
                        handleDecoderFailure()
                    }
                    else -> {
                        // 检查是否是EOFException
                        val cause = error.cause
                        if (cause is java.io.EOFException) {
                            Log.w("ExoVideoView", "EOFException - 缓存文件可能损坏，清理缓存并重试")
                            handleCorruptedCache()
                        } else {
                            Log.e("ExoVideoView", "未知错误，显示缩略图")
                            showThumbnail()
                            hideLoading()
                        }
                    }
                }
            }
            
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.d(TAG, "Playing state changed: $isPlaying")
                this@ExoVideoView.isPlaying = isPlaying
                if (isPlaying) {
                    isManuallyPaused = false
                    hidePlayOverlay()
                    hideThumbnail()
                } else if (isManuallyPaused) {
                    showPlayOverlay()
                }
            }
            
            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            }
            
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            }
            
            override fun onRenderedFirstFrame() {
                hideThumbnail()
                hideLoading()
                // 确保 PlayerView 可见
                playerView.visibility = View.VISIBLE
                
                // 确保加载动画被隐藏
                post {
                    hideLoading()
                }

            }
        }
        
        // 添加监听器到播放器
        player.addListener(playerListener!!)
    }
    
    fun setVideoData(video: Video) {
        // 记录旧视频ID，用于释放旧播放器
        // 视频切换时，释放当前播放器并重新获取
        // 播放器不再与特定videoId绑定，可以动态分配
        exoPlayer?.let { oldPlayer ->
            playerPool.releasePlayer(oldPlayer)
            Log.d(TAG, "释放旧播放器，重新获取")
        }

        // 重新获取一个新的播放器
        exoPlayer = playerPool.acquirePlayer()
        if (exoPlayer == null) {
            Log.e(TAG, "无法从池中获取播放器: ${video.videoId}")
            showThumbnail()
            hideLoading()
            return
        }

        // 更新PlayerView
        playerView.player = exoPlayer

        currentVideo = video
        retryCount = 0 // 重置重试计数
        hasRestoredProgress = false // 重置进度恢复标志
        manualSeekPositionPending = null // 清空手动拖动记录
        isManuallyPaused = false
        hidePlayOverlay()

        // 如果开发配置禁用了视频播放，直接显示缩略图并跳过任何加载
        if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
            Log.d(TAG, "网络视频播放已被禁用（DevMode），跳过初始化: ${video.videoId}")
            showThumbnail()
            hideLoading()
            return
        }

        // 检查是否在首页，如果不在首页则不初始化播放器
        if (!com.tiktok.android_app.MainActivity.isOnHomePage) {
            Log.d(TAG, "不在首页，跳过视频播放器初始化: ${video.videoId}")
            // 显示封面图，不初始化播放器
            showThumbnail()
            return
        }

        // 显示加载指示器
        showLoading()

        // 优化：优先使用本地缓存，本地缓存不存在则下载到本地后播放
        post {
            downloadAndPlayFromCache(video)
        }
    }
    
    fun start() {
        play()
    }
    
    fun play() {
        isManuallyPaused = false
        isPlaying = true
        playerView.visibility = View.VISIBLE
        hidePlayOverlay()
        
        exoPlayer?.let { player ->
            try {
                // Unmute only the active video — all other pooled players stay at 0f
                player.volume = 1.0f
                player.playWhenReady = true
                
                // 开始进度更新
                startProgressUpdate()
                
                // 如果播放器已准备就绪，启动智能缓冲检查
                if (player.playbackState == Player.STATE_READY) {
                    // 视频已就绪，不需要显示加载动画
                    hideLoading()
                    startBufferCheck()
                } else {
                    // 视频未就绪，显示加载动画
                    showLoading()
                    player.play()
                }
            } catch (e: IllegalStateException) {
                // 关键保护：内部线程已死亡时，执行安全重启并从头播放
                if (e.message?.contains("dead thread") == true ||
                    e.cause?.message?.contains("dead thread") == true) {
                    Log.w(TAG, "play() 时检测到播放器内部线程已死亡，触发安全重启", e)
                    handleDeadPlayerAndRestartFromBeginning("play", null)
                } else {
                    Log.w(TAG, "play() 时播放器状态异常: ${e.message}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "play() 时发生未知异常: ${e.message}", e)
            }
        }
    }
    
    fun pause() {
        isPlaying = false
        if (!isManuallyPaused) {
            stopBufferCheck() // 非手动暂停才停止缓冲检查
        }
        stopProgressUpdate() // 停止进度更新
        hideLoading() // 暂停时不显示加载动画
        exoPlayer?.let { player ->
            // Mute immediately so background-buffered audio cannot leak
            player.volume = 0f
            player.pause()
        }
        if (isManuallyPaused) {
            showPlayOverlay()
        }
    }
    
    fun stop() {
        Log.d(TAG, "Stop requested")
        isPlaying = false
        stopBufferCheck() // 停止缓冲检查
        stopProgressUpdate() // 停止进度更新
        try {
            exoPlayer?.stop()
        } catch (e: IllegalStateException) {
            if (e.message?.contains("dead thread") == true ||
                e.cause?.message?.contains("dead thread") == true) {
                Log.w(TAG, "stop() 时检测到播放器内部线程已死亡，触发安全重启", e)
                handleDeadPlayerAndRestartFromBeginning("stop", null)
            } else {
                Log.w(TAG, "stop() 时播放器状态异常: ${e.message}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "stop() 时发生未知异常: ${e.message}", e)
        }
    }
    
    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        try {
            player.seekTo(positionMs)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("dead thread") == true ||
                e.cause?.message?.contains("dead thread") == true) {
                Log.w(TAG, "seekTo() 时检测到播放器内部线程已死亡，触发安全重启", e)
                handleDeadPlayerAndRestartFromBeginning("seekTo", positionMs)
            } else {
                Log.w(TAG, "seekTo() 时播放器状态异常: ${e.message}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "seekTo() 时发生未知异常: ${e.message}", e)
        }
    }
    
    fun getCurrentPosition(): Long {
        return exoPlayer?.currentPosition ?: 0L
    }
    
    fun getDuration(): Long {
        return exoPlayer?.duration ?: 0L
    }
    
    fun isPlaying(): Boolean {
        return exoPlayer?.isPlaying ?: false
    }

    /**
     * 设置播放速度
     * @param speed 播放速度倍数，1.0为正常速度，2.0为2倍速
     */
    fun setPlaybackSpeed(speed: Float) {
        currentPlaybackSpeed = speed
        exoPlayer?.setPlaybackSpeed(speed)
    }

    /**
     * 获取当前播放速度
     * @return 当前播放速度倍数
     */
    fun getPlaybackSpeed(): Float {
        return exoPlayer?.playbackParameters?.speed ?: 1.0f
    }

    /**
     * 重置播放速度为正常速度
     */
    fun resetPlaybackSpeed() {
        currentPlaybackSpeed = 1.0f
        setPlaybackSpeed(1.0f)
    }
    
    private fun showPlayOverlay() {
        playOverlayView.animate().cancel()
        if (playOverlayView.visibility != View.VISIBLE) {
            playOverlayView.alpha = 0f
            playOverlayView.visibility = View.VISIBLE
        }
        playOverlayView.animate()
            .alpha(1f)
            .setDuration(150)
            .start()
    }
    
    private fun hidePlayOverlay() {
        playOverlayView.animate().cancel()
        if (playOverlayView.visibility == View.VISIBLE) {
            playOverlayView.animate()
                .alpha(0f)
                .setDuration(150)
                .withEndAction {
                    playOverlayView.visibility = View.GONE
                }
                .start()
        } else {
            playOverlayView.visibility = View.GONE
            playOverlayView.alpha = 0f
        }
    }

    /**
     * 公共方法：显示暂停图标
     */
    fun showPauseIcon() {
        showPlayOverlay()
    }
    
    /**
     * 设置进度更新监听器
     */
    fun setProgressUpdateListener(listener: ProgressUpdateListener?) {
        progressUpdateListener = listener
    }

    /**
     * 设置视频播放完成监听器
     * 当视频播放完成（包括循环重播）时触发
     */
    fun setVideoCompletionListener(listener: VideoCompletionListener?) {
        completionListener = listener
    }
    
    /**
     * 开始进度更新
     */
    private fun startProgressUpdate() {
        stopProgressUpdate() // 先停止之前的更新
        
        progressUpdateRunnable = object : Runnable {
            override fun run() {
                exoPlayer?.let { player ->
                    val currentPosition = player.currentPosition
                    val duration = player.duration
                    
                    if (duration > 0) {
                        val progress = ((currentPosition * 100) / duration).toInt()
                        
                        // 通知外部监听器
                        progressUpdateListener?.onProgressUpdate(currentPosition, duration, progress)
                        
                        // 保存视频进度
                        currentVideo?.let { video ->
                            videoProgressManager.saveVideoProgress(video, currentPosition, duration, progress)
                        }

                        manualSeekPositionPending?.let { pending ->
                            if (abs(currentPosition - pending) <= SEEK_CONFIRMATION_THRESHOLD) {
                                Log.d(TAG, "✅ 已达到用户拖动的目标进度，清除待恢复标记")
                                manualSeekPositionPending = null
                            }
                        }
                    }
                }
                
                // 继续下一次更新
                progressUpdateHandler?.postDelayed(this, PROGRESS_UPDATE_INTERVAL)
            }
        }
        
        progressUpdateHandler?.post(progressUpdateRunnable!!)
    }
    
    /**
     * 停止进度更新
     */
    private fun stopProgressUpdate() {
        progressUpdateRunnable?.let { runnable ->
            progressUpdateHandler?.removeCallbacks(runnable)
        }
        progressUpdateRunnable = null
    }
    
    /**
     * 处理进度条拖动
     */
    fun seekToProgress(progress: Int) {
        exoPlayer?.let { player ->
            val duration = player.duration
            if (duration > 0) {
                val position = (duration * progress) / 100
                manualSeekPositionPending = position
                player.seekTo(position)
                progressUpdateListener?.onSeekRequested(position)
            } else {
            }
        } ?: run {
        }
    }
    
    /**
     * 检查视频是否已缓存
     */
    fun isVideoCached(video: Video): Boolean {
        return videoCacheManager.getCachedVideo(video.videoId.toString()) != null
    }
    
    /**
     * 恢复视频播放进度
     */
    private fun restoreVideoProgress() {
        manualSeekPositionPending?.let { pending ->
            applySeekWithDelay(pending)
            return
        }
        
        // 防止重复恢复进度
        if (hasRestoredProgress) {
            return
        }
        
        currentVideo?.let { video ->
            val savedProgress = videoProgressManager.getVideoProgress(video)
            if (savedProgress != null && videoProgressManager.shouldRestoreProgress(savedProgress)) {
                // 标记已恢复进度
                hasRestoredProgress = true
                manualSeekPositionPending = savedProgress.position
                
                applySeekWithDelay(savedProgress.position)
            }
        }
    }

    private fun applySeekWithDelay(targetPosition: Long) {
        postDelayed({
            exoPlayer?.let { player ->
                val duration = player.duration
                if (duration > 0 && targetPosition < duration) {
                    player.seekTo(targetPosition)
                } else {
                    Log.w(TAG, "applySeekWithDelay: 无法Seek，duration=$duration, target=$targetPosition")
                }
            }
        }, 100)
    }

    private fun shouldLogPlaybackState(playbackState: Int): Boolean {
        val now = System.currentTimeMillis()
        val shouldLog =
            playbackState != lastLoggedPlaybackState ||
                now - lastPlaybackStateLogTime >= STATE_LOG_THROTTLE_INTERVAL_MS
        if (shouldLog) {
            lastLoggedPlaybackState = playbackState
            lastPlaybackStateLogTime = now
        }
        return shouldLog
    }
    
    /**
     * 处理损坏的缓存文件
     */
    private fun handleCorruptedCache() {
        currentVideo?.let { video ->
            if (recoveringFromCacheError) {
                return
            }
            recoveringFromCacheError = true

            Log.w(TAG, "检测到缓存损坏，开始恢复流程: ${video.videoId}")

            // 停止当前播放，释放解码器资源
            exoPlayer?.let { player ->
                try {
                    player.stop()
                    player.clearMediaItems()
                } catch (e: Exception) { /* ignore */ }
            }

            retryCount = 0

            // 清除损坏文件并在后台静默重新下载，下次播放直接命中新缓存
            videoCacheManager.invalidateAndRedownload(video) { newPath ->
                Log.d(TAG, "视频重新下载完成: ${video.videoId}, 新路径=$newPath")
            }

            // 立即回退到网络流，让用户不感知中断
            postDelayed({
                if (currentVideo?.videoId == video.videoId) {
                    loadVideoWithPool(video, forceNetwork = true)
                }
            }, 500)
        }
    }
    
    /**
     * 处理解码器失败 - 获取新的播放器并重试
     */
    private fun handleDecoderFailure() {
        currentVideo?.let { video ->
            try {
                // 释放当前损坏的播放器
                exoPlayer?.let { playerPool.releasePlayer(it) }

                // 从池中获取新的播放器
                exoPlayer = playerPool.acquirePlayer()

                if (exoPlayer != null) {
                    playerView.player = exoPlayer
                    setupPlayerListener(exoPlayer!!)

                    // 延迟后重新加载视频
                    postDelayed({
                        loadVideoWithPool(video)
                    }, 1000)
                } else {
                    showThumbnail()
                    hideLoading()
                }
            } catch (e: Exception) {
                showThumbnail()
                hideLoading()
            }
        }
    }
    
    /**
     * 重试视频加载 - 优化版本
     */
    private fun retryVideoLoad() {
        if (retryCount < maxRetries) {
            retryCount++

            postDelayed({
                currentVideo?.let { video ->
                    // 缓存恢复期间跳过本地缓存，避免再次命中已知损坏的文件
                    if (recoveringFromCacheError) {
                        Log.d(TAG, "缓存恢复中，跳过本地缓存直接使用网络: ${video.videoId}")
                        loadVideoWithUrl(video.videoUrl ?: "")
                        return@postDelayed
                    }

                    val cachedVideo = videoCacheManager.getCachedVideo(video.videoId.toString())
                    if (cachedVideo != null && cachedVideo.localPath != null) {
                        loadVideoWithUrl(cachedVideo.localPath!!)
                    } else {
                        val videoUrl = if (retryCount <= fallbackVideoUrls.size) {
                            fallbackVideoUrls[retryCount - 1]
                        } else {
                            video.videoUrl ?: ""
                        }
                        Log.d(TAG, "使用备用视频源: $videoUrl")
                        loadVideoWithUrl(videoUrl)
                    }
                }
            }, 1000L * retryCount)
        } else {
            showThumbnail()
            hideLoading()
        }
    }
    
    /**
     * 下载视频到本地缓存后再播放
     * 如果本地缓存存在则直接播放
     * 如果本地缓存不存在则下载后播放（边下边播）
     */
    private fun downloadAndPlayFromCache(video: Video) {
        val videoId = video.videoId.toString()
        
        // 首先检查本地缓存是否存在
        val cachedPath = videoCacheManager.getVerifiedLocalCachePath(videoId)
        if (cachedPath != null) {
            Log.d(TAG, "本地缓存存在，直接播放: $videoId")
            loadVideoWithLocalPath(video, cachedPath)
            return
        }
        
        // 本地缓存不存在，下载到本地后播放
        Log.d(TAG, "本地缓存不存在，下载到本地后播放: $videoId")
        
        // 确保下载功能已启用
        videoCacheManager.restartDownloads()
        
        // 开始预加载视频
        videoCacheManager.preloadVideo(video)
        
        // 等待本地文件出现，最多等待 60 秒，超时后回退到网络流
        scope.launch {
            val cacheDirPath = videoCacheManager.getCacheDirPath() ?: run {
                Log.e(TAG, "缓存目录不可用，直接回退网络流: $videoId")
                withContext(Dispatchers.Main) {
                    if (currentVideo?.videoId?.toString() == videoId) {
                        loadVideoWithPool(video, forceNetwork = true)
                    }
                }
                return@launch
            }

            val cacheFile = java.io.File(cacheDirPath, "${videoId}.mp4")
            val maxWaitAttempts = 120 // 60 秒 (120 × 500ms)
            var attempts = 0

            while (!cacheFile.exists() && attempts < maxWaitAttempts) {
                delay(500)
                attempts++
                if (attempts % 40 == 0) {
                    Log.d(TAG, "等待下载: $videoId, 已等待${attempts / 2}秒")
                }
                if (currentVideo?.videoId?.toString() != videoId) {
                    Log.d(TAG, "视频已切换，取消等待: $videoId")
                    return@launch
                }
            }

            if (currentVideo?.videoId?.toString() != videoId) return@launch

            if (cacheFile.exists()) {
                Log.d(TAG, "下载完成，开始本地播放: $videoId")
                withContext(Dispatchers.Main) {
                    loadVideoWithLocalPath(video, cacheFile.absolutePath)
                }
            } else {
                // 超时：下载失败或网络问题，立即回退到网络流
                Log.w(TAG, "等待下载超时(${maxWaitAttempts / 2}s)，回退到网络流: $videoId")
                withContext(Dispatchers.Main) {
                    if (currentVideo?.videoId?.toString() == videoId) {
                        loadVideoWithPool(video, forceNetwork = true)
                    }
                }
            }
        }
    }
    
    /**
     * 使用本地缓存路径播放视频
     * 使用已有的exoPlayer，不再重复获取
     */
    private fun loadVideoWithLocalPath(video: Video, localPath: String) {
        var retryCount = 0
        val maxRetries = 3

        // 使用已有的播放器
        var player = exoPlayer

        while (retryCount < maxRetries) {
            try {
                // 如果没有可用的播放器，从池中获取
                if (player == null) {
                    player = playerPool.acquirePlayer() ?: run {
                        Log.e(TAG, "无法从池中获取播放器: ${video.videoId}")
                        showThumbnail()
                        hideLoading()
                        return
                    }
                    exoPlayer = player
                    playerView.player = player
                    setupPlayerListener(player)
                }

                val mediaItem = MediaItem.Builder()
                    .setUri(localPath)
                    .setMediaId(video.videoId.toString())
                    .setMimeType("video/mp4")
                    .build()

                if (player.mediaItemCount > 0) {
                    player.replaceMediaItem(0, mediaItem)
                } else {
                    player.setMediaItem(mediaItem)
                }

                player.setPlaybackSpeed(currentPlaybackSpeed)
                // Keep player muted; play() will unmute when this view is the active one
                player.volume = 0f
                player.prepare()
                // Do NOT call player.play() here — play() is driven by the caller (start())
                // so that preloaded/background videos never emit audio
                if (isPlaying) {
                    // The view was already marked as playing (start() was called before the
                    // cache file became available), so proceed to play now.
                    player.volume = 1.0f
                    player.play()
                }

                Log.d(TAG, "使用本地缓存准备: videoId=${video.videoId}, path=$localPath, willPlay=$isPlaying")
                return // 成功，直接返回

            } catch (e: IllegalStateException) {
                // 检查是否是 Handler 线程死亡错误
                if (e.message?.contains("dead thread") == true ||
                    e.cause?.message?.contains("dead thread") == true) {
                    Log.w(TAG, "播放器内部线程死亡，重试 $retryCount/$maxRetries: ${e.message}")
                    retryCount++

                    // 释放当前播放器并获取新的
                    player?.let { playerPool.releasePlayer(it) }
                    player = playerPool.acquirePlayer()
                    if (player != null) {
                        exoPlayer = player
                        playerView.player = player
                        setupPlayerListener(player)
                    }

                    if (retryCount < maxRetries) {
                        // 短暂等待后重试
                        Thread.sleep(100)
                        continue
                    }
                } else {
                    // 其他 IllegalStateException
                    Log.e(TAG, "本地缓存播放失败: ${e.message}")
                    break
                }
            } catch (e: Exception) {
                Log.e(TAG, "本地缓存播放失败，触发缓存恢复: ${e.message}")
                // 视为缓存损坏：清除文件、后台重新下载，立刻网络回退
                if (!recoveringFromCacheError) {
                    handleCorruptedCache()
                } else {
                    loadVideoWithPool(video, forceNetwork = true)
                }
                return
            }
        }

        // 所有重试都失败
        Log.e(TAG, "本地缓存播放失败，已达到最大重试次数")
        if (!recoveringFromCacheError) {
            handleCorruptedCache()
        } else {
            showThumbnail()
            hideLoading()
        }
    }
    
    /**
     * 使用 ExoPlayerPool 加载视频，实现真正的解码器复用
     * 使用已有的exoPlayer，不再重复获取
     */
    private fun loadVideoWithPool(video: Video, forceNetwork: Boolean = false) {
        try {

            // 设置超时机制，10秒后如果还在加载则隐藏加载动画
            postDelayed({
                if (loadingProgressBar.visibility == View.VISIBLE) {
                    hideLoading()
                }
            }, 10000)

            // 如果开发配置禁用了视频播放，跳过加载并显示缩略图
            if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
                Log.d(TAG, "网络视频播放被禁用，跳过 loadVideoWithPool: ${video.videoId}")
                showThumbnail()
                hideLoading()
                return
            }

            // 使用已有的播放器，如果为空则从池中获取
            var player = exoPlayer
            if (player == null) {
                player = playerPool.acquirePlayer()
                if (player == null) {
                    Log.e(TAG, "无法从池中获取播放器: ${video.videoId}")
                    showThumbnail()
                    hideLoading() // 确保隐藏加载动画
                    return
                }
                exoPlayer = player
                playerView.player = player
                setupPlayerListener(player)
            }

            // 重要：确保播放器有监听器
            setupPlayerListener(player)
            
            // 检查是否是同一个视频，如果是则直接播放
            val currentMediaItem = player.currentMediaItem
            val currentVideoId = currentMediaItem?.mediaId
            
            if (!forceNetwork && currentVideoId == video.videoId.toString()) {
                if (player.playbackState == Player.STATE_READY) {
                    player.play()
                    hideLoading() // 视频已就绪，隐藏加载动画
                    return
                }
            }
            
            // 优先检查本地缓存
            val verifiedLocalPath =
                if (forceNetwork) null else videoCacheManager.getVerifiedLocalCachePath(
                    video.videoId.toString()
                )
            val useCache = verifiedLocalPath != null
            val videoPath = if (useCache) {
                Log.d(TAG, "使用本地缓存视频: ${video.videoId}")
                verifiedLocalPath!!
            } else {
                if (forceNetwork) {
                } else {
                }
                // 异步预加载到缓存，确保后续可用
                videoCacheManager.preloadVideo(video)
                video.videoUrl
            }
            
            val mediaItem = MediaItem.Builder()
                .setUri(videoPath)
                .setMediaId(video.videoId.toString()) // 设置媒体ID用于比较
                .setMimeType("video/mp4") // 明确指定MIME类型，提高解析速度
                .build()
            
            // 优化：使用 replaceMediaItem 而不是 clearMediaItems + setMediaItem
            // 这样可以更好地复用解码器
            if (player.mediaItemCount > 0) {
                player.replaceMediaItem(0, mediaItem)
            } else {
                player.setMediaItem(mediaItem)
            }
            

            // 恢复之前设置的播放速度，解决软件解码速度过快和2倍速状态丢失的问题
            player.setPlaybackSpeed(currentPlaybackSpeed)

            player.prepare()
            
            // 检查媒体项信息
            if (player.mediaItemCount > 0) {
                val currentMediaItem = player.getMediaItemAt(0)
            }
            
            // 添加超时检查，如果5秒后还在BUFFERING状态，则尝试重新加载
            postDelayed({
                if (player.playbackState == Player.STATE_BUFFERING) {
                    handleDecoderFailure()
                }
            }, 5000)
            
        } catch (e: Exception) {
            
            // 根据异常类型决定处理方式
            when (e) {
                is java.io.IOException -> {
                    Log.w("ExoVideoView", "IO异常，可能是网络或文件问题")
                    retryVideoLoad()
                }
                is java.lang.IllegalStateException -> {
                    Log.w("ExoVideoView", "播放器状态异常，尝试重新创建")
                    handleDecoderFailure()
                }
                else -> {
                    Log.e("ExoVideoView", "未知异常，显示缩略图")
                    showThumbnail()
                    hideLoading()
                }
            }
        }
    }
    
    
    /**
     * 使用指定URL加载视频 - 优化版本
     */
    private fun loadVideoWithUrl(videoUrl: String) {
        exoPlayer?.let { player ->
            try {
                if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
                    Log.d(TAG, "网络视频播放被禁用，跳过 loadVideoWithUrl: $videoUrl")
                    showThumbnail()
                    return
                }
                Log.d(TAG, "加载视频: $videoUrl")
                
                // 优化：复用 ExoPlayer 实例，只重置状态
                if (player.playbackState != Player.STATE_IDLE) {
                    player.stop()
                }
                // 清除当前媒体项，准备加载新视频
                player.clearMediaItems()
                
                val mediaItem = MediaItem.Builder()
                    .setUri(videoUrl)
                    .setMimeType("video/mp4") // 明确指定MIME类型，提高解析速度
                    .build()
                
                player.setMediaItem(mediaItem)
                player.prepare()
                
            } catch (e: Exception) {
                Log.e("ExoVideoView", "加载视频失败: $videoUrl", e)
                retryVideoLoad()
            }
        }
    }
    
    private fun showThumbnail() {
        Log.d(TAG, "Showing thumbnail")
        thumbnailImageView.visibility = View.VISIBLE
        currentVideo?.let { video ->
            Glide.with(context)
                .load(video.cover)
                .placeholder(R.drawable.ic_video_placeholder)
                .error(R.drawable.ic_video_placeholder)
                .into(thumbnailImageView)
        }
    }
    
    /**
     * 智能缓冲检查 - 确保有足够的缓冲再开始播放
     */
    private fun startBufferCheck() {
        isWaitingForBuffer = true
        bufferStartTime = System.currentTimeMillis()
        
        // 获取动态缓冲参数
        val (minBufferPercentage, minBufferDuration) = getDynamicBufferParams()
        
        bufferCheckRunnable = object : Runnable {
            override fun run() {
                val player = exoPlayer ?: return
                val bufferedPercentage = player.bufferedPercentage
                val currentPosition = player.currentPosition
                val bufferedPosition = player.bufferedPosition
                val bufferedDuration = bufferedPosition - currentPosition
                val currentTime = System.currentTimeMillis()
                val elapsedTime = currentTime - bufferStartTime
                
                // 检查是否满足播放条件 - 使用动态参数
                val hasEnoughBuffer = bufferedPercentage >= minBufferPercentage || 
                                   bufferedDuration >= minBufferDuration ||
                                   elapsedTime >= 3000 // 减少等待时间到3秒
                
                if (hasEnoughBuffer && isWaitingForBuffer) {
                    isWaitingForBuffer = false
                    hideLoading()
                    
                    // 确保播放器开始播放（用户未手动暂停时）
                    if (!player.isPlaying && !isManuallyPaused) {
                        player.play()
                    }
                } else if (isWaitingForBuffer) {
                    // 大幅降低检查频率，减少主线程压力
                    bufferCheckHandler?.postDelayed(this, 500) // 每500ms检查一次
                }
            }
        }
        
        bufferCheckHandler?.post(bufferCheckRunnable!!)
    }
    
    /**
     * 停止缓冲检查
     */
    private fun stopBufferCheck() {
        isWaitingForBuffer = false
        bufferCheckRunnable?.let { runnable ->
            bufferCheckHandler?.removeCallbacks(runnable)
        }
    }
    
    /**
     * 检测网络状态，根据网络状况调整缓冲策略
     */
    private fun getNetworkType(): String {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return "UNKNOWN"
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return "UNKNOWN"
        
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "UNKNOWN"
        }
    }
    
    /**
     * 根据网络状况获取动态缓冲参数
     */
    private fun getDynamicBufferParams(): Pair<Int, Int> {
        val networkType = getNetworkType()
        
        return when (networkType) {
            "WIFI" -> Pair(3, 500) // WiFi: 3%缓冲，0.5秒时长，更激进
            "CELLULAR" -> Pair(10, 2000) // 移动网络: 10%缓冲，2秒时长
            "ETHERNET" -> Pair(2, 300) // 以太网: 2%缓冲，0.3秒时长
            else -> Pair(15, 3000) // 未知网络: 保守策略
        }
    }
    
    private fun hideThumbnail() {
        thumbnailImageView.visibility = View.GONE
    }
    
    private fun showLoading() {
        // 只有当前没有播放的情况下才显示加载动画
        if (isManuallyPaused || isPlaying) {
            loadingProgressBar.visibility = View.GONE
            return
        }
        loadingProgressBar.visibility = View.VISIBLE
    }
    
    private fun hideLoading() {
        loadingProgressBar.visibility = View.GONE
    }
    
    /**
     * 监控播放性能 - 最小化日志输出
     */
    private fun monitorPlaybackPerformance() {
        exoPlayer?.let { player ->
            val bufferedPercentage = player.bufferedPercentage
            
            // 只在严重问题时记录日志，避免主线程阻塞
            if (bufferedPercentage < 5 && player.isPlaying) {
                Log.w(TAG, "⚠️ 严重缓冲不足: $bufferedPercentage%")
            }
        }
    }

    /**
     * 处理“Handler on a dead thread”场景
     * 安全地丢弃损坏的播放器实例，并从头重新播放当前视频
     */
    private fun handleDeadPlayerAndRestartFromBeginning(source: String, failedPosition: Long?) {
        val video = currentVideo
        if (video == null) {
            Log.w(TAG, "handleDeadPlayerAndRestartFromBeginning 调用时 currentVideo 为空，来源: $source")
            exoPlayer = null
            isPrepared = false
            isPlaying = false
            hasRestoredProgress = false
            manualSeekPositionPending = null
            return
        }

        Log.w(
            TAG,
            "检测到 ExoPlayer 内部线程已死亡，执行安全重启: " +
                    "videoId=${video.videoId}, source=$source, failedPosition=$failedPosition"
        )

        // 1. 尝试从播放器池中清理损坏实例
        try {
            playerPool.cleanupCorruptedPlayer(video.videoId.toString())
        } catch (e: Exception) {
            Log.w(TAG, "清理损坏播放器失败: ${e.message}")
        }

        // 2. 清除已保存的播放进度，确保从头开始播放
        try {
            videoProgressManager.clearVideoProgress(video.videoId.toString())
        } catch (e: Exception) {
            Log.w(TAG, "清除视频进度失败: ${e.message}")
        }

        // 3. 重置本地状态
        exoPlayer = null
        isPrepared = false
        // 根据产品需求：如果恢复失败则从头重新播放，这里仍标记为应当播放
        isPlaying = true
        isManuallyPaused = false
        hasRestoredProgress = false
        manualSeekPositionPending = null
        recoveringFromCacheError = false

        // 4. 在主线程重新加载并从头播放（优先使用本地缓存，其次网络）
        post {
            showLoading()
            Log.d(
                TAG,
                "因播放器异常，重新从头加载并播放视频: videoId=${video.videoId}, source=$source"
            )
            downloadAndPlayFromCache(video)
        }
    }
    
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Log.d(TAG, "Detached from window, releasing player")

        try {
            // 停止缓冲检查
            stopBufferCheck()

            // 停止进度更新
            stopProgressUpdate()

            // 停止播放
            exoPlayer?.let { player ->
                try {
                    player.stop()
                    player.playWhenReady = false
                } catch (e: Exception) {
                    Log.w(TAG, "停止播放时出错: ${e.message}")
                }
            }

            // 释放播放器资源，返回池中供复用
            exoPlayer?.let { player ->
                Log.d(TAG, "释放播放器到池中")
                try {
                    playerPool.releasePlayer(player)
                } catch (e: Exception) {
                    Log.w(TAG, "释放播放器时出错: ${e.message}")
                }
            }

            // 清理播放器引用
            exoPlayer = null
            playerListener = null
            currentVideo = null
            isPrepared = false
            isPlaying = false
            hasTriggeredEndCallback = false

            Log.d(TAG, "播放器资源清理完成")
        } catch (e: Exception) {
            Log.e(TAG, "清理播放器资源时出错", e)
        }
    }
    
    /**
     * 真正释放播放器资源 - 只在应用退出时调用
     */
    fun releasePlayer() {
        Log.d(TAG, "Releasing ExoPlayer resources")
        // 将播放器返回到池中，而不是直接释放
        exoPlayer?.let { player ->
            playerPool.releasePlayer(player)
        }

        // 清理引用
        exoPlayer = null
        playerListener = null
        currentVideo = null
        isPrepared = false
        isPlaying = false
        hasTriggeredEndCallback = false
    }
    
    /**
     * 强制清理多余播放器
     */
    fun cleanupExcessPlayers() {
        Log.d(TAG, "强制清理多余播放器")
        try {
            playerPool.forceCleanupExcessPlayers()
            Log.d(TAG, "多余播放器清理完成")
        } catch (e: Exception) {
            Log.e(TAG, "清理多余播放器时出错", e)
        }
    }
    
    /**
     * 获取播放器池状态
     */
    fun getPlayerPoolStatus(): String {
        return try {
            playerPool.getDetailedPoolStatus()
        } catch (e: Exception) {
            Log.e(TAG, "获取播放器池状态时出错", e)
            "获取状态失败: ${e.message}"
        }
    }
    
    /**
     * 打印播放器池状态到日志
     */
    fun logPlayerPoolStatus() {
        try {
            val status = playerPool.getDetailedPoolStatus()
            Log.d(TAG, status)
        } catch (e: Exception) {
            Log.e(TAG, "打印播放器池状态时出错", e)
        }
    }

    /**
     * 强制清理播放器和所有相关资源
     * 用于页面切换时彻底清理资源
     */
    fun forceCleanup() {
        Log.d(TAG, "强制清理ExoVideoView资源")

        // 停止所有定时任务
        stopProgressUpdate()
        stopBufferCheck()

        // 取消所有postDelayed任务
        removeCallbacks(null)

        // 释放播放器回池中
        exoPlayer?.let { player ->
            try {
                playerPool.releasePlayer(player)
                Log.d(TAG, "播放器已释放回池中")
            } catch (e: Exception) {
                Log.e(TAG, "释放播放器时出错", e)
            }
        }
        exoPlayer = null

        // 清理引用
        playerListener = null
        currentVideo = null
        isPrepared = false
        isPlaying = false
        retryCount = 0
        hasRestoredProgress = false
        manualSeekPositionPending = null
        isManuallyPaused = false
        hasTriggeredEndCallback = false

        // 隐藏加载和显示封面
        hideLoading()
        showThumbnail()

        Log.d(TAG, "ExoVideoView强制清理完成")
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
    }
}