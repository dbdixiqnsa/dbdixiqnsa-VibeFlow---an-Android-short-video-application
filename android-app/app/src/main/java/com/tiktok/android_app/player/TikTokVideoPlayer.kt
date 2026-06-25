package com.tiktok.android_app.player

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.common.util.UnstableApi
import com.bumptech.glide.Glide
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.manager.VideoCacheManager
import com.tiktok.android_app.manager.ExoPlayerPool
import com.tiktok.android_app.utils.DevModeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * TikTok风格的视频播放器
 * 简化的核心播放组件，专注于视频播放功能
 */
@UnstableApi
class TikTokVideoPlayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    companion object {
        private const val TAG = "TikTokVideoPlayer"
    }

    // UI组件
    private var playerView: PlayerView
    private var thumbnailImageView: ImageView
    private var loadingProgressBar: ProgressBar
    private var playOverlayView: ImageView

    // 播放器状态
    private var exoPlayer: ExoPlayer? = null
    private var currentVideo: Video? = null
    // 公开属性：获取当前视频ID
    val currentVideoId: Long? get() = currentVideo?.videoId
    private var isPrepared = false
    private var isPlaying = false
    private var isManuallyPaused = false
    
    // 视频缓存管理器
    private val videoCacheManager by lazy { VideoCacheManager.getInstance(context) }
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // 监听器
    var onVideoPrepared: (() -> Unit)? = null
    var onVideoError: ((Exception) -> Unit)? = null
    var onPlaybackStateChanged: ((Boolean) -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.widget_tiktok_video_player, this, true)
        playerView = findViewById(R.id.playerView)
        thumbnailImageView = findViewById(R.id.thumbnailImageView)
        loadingProgressBar = findViewById(R.id.loadingProgressBar)
        playOverlayView = findViewById(R.id.playOverlayView)

        setupPlayer()
        setupUI()
    }

    /**
     * 设置播放器
     */
    private fun setupPlayer() {
        // 获取播放器实例（从ExoPlayerPool中，与首页使用相同的池）
        exoPlayer = ExoPlayerPool.getInstance(context).acquirePlayer()

        if (exoPlayer != null) {
            playerView.player = exoPlayer

            // 配置播放器
            exoPlayer?.let { player ->
                player.repeatMode = Player.REPEAT_MODE_ONE
                player.playWhenReady = false
                // 初始音量设为0，避免预加载视频时播放声音
                player.volume = 0f

                // 设置监听器
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_READY -> {
                                isPrepared = true
                                hideLoading()
                                hideThumbnail()
                                onVideoPrepared?.invoke()
                            }
                            Player.STATE_BUFFERING -> {
                                showLoading()
                            }
                            Player.STATE_ENDED -> {
                                // 循环播放
                                player.seekTo(0)
                                player.play()
                            }
                        }
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                        onPlaybackStateChanged?.invoke(playing)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "Player error: ${error.message}", error)
                        showThumbnail()
                        hideLoading()
                        onVideoError?.invoke(error)
                    }
                })
            }
        }

        // 配置PlayerView
        playerView.useController = false
        playerView.setKeepContentOnPlayerReset(true)
    }

    /**
     * 设置UI
     */
    private fun setupUI() {
        // 初始状态
        thumbnailImageView.visibility = View.VISIBLE
        loadingProgressBar.visibility = View.GONE
        playOverlayView.visibility = View.GONE
        playerView.visibility = View.VISIBLE
    }

    /**
     * 设置视频数据
     * 优先使用本地缓存，如果没有缓存则下载到本地后播放
     */
    fun setVideo(video: Video) {
        Log.d(TAG, "setVideo called: videoId=${video.videoId}, videoUrl=${video.videoUrl}")

        // 在设置新视频前，先停止并重置播放器状态
        exoPlayer?.let { player ->
            try {
                player.stop()
                player.clearMediaItems()
            } catch (e: Exception) {
                Log.w(TAG, "重置播放器失败: ${e.message}")
            }
        }

        currentVideo = video
        isPrepared = false

        // 显示缩略图
        showThumbnail()

        if (!DevModeConfig.ENABLE_VIDEO_PLAYBACK) {
            Log.d(TAG, "网络视频播放已被禁用（DevMode），跳过 setVideo: ${video.videoId}")
            return
        }

        // 优先使用本地缓存，本地缓存不存在则下载到本地后播放
        downloadAndPlayFromCache(video)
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
            Log.d(TAG, "本地缓存存在，直接播放: $videoId, path=$cachedPath")
            loadVideoWithLocalPath(video, cachedPath)
            return
        }
        
        // 本地缓存不存在，下载到本地后播放
        Log.d(TAG, "本地缓存不存在，下载到本地后播放: $videoId")
        
        // 确保下载功能已启用
        videoCacheManager.restartDownloads()
        
        // 开始预加载视频
        videoCacheManager.preloadVideo(video)
        
        // 等待本地文件出现（支持边下边播）
        scope.launch {
            // 检查缓存目录是否可用
            val cacheDirPath = videoCacheManager.getCacheDirPath()
            if (cacheDirPath == null) {
                Log.e(TAG, "缓存目录不可用，等待下载完成: $videoId")
                // 继续等待，不使用网络播放
            }
            
            val cacheFilePath = videoCacheManager.getCacheFilePath(videoId)
            if (cacheFilePath == null) {
                Log.e(TAG, "缓存路径不可用，等待下载完成: $videoId")
                // 继续等待，不使用网络播放
            } else {
                val cacheFile = java.io.File(cacheFilePath)
                var attempts = 0
                // 无限等待直到文件存在（支持边下边播）
                while (!cacheFile.exists()) {
                    delay(500) // 每500ms检查一次
                    attempts++
                    // 每30秒打印一次日志
                    if (attempts % 60 == 0) {
                        Log.d(TAG, "等待视频下载完成: $videoId, 已等待${attempts * 500 / 1000}秒")
                    }
                }
                
                if (cacheFile.exists()) {
                    Log.d(TAG, "本地文件已存在，开始播放: $videoId")
                    loadVideoWithLocalPath(video, cacheFile.absolutePath)
                    return@launch
                }
            }
            
            // 如果上面的逻辑没有返回，继续等待文件
            val finalCacheDirPath = videoCacheManager.getCacheDirPath() ?: return@launch
            val finalCacheFile = java.io.File(finalCacheDirPath, "${videoId}.mp4")
            var finalAttempts = 0
            while (!finalCacheFile.exists()) {
                delay(500)
                finalAttempts++
                if (finalAttempts % 60 == 0) {
                    Log.d(TAG, "等待视频下载完成: $videoId, 已等待${finalAttempts * 500 / 1000}秒")
                }
            }
            
            if (finalCacheFile.exists()) {
                Log.d(TAG, "本地文件已存在，开始播放: $videoId")
                loadVideoWithLocalPath(video, finalCacheFile.absolutePath)
            }
        }
    }
    
    // 是否应该自动播放
    var autoPlayEnabled = false
    
    /**
     * 使用本地缓存路径播放视频
     */
    private fun loadVideoWithLocalPath(video: Video, localPath: String) {
        try {
            exoPlayer?.let { player ->
                val mediaItem = MediaItem.Builder()
                    .setUri(localPath)
                    .setMediaId(video.videoId.toString())
                    .build()

                player.setMediaItem(mediaItem)
                player.prepare()
                
                // 只有在自动播放启用时才播放
                if (autoPlayEnabled) {
                    player.volume = 1.0f  // 启用自动播放时恢复音量
                    player.play()
                } else {
                    player.pause()
                    player.volume = 0f  // 不自动播放时关闭音量
                }
                
                Log.d(TAG, "使用本地缓存播放: videoId=${video.videoId}, path=$localPath, autoPlayEnabled=$autoPlayEnabled")
            }
        } catch (e: Exception) {
            Log.e(TAG, "本地缓存播放失败: ${e.message}")
            // 后备：尝试网络播放
            loadVideoWithNetwork(video)
        }
    }
    
    /**
     * 使用网络 URL 播放视频（后备方案）
     */
    private fun loadVideoWithNetwork(video: Video) {
        try {
            exoPlayer?.let { player ->
                val mediaItem = MediaItem.Builder()
                    .setUri(video.videoUrl)
                    .setMediaId(video.videoId.toString())
                    .build()

                player.setMediaItem(mediaItem)
                player.prepare()
                
                // 只有在自动播放启用时才播放
                if (autoPlayEnabled) {
                    player.volume = 1.0f  // 启用自动播放时恢复音量
                    player.play()
                } else {
                    player.pause()
                    player.volume = 0f  // 不自动播放时关闭音量
                }
                
                Log.d(TAG, "使用网络播放: videoId=${video.videoId}, autoPlayEnabled=$autoPlayEnabled")
            }
        } catch (e: Exception) {
            Log.e(TAG, "网络播放失败: ${e.message}")
            onVideoError?.invoke(e)
        }
    }

    /**
     * 开始播放
     */
    fun play() {
        if (!isManuallyPaused) {
            // 恢复音量并播放
            exoPlayer?.volume = 1.0f
            exoPlayer?.play()
        }
    }

    /**
     * 暂停播放
     */
    fun pause() {
        // 暂停时关闭音量，避免声音继续播放
        exoPlayer?.volume = 0f
        exoPlayer?.pause()
    }

    /**
     * 隐藏播放覆盖图标
     */
    fun hidePlayOverlay() {
        playOverlayView.removeCallbacks(null)
        playOverlayView.animate()
            .alpha(0f)
            .setDuration(100)
            .withEndAction {
                playOverlayView.visibility = View.GONE
            }
            .start()
    }

    /**
     * 显示暂停图标（暂停时显示播放图标，提示用户可以点击播放）
     * 图标会一直显示，直到用户点击播放
     */
    fun showPauseIcon() {
        // 暂停时显示播放图标
        playOverlayView.setImageResource(R.drawable.ic_play_overlay)
        playOverlayView.visibility = View.VISIBLE
        playOverlayView.alpha = 1f
        // 不自动隐藏，保持显示直到用户点击播放
    }

    /**
     * 显示播放图标
     */
    fun showPlayIcon() {
        playOverlayView.setImageResource(R.drawable.ic_play_overlay)
        playOverlayView.visibility = View.VISIBLE
        playOverlayView.alpha = 1f
        
        // 1.5秒后自动隐藏
        postDelayed({
            hidePlayOverlay()
        }, 1500)
    }

    /**
     * 停止播放
     */
    fun stop() {
        exoPlayer?.stop()
        isPlaying = false
    }

    /**
     * 释放资源
     */
    fun release() {
        exoPlayer?.let { player ->
            player.stop()
            player.clearMediaItems()
            ExoPlayerPool.getInstance(context).releasePlayer(player)
        }
        exoPlayer = null
        currentVideo = null
        isPrepared = false
        isPlaying = false
    }

    /**
     * 获取当前播放位置
     */
    fun getCurrentPosition(): Long {
        return exoPlayer?.currentPosition ?: 0L
    }

    /**
     * 获取视频时长
     */
    fun getDuration(): Long {
        return exoPlayer?.duration ?: 0L
    }
    
    /**
     * 跳转到指定进度（百分比 0-100）
     */
    fun seekToProgress(progress: Int) {
        exoPlayer?.let { player ->
            val duration = player.duration
            if (duration > 0) {
                val position = (duration * progress / 100)
                player.seekTo(position)
            }
        }
    }

    /**
     * 是否正在播放
     */
    fun isPlaying(): Boolean {
        return isPlaying
    }

    /**
     * 显示缩略图
     * 优先显示封面，如果没有封面则显示视频第一帧
     */
    private fun showThumbnail() {
        thumbnailImageView.visibility = View.VISIBLE
        currentVideo?.let { video ->
            // 优先使用封面
            var imageUrl = video.cover
            
            // 如果没有封面，尝试使用视频URL生成第一帧截图
            if (imageUrl.isNullOrBlank() && !video.videoUrl.isNullOrBlank()) {
                val videoUrl = video.videoUrl
                if (videoUrl.contains("oss-cn-") || videoUrl.contains("aliyuncs.com")) {
                    // 阿里云OSS视频，使用截图功能
                    val separator = if (videoUrl.contains("?")) "&" else "?"
                    imageUrl = "$videoUrl${separator}x-oss-process=video/snapshot,t_0,f_jpg"
                }
            }
            
            if (!imageUrl.isNullOrBlank()) {
                Glide.with(context)
                    .load(imageUrl)
                    .into(thumbnailImageView)
            } else {
                // 没有封面也没有有效的视频URL，显示黑色背景
                thumbnailImageView.setImageDrawable(null)
                thumbnailImageView.setBackgroundColor(android.graphics.Color.BLACK)
            }
        }
    }

    /**
     * 隐藏缩略图
     */
    private fun hideThumbnail() {
        thumbnailImageView.visibility = View.GONE
    }

    /**
     * 显示加载动画
     */
    private fun showLoading() {
        if (!isManuallyPaused) {
            loadingProgressBar.visibility = View.VISIBLE
        }
    }

    /**
     * 隐藏加载动画
     */
    private fun hideLoading() {
        loadingProgressBar.visibility = View.GONE
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        release()
    }
}
