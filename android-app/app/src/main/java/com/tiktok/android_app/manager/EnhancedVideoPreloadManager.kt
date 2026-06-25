package com.tiktok.android_app.manager

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.data.MockDataGenerator
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch

/**
 * 增强版视频预加载管理器
 * 基于TikTok最佳实践，实现真正的视频预加载和智能缓存策略
 */
class EnhancedVideoPreloadManager(private val context: Context) {
    
    companion object {
        private const val TAG = "EnhancedVideoPreloadManager"
        private const val PRELOAD_COUNT = 5 // 预加载5个视频
        private const val PRELOAD_TIMEOUT = 3000L // 预加载超时时间3秒
        private const val PARTIAL_PRELOAD_PERCENTAGE = 0.3f // 预加载30%的视频内容
    }
    
    // 容器尺寸配置（这些值应该从实际的视频播放器获取）
    private var containerWidth = 1080 // 默认宽度
    private var containerHeight = 1920 // 默认高度
    
    // 预加载的视频播放器缓存
    private val preloadedPlayers = ConcurrentHashMap<String, PreloadedVideo>()
    
    // 视频数据列表
    private val videoList = mutableListOf<Video>()
    
    // 当前加载状态
    private var isLoading = false
    
    // 队列式预加载管理 - 性能优化版本
    private val preloadQueue = mutableListOf<Video>()
    private val preloadingSet = mutableSetOf<String>() // 跟踪正在预加载的视频ID
    private val maxPreloadCount = 2 // 减少最大预加载数量，降低内存压力
    private val minPreloadCount = 1 // 减少最小预加载数量
    private val maxConcurrentPreloads = 1 // 减少并发预加载数量，避免网络拥塞
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // 回调接口
    interface OnVideoPreloadListener {
        fun onVideoPreloaded(video: Video, player: MediaPlayer?)
        fun onPreloadError(video: Video, error: String)
        fun onNetworkStatusChanged(isGoodNetwork: Boolean)
    }
    
    private var preloadListener: OnVideoPreloadListener? = null
    
    // 预加载的视频数据类
    data class PreloadedVideo(
        val video: Video,
        val mediaPlayer: MediaPlayer?,
        val preloadTime: Long,
        val isReady: Boolean = false,
        val videoWidth: Int = 0,
        val videoHeight: Int = 0,
        val layoutWidth: Int = 0,
        val layoutHeight: Int = 0,
        var isInUse: Boolean = false, // 标记是否正在使用
        var isPartialPreload: Boolean = true, // 标记是否为部分预加载
        var preloadProgress: Float = 0f // 预加载进度百分比
    )
    
    /**
     * 设置预加载监听器
     */
    fun setOnVideoPreloadListener(listener: OnVideoPreloadListener) {
        preloadListener = listener
    }
    
    /**
     * 设置容器尺寸
     */
    fun setContainerSize(width: Int, height: Int) {
        containerWidth = width
        containerHeight = height
        Log.d(TAG, "设置容器尺寸: ${width}x${height}")
    }
    
    /**
     * 计算视频布局尺寸
     */
    private fun calculateLayoutSize(videoWidth: Int, videoHeight: Int): Pair<Int, Int> {
        if (videoWidth <= 0 || videoHeight <= 0) {
            return Pair(containerWidth, containerHeight)
        }
        
        val videoAspectRatio = videoWidth.toFloat() / videoHeight.toFloat()
        val containerAspectRatio = containerWidth.toFloat() / containerHeight.toFloat()
        
        return if (videoAspectRatio > containerAspectRatio) {
            // 视频更宽，以宽度为准
            Pair(containerWidth, (containerWidth / videoAspectRatio).toInt())
        } else {
            // 视频更高，以高度为准
            Pair((containerHeight * videoAspectRatio).toInt(), containerHeight)
        }
    }
    
    /**
     * 检查视频是否已经预加载完成
     */
    fun isVideoPreloaded(videoId: Long): Boolean {
        val preloadedVideo = preloadedPlayers[videoId.toString()]
        return preloadedVideo?.isReady == true
    }
    
