package com.tiktok.android_app.utils

import android.content.Context
import android.util.Log
import com.tiktok.android_app.TikTokApplication
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.BehaviorRequest
import com.tiktok.android_app.network.BehaviorResponse
import com.tiktok.android_app.network.BehaviorType
import com.tiktok.android_app.network.RecommendApiService
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

/**
 * 行为上报管理器
 * 负责实时上报用户行为（观看、点赞、收藏、分享、评论）
 * 支持批量上报和实时上报
 */
object BehaviorReporter {
    private const val TAG = "BehaviorReporter"

    private var recommendApiService: RecommendApiService? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // 批量上报缓存
    private val behaviorCache = ConcurrentHashMap<Long, MutableList<BehaviorRequest>>()

    // 上报间隔（毫秒）
    private val REPORT_INTERVAL = 5000L // 5秒

    // 当前用户ID
    private var currentUserId: Long = 0

    // 会话ID
    private var sessionId: String = ""

    // 是否正在上报
    private var isReporting = false

    // 应用上下文（用于获取设备信息和位置信息）
    private var appContext: Context? = null

    // 设备信息缓存
    private var cachedDeviceInfo: String = "{}"

    // 位置信息缓存
    private var cachedLocationInfo: String = "{}"

    /**
     * 初始化行为上报器
     */
    fun initialize(context: Context) {
        try {
            recommendApiService = ApiClient.createRecommendService(RecommendApiService::class.java)
            // 生成会话ID
            sessionId = java.util.UUID.randomUUID().toString()
            appContext = context.applicationContext
            // 收集设备信息
            cachedDeviceInfo = DeviceInfoCollector.collectDeviceInfo(appContext!!)
            // 收集位置信息
            cachedLocationInfo = DeviceInfoCollector.collectLocationInfo(appContext!!)
            Log.d(TAG, "BehaviorReporter initialized with session: $sessionId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize BehaviorReporter", e)
        }
    }

    /**
     * 刷新设备信息和位置信息
     */
    fun refreshDeviceAndLocationInfo() {
        appContext?.let { context ->
            cachedDeviceInfo = DeviceInfoCollector.collectDeviceInfo(context)
            cachedLocationInfo = DeviceInfoCollector.collectLocationInfo(context)
            Log.d(TAG, "Device and location info refreshed")
        }
    }
    
    /**
     * 设置当前用户ID
     */
    fun setCurrentUser(userId: Long) {
        currentUserId = userId
        Log.d(TAG, "Current user set: $userId")
    }
    
    /**
     * 上报观看行为
     * @param videoId 视频ID
     * @param watchDuration 观看时长（秒）
     * @param watchProgress 观看进度（0.0-1.0）
     * @param isCompleted 是否看完：0-未看完，1-已看完
     */
    fun reportWatch(
        videoId: Long,
        watchDuration: Int,
        watchProgress: Float,
        isCompleted: Int
    ) {
        if (currentUserId <= 0) {
            Log.w(TAG, "User not logged in, skip reporting")
            return
        }

        val request = BehaviorRequest(
            userId = currentUserId,
            videoId = videoId,
            behaviorType = BehaviorType.WATCH,
            watchDuration = watchDuration,
            watchProgress = watchProgress,
            isCompleted = isCompleted,
            sessionId = sessionId,
            source = "app",
            deviceInfo = cachedDeviceInfo,
            locationInfo = cachedLocationInfo
        )

        // 实时上报
        scope.launch {
            reportBehavior(request)
        }

        // 同时缓存用于批量上报
        addToCache(videoId, request)
    }
    
    /**
     * 上报点赞行为
     */
    fun reportLike(videoId: Long) {
        if (currentUserId <= 0) return

        scope.launch {
            val request = BehaviorRequest(
                userId = currentUserId,
                videoId = videoId,
                behaviorType = BehaviorType.LIKE,
                sessionId = sessionId,
                source = "app",
                deviceInfo = cachedDeviceInfo,
                locationInfo = cachedLocationInfo
            )
            reportBehavior(request)
        }
    }

    /**
     * 上报取消点赞
     */
    fun reportUnlike(videoId: Long) {
        // 取消点赞不上报
    }