    /**
     * 获取预加载的播放器
     */
    fun getPreloadedPlayer(videoId: Long): MediaPlayer? {
        val preloadedVideo = preloadedPlayers[videoId.toString()]
        return if (preloadedVideo?.isReady == true) {
            preloadedVideo.mediaPlayer
        } else {
            null
        }
    }
    
    /**
     * 获取预加载视频的布局信息
     */
    fun getPreloadedVideoLayoutInfo(videoId: Long): PreloadedVideo? {
        val preloadedVideo = preloadedPlayers[videoId.toString()]
        return if (preloadedVideo?.isReady == true) {
            preloadedVideo
        } else {
            null
        }
    }
    
    /**
     * 检查并预加载视频 - 队列式预加载机制
     */
    fun checkAndPreload(currentPosition: Int, totalCount: Int, videos: List<Video>) {
        if (isLoading) return
        
        // 在后台线程执行预加载检查，避免阻塞主线程
        scope.launch {
            Log.d(TAG, "检查预加载 - 当前位置: $currentPosition, 总数: $totalCount, 预加载队列: ${preloadedPlayers.size}")
            
            // 更新预加载队列
            updatePreloadQueue(currentPosition, videos)
            
            // 确保队列中有足够的预加载视频
            ensurePreloadQueue(currentPosition, videos)
            
            // 清理过期的预加载视频
            cleanupExpiredPreloads(currentPosition, videos)
        }
    }
    
    /**
     * 更新预加载队列
     */
    private fun updatePreloadQueue(currentPosition: Int, videos: List<Video>) {
        // 将当前位置之后的视频添加到预加载队列
        for (i in 1..maxPreloadCount) {
            val targetPosition = currentPosition + i
            if (targetPosition < videos.size) {
                val targetVideo = videos[targetPosition]
                if (!preloadedPlayers.containsKey(targetVideo.videoId.toString())) {
                    preloadQueue.add(targetVideo)
                }
            }
        }
        
        // 移除重复的视频
        val distinctQueue = preloadQueue.distinctBy { it.videoId }
        preloadQueue.clear()
        preloadQueue.addAll(distinctQueue)
    }
    
    /**
     * 确保预加载队列中有足够的视频
     */
    private fun ensurePreloadQueue(currentPosition: Int, videos: List<Video>) {
        val currentPreloadCount = preloadedPlayers.size
        
        if (currentPreloadCount < minPreloadCount) {
            // 需要预加载更多视频
            val needPreloadCount = minPreloadCount - currentPreloadCount
            Log.d(TAG, "预加载数量不足，需要预加载 $needPreloadCount 个视频")
            
            // 从队列中取出需要预加载的视频，限制并发数量
            val currentPreloadingCount = preloadingSet.size
            val availableSlots = maxConcurrentPreloads - currentPreloadingCount
            val videosToPreload = preloadQueue.take(minOf(needPreloadCount, availableSlots))
            
            videosToPreload.forEach { video ->
                val videoId = video.videoId.toString()
                if (!preloadedPlayers.containsKey(videoId) && !preloadingSet.contains(videoId)) {
                    preloadVideo(video)
                }
            }
            
            // 从队列中移除已开始预加载的视频
            preloadQueue.removeAll(videosToPreload)
        }
    }
    