    /**
     * 上报收藏行为
     */
    fun reportCollect(videoId: Long) {
        if (currentUserId <= 0) return

        scope.launch {
            val request = BehaviorRequest(
                userId = currentUserId,
                videoId = videoId,
                behaviorType = BehaviorType.COLLECT,
                sessionId = sessionId,
                source = "app",
                deviceInfo = cachedDeviceInfo,
                locationInfo = cachedLocationInfo
            )
            reportBehavior(request)
        }
    }

    /**
     * 上报分享行为
     * @param videoId 视频ID
     * @param shareType 分享类型：1-分享给好友，2-生成分享链接，3-分享到其他平台
     */
    fun reportShare(videoId: Long, shareType: Int = 1) {
        if (currentUserId <= 0) return

        scope.launch {
            val request = BehaviorRequest(
                userId = currentUserId,
                videoId = videoId,
                behaviorType = BehaviorType.SHARE,
                sessionId = sessionId,
                source = "app",
                deviceInfo = cachedDeviceInfo,
                locationInfo = cachedLocationInfo,
                shareType = shareType  // 添加分享类型
            )
            reportBehavior(request)
        }
    }

    /**
     * 上报评论行为
     */
    fun reportComment(videoId: Long) {
        if (currentUserId <= 0) return

        scope.launch {
            val request = BehaviorRequest(
                userId = currentUserId,
                videoId = videoId,
                behaviorType = BehaviorType.COMMENT,
                sessionId = sessionId,
                source = "app",
                deviceInfo = cachedDeviceInfo,
                locationInfo = cachedLocationInfo
            )
            reportBehavior(request)
        }
    }

    /**
     * 上报完整观看（看完）
     */
    fun reportComplete(videoId: Long, watchDuration: Int) {
        if (currentUserId <= 0) return

        scope.launch {
            val request = BehaviorRequest(
                userId = currentUserId,
                videoId = videoId,
                behaviorType = BehaviorType.COMPLETE,
                watchDuration = watchDuration,
                isCompleted = 1,
                sessionId = sessionId,
                source = "app",
                deviceInfo = cachedDeviceInfo,
                locationInfo = cachedLocationInfo
            )
            reportBehavior(request)
        }
    }
    
    /**
     * 添加到缓存
     */
    private fun addToCache(videoId: Long, request: BehaviorRequest) {
        val list = behaviorCache.getOrPut(videoId) { mutableListOf() }
        synchronized(list) {
            list.add(request)
            // 限制缓存大小
            if (list.size > 100) {
                list.removeAt(0)
            }
        }
    }
    
    /**
     * 执行行为上报
     */
    private suspend fun reportBehavior(request: BehaviorRequest) {
        try {
            val service = recommendApiService ?: return
            
            val response = when (request.behaviorType) {
                BehaviorType.WATCH -> service.recordWatchBehavior(request)
                BehaviorType.LIKE -> service.recordLikeBehavior(request)
                BehaviorType.COLLECT -> service.recordCollectBehavior(request)
                BehaviorType.SHARE -> service.recordShareBehavior(request)
                BehaviorType.COMMENT -> service.recordCommentBehavior(request)
                else -> service.reportBehavior(request)
            }
            
            if (response.isSuccessful) {
                Log.d(TAG, "Behavior reported successfully: type=${request.behaviorType}, video=${request.videoId}")
            } else {
                Log.w(TAG, "Behavior report failed: ${response.code()}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reporting behavior", e)
        }
    }
    
    /**
     * 批量上报缓存的行为
     */
    fun flushCache() {
        if (isReporting || behaviorCache.isEmpty()) return
        
        scope.launch {
            isReporting = true
            try {
                // 先收集所有请求，然后在synchronized块外执行上报
                val allRequests = mutableListOf<BehaviorRequest>()
                behaviorCache.forEach { (videoId, requests) ->
                    synchronized(requests) {
                        allRequests.addAll(requests)
                    }
                }
                
                // 在协程中执行上报
                allRequests.forEach { request ->
                    reportBehavior(request)
                }
                
                behaviorCache.clear()
            } finally {
                isReporting = false
            }
        }
    }
    
    /**
     * 获取观看历史
     */
    fun getWatchHistory(): List<Long> {
        return behaviorCache.keys().toList()
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        scope.cancel()
        behaviorCache.clear()
    }
    
    /**
     * 开始定时批量上报
     */
    fun startPeriodicReport() {
        scope.launch {
            while (isActive) {
                delay(REPORT_INTERVAL)
                flushCache()
            }
        }
    }
}