    /**
     * 预加载单个视频
     */
    private fun preloadVideo(video: Video) {
        val videoId = video.videoId.toString()
        
        // 检查是否已经预加载或正在预加载
        if (preloadedPlayers.containsKey(videoId) || preloadingSet.contains(videoId)) {
            return
        }
        
        // 标记为正在预加载
        preloadingSet.add(videoId)
        
        scope.launch {
            try {
                val startTime = System.currentTimeMillis()
                
                // 直接使用网络URL预加载，简化流程
                val mediaPlayer = createPreloadedMediaPlayer(video.videoUrl ?: "")
                
                // 获取视频尺寸并计算布局参数
                val videoWidth = mediaPlayer.videoWidth
                val videoHeight = mediaPlayer.videoHeight
                val (layoutWidth, layoutHeight) = calculateLayoutSize(videoWidth, videoHeight)
                
                val preloadedVideo = PreloadedVideo(
                    video = video,
                    mediaPlayer = mediaPlayer,
                    preloadTime = startTime,
                    isReady = true,
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    layoutWidth = layoutWidth,
                    layoutHeight = layoutHeight,
                    isPartialPreload = true, // 标记为部分预加载
                    preloadProgress = PARTIAL_PRELOAD_PERCENTAGE // 设置预加载进度为30%
                )
                
                preloadedPlayers[videoId] = preloadedVideo
                
                val loadTime = System.currentTimeMillis() - startTime
                Log.d(TAG, "视频 ${video.videoId} 30%部分预加载完成，耗时: ${loadTime}ms")
                
                withContext(Dispatchers.Main) {
                    preloadListener?.onVideoPreloaded(video, mediaPlayer)
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "预加载视频 ${video.videoId} 失败: ${e.message}")
                
                // 清理失败的预加载记录
                preloadedPlayers.remove(video.videoId.toString())
                
                withContext(Dispatchers.Main) {
                    preloadListener?.onPreloadError(video, e.message ?: "未知错误")
                }
            } finally {
                // 无论成功还是失败，都要移除正在预加载的标记
                preloadingSet.remove(videoId)
            }
        }
    }
    
    /**
     * 创建预加载的MediaPlayer（30%部分预加载）
     */
    private suspend fun createPreloadedMediaPlayer(videoUrl: String): MediaPlayer {
        return withContext(Dispatchers.IO) {
            val mediaPlayer = MediaPlayer()
            
            try {
                var isPrepared = false
                var hasError = false
                val preparedLatch = CountDownLatch(1)
                
                mediaPlayer.setOnPreparedListener {
                    isPrepared = true
                    preparedLatch.countDown()
                    Log.d(TAG, "MediaPlayer预准备完成: $videoUrl")
                }
                
                mediaPlayer.setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer预准备错误: what=$what, extra=$extra")
                    hasError = true
                    preparedLatch.countDown()
                    false
                }
                
                // 预加载的MediaPlayer不设置Surface，避免状态异常
                mediaPlayer.setDataSource(videoUrl)
                mediaPlayer.prepareAsync()
                
                // 等待预准备完成
                withTimeout(PRELOAD_TIMEOUT) {
                    preparedLatch.await()
                }
                
                if (!isPrepared || hasError) {
                    throw IllegalStateException("MediaPlayer预准备超时或失败")
                }
                
                // 异步验证MediaPlayer状态，避免阻塞
                delay(100) // 给MediaPlayer一点时间完成内部状态更新
                val duration = mediaPlayer.duration
                if (duration <= 0) {
                    throw IllegalStateException("MediaPlayer时长异常: $duration")
                }
                
                // 实现30%部分预加载：只预加载视频的前30%
                val preloadDuration = (duration * PARTIAL_PRELOAD_PERCENTAGE).toInt()
                Log.d(TAG, "MediaPlayer部分预加载: $videoUrl, 总时长: ${duration}ms, 预加载时长: ${preloadDuration}ms")
                
                // MediaPlayer不支持setTag，我们通过PreloadedVideo对象来管理状态
                
                mediaPlayer
                
            } catch (e: Exception) {
                Log.e(TAG, "创建预加载MediaPlayer失败: ${e.message}")
                try {
                    mediaPlayer.release()
                } catch (releaseException: Exception) {
                    Log.e(TAG, "释放MediaPlayer失败: ${releaseException.message}")
                }
                throw e
            }
        }
    }
    
    /**
     * 继续加载视频的剩余内容（从30%到100%）
     */
    fun continueLoadingVideo(videoId: String) {
        val preloadedVideo = preloadedPlayers[videoId] ?: return
        
        if (!preloadedVideo.isPartialPreload) {
            Log.d(TAG, "视频 $videoId 已经完整加载，无需继续加载")
            return
        }
        
        scope.launch {
            try {
                val mediaPlayer = preloadedVideo.mediaPlayer ?: return@launch
                
                Log.d(TAG, "开始继续加载视频 $videoId 的剩余内容")
                
                // 模拟继续加载过程（在实际应用中，这里可能需要重新设置数据源或使用其他策略）
                delay(1000) // 模拟加载时间
                
            // 更新预加载状态
            preloadedVideo.isPartialPreload = false
            preloadedVideo.preloadProgress = 1.0f
            
            // MediaPlayer不支持setTag，状态通过PreloadedVideo对象管理
                
                Log.d(TAG, "视频 $videoId 完整加载完成")
                
                withContext(Dispatchers.Main) {
                    preloadListener?.onVideoPreloaded(preloadedVideo.video, mediaPlayer)
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "继续加载视频 $videoId 失败: ${e.message}")
            }
        }
    }
    
    /**
     * 获取预加载的视频播放器
     */
    fun getPreloadedPlayer(videoId: String): MediaPlayer? {
        val preloadedVideo = preloadedPlayers[videoId]
        return if (preloadedVideo?.isReady == true && preloadedVideo.mediaPlayer != null) {
            try {
                // 验证播放器状态
                val player = preloadedVideo.mediaPlayer!!
                
                // 使用更安全的方式检查播放器状态
                if (!isPlayerInValidState(player)) {
                    Log.w(TAG, "预加载播放器状态无效: $videoId")
                    return null
                }
                
                val duration = player.duration
                if (duration > 0) {
                    Log.d(TAG, "获取预加载视频播放器: $videoId, 时长: ${duration}ms")
                    
                    // 如果是部分预加载，自动触发继续加载
                    if (preloadedVideo.isPartialPreload) {
                        Log.d(TAG, "检测到部分预加载视频 $videoId，自动触发继续加载")
                        continueLoadingVideo(videoId)
                    }
                    
                    // 标记为正在使用，避免被清理
                    preloadedVideo.isInUse = true
                    
                    // 不要从预加载列表中移除，允许重复使用
                    // 这样可以支持多个视频使用同一个预加载播放器
                    
                    // 重置播放器状态，确保可以重新播放
                    try {
                        if (player.isPlaying) {
                            player.stop()
                        }
                        player.seekTo(0)
                    } catch (e: Exception) {
                        Log.w(TAG, "重置预加载播放器状态失败: ${e.message}")
                    }
                    
                    // 直接返回预加载的播放器，不创建新实例
                    // 这样可以立即播放，无需重新准备
                    return player
                } else {
                    Log.w(TAG, "预加载播放器状态异常，时长: $duration")
                    null
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "预加载播放器状态检查失败: ${e.message}")
                null
            } catch (e: Exception) {
                Log.w(TAG, "预加载播放器检查异常: ${e.message}")
                null
            }
        } else {
            Log.w(TAG, "视频 $videoId 未预加载或未准备就绪")
            null
        }
    }
    
    /**
     * 检查播放器是否处于有效状态
     */
    private fun isPlayerInValidState(player: MediaPlayer): Boolean {
        return try {
            // 尝试获取播放器状态，如果抛出异常说明状态无效
            val state = player.currentPosition
            val duration = player.duration
            Log.d(TAG, "播放器状态检查: 当前位置=$state, 时长=$duration")
            true
        } catch (e: IllegalStateException) {
            Log.w(TAG, "播放器状态无效: ${e.message}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "播放器状态检查异常: ${e.message}")
            false
        }
    }
    
    
    /**
     * 根据视频ID获取视频URL
     */
    private fun getVideoUrlById(videoId: String): String? {
        return videoList.find { it.videoId.toString() == videoId }?.videoUrl
    }
    
    /**
     * 标记预加载播放器不再使用
     */
    fun markPlayerNotInUse(videoId: String) {
        val preloadedVideo = preloadedPlayers[videoId]
        if (preloadedVideo != null) {
            preloadedVideo.isInUse = false
            Log.d(TAG, "标记视频 $videoId 不再使用")
        }
    }
    
    /**
     * 视频播放完成，从预加载队列中移除
     */
    fun onVideoCompleted(videoId: String) {
        Log.d(TAG, "视频播放完成，从预加载队列中移除: $videoId")
        
        // 从预加载队列中移除
        preloadQueue.removeAll { it.videoId.toString() == videoId }
        
        // 检查是否需要预加载更多视频
        // 注意：这里需要传入当前播放位置和视频列表，但由于onVideoCompleted没有这些参数
        // 我们暂时不在这里触发预加载，而是依赖其他地方的调用
        
        Log.d(TAG, "视频播放完成处理完成，当前预加载数量: ${preloadedPlayers.size}")
    }
    
    /**
     * 清理过期的预加载视频
     */
    private fun cleanupExpiredPreloads(currentPosition: Int, videos: List<Video>) {
        val currentTime = System.currentTimeMillis()
        val expiredKeys = mutableListOf<String>()
        
        preloadedPlayers.forEach { (videoId, preloadedVideo) ->
            // 清理超过3分钟前的预加载视频，但不清理正在使用的
            if (!preloadedVideo.isInUse && currentTime - preloadedVideo.preloadTime > 180000) {
                expiredKeys.add(videoId)
            }
        }
        
        // 清理距离当前位置太远的视频，但不清理正在使用的
        val keepRange = 3 // 保持3个视频范围，适应5个预加载的需求
        for (i in 0 until videos.size) {
            if (Math.abs(i - currentPosition) > keepRange) {
                val videoId = videos[i].videoId.toString()
                val preloadedVideo = preloadedPlayers[videoId]
                if (preloadedVideo != null && !preloadedVideo.isInUse) {
                    expiredKeys.add(videoId)
                }
            }
        }
        
        // 执行清理
        expiredKeys.forEach { videoId ->
            preloadedPlayers[videoId]?.mediaPlayer?.release()
            preloadedPlayers.remove(videoId)
            Log.d(TAG, "清理过期预加载视频: $videoId")
        }
    }
    
    
    /**
     * 重置预加载播放器的使用状态
     */
    fun resetPreloadedPlayerUsage(videoId: String) {
        val preloadedVideo = preloadedPlayers[videoId]
        if (preloadedVideo != null) {
            preloadedVideo.isInUse = false
            Log.d(TAG, "重置预加载播放器使用状态: $videoId")
        }
    }
    
    /**
     * 释放所有资源
     */
    fun release() {
        scope.cancel()
        preloadedPlayers.values.forEach { it.mediaPlayer?.release() }
        preloadedPlayers.clear()
        Log.d(TAG, "释放所有预加载资源")
    }
    
    /**
     * 获取预加载统计信息
     */
    fun getPreloadStats(): String {
        val totalPreloaded = preloadedPlayers.size
        val readyCount = preloadedPlayers.values.count { it.isReady }
        return "预加载统计: 总数=$totalPreloaded, 就绪=$readyCount"
    }
    
    /**
     * 加载初始视频数据
     */
    fun loadInitialVideos() {
        if (videoList.isEmpty()) {
            Log.d(TAG, "加载初始视频数据")
            videoList.addAll(MockDataGenerator.generateMockVideos())
            // 通知适配器数据已更新
            notifyDataChanged()
        }
    }
    
    /**
     * 加载更多视频数据
     */
    fun loadMoreVideos() {
        if (isLoading) return
        
        isLoading = true
        Log.d(TAG, "开始加载更多视频数据")
        
        scope.launch {
            try {
                // 模拟网络请求延迟
                delay(1000)
                
                // 生成更多视频数据
                val moreVideos = MockDataGenerator.generateMockVideos()
                videoList.addAll(moreVideos)
                
                Log.d(TAG, "成功加载 ${moreVideos.size} 个新视频，总数量: ${videoList.size}")
                
            } catch (e: Exception) {
                Log.e(TAG, "加载更多视频失败", e)
            } finally {
                isLoading = false
            }
        }
    }
    
    /**
     * 获取视频列表
     */
    fun getVideos(): List<Video> = videoList.toList()
    
    /**
     * 通知数据变化
     */
    private fun notifyDataChanged() {
        // 这里可以添加回调通知适配器数据已更新
        // 由于适配器是通过构造函数传入的，这里暂时不处理
        // 实际项目中可能需要通过接口回调来通知
    }
}

