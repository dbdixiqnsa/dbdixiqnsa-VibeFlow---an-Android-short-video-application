package com.tiktok.android_app.manager

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.tiktok.android_app.model.Video
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 视频播放进度管理器
 * 负责保存和恢复视频的播放进度
 */
class VideoProgressManager private constructor(private val context: Context) {
    
    companion object {
        private const val TAG = "VideoProgressManager"
        private const val PREFS_NAME = "video_progress_prefs"
        private const val PROGRESS_KEY_PREFIX = "video_progress_"
        private const val LAST_POSITION_KEY_PREFIX = "last_position_"
        
        // 进度保存的最小间隔（毫秒）
        private const val MIN_SAVE_INTERVAL = 2000L
        
        // 进度保存的最小进度差（百分比）
        private const val MIN_PROGRESS_DIFF = 5
        
        @Volatile
        private var INSTANCE: VideoProgressManager? = null
        
        fun getInstance(context: Context): VideoProgressManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VideoProgressManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    // SharedPreferences用于持久化存储
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    
    // 内存缓存，提高访问速度
    private val progressCache = ConcurrentHashMap<String, VideoProgress>()
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // 进度保存防抖机制
    private val pendingSaves = ConcurrentHashMap<String, Long>()
    
    /**
     * 视频进度数据类
     */
    data class VideoProgress(
        val videoId: String,
        val position: Long,        // 播放位置（毫秒）
        val duration: Long,        // 视频总时长（毫秒）
        val progress: Int,         // 播放进度（百分比）
        val lastUpdateTime: Long,  // 最后更新时间
        val watchCount: Int = 1    // 观看次数
    ) {
        /**
         * 转换为JSON字符串
         */
        fun toJsonString(): String {
            return JSONObject().apply {
                put("videoId", videoId)
                put("position", position)
                put("duration", duration)
                put("progress", progress)
                put("lastUpdateTime", lastUpdateTime)
                put("watchCount", watchCount)
            }.toString()
        }
        
        companion object {
            /**
             * 从JSON字符串创建VideoProgress
             */
            fun fromJsonString(jsonString: String): VideoProgress? {
                return try {
                    val json = JSONObject(jsonString)
                    VideoProgress(
                        videoId = json.getString("videoId"),
                        position = json.getLong("position"),
                        duration = json.getLong("duration"),
                        progress = json.getInt("progress"),
                        lastUpdateTime = json.getLong("lastUpdateTime"),
                        watchCount = json.optInt("watchCount", 1)
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "解析VideoProgress失败: $jsonString", e)
                    null
                }
            }
        }
    }
    
    /**
     * 保存视频播放进度
     */
    fun saveVideoProgress(video: Video, position: Long, duration: Long, progress: Int) {
        val videoId = video.videoId.toString()
        val currentTime = System.currentTimeMillis()
        
        // 获取当前进度
        val currentProgress = progressCache[videoId]
        
        // 防抖检查：如果进度变化太小或时间间隔太短，则不保存
        if (currentProgress != null) {
            val timeDiff = currentTime - currentProgress.lastUpdateTime
            val progressDiff = kotlin.math.abs(progress - currentProgress.progress)
            
            if (timeDiff < MIN_SAVE_INTERVAL && progressDiff < MIN_PROGRESS_DIFF) {
                return
            }
        }
        
        // 创建新的进度数据
        val videoProgress = VideoProgress(
            videoId = videoId,
            position = position,
            duration = duration,
            progress = progress,
            lastUpdateTime = currentTime,
            watchCount = (currentProgress?.watchCount ?: 0) + 1
        )
        
        // 更新内存缓存
        progressCache[videoId] = videoProgress
        
        // 异步保存到磁盘
        scope.launch {
            saveProgressToDisk(videoProgress)
        }
        
        Log.d(TAG, "保存视频进度: $videoId, 位置: ${position}ms, 进度: ${progress}%")
    }
    
    /**
     * 获取视频播放进度
     */
    fun getVideoProgress(videoId: String): VideoProgress? {
        // 首先从内存缓存获取
        val cachedProgress = progressCache[videoId]
        if (cachedProgress != null) {
            Log.d(TAG, "从内存缓存获取进度: $videoId")
            return cachedProgress
        }
        
        // 从磁盘加载
        val diskProgress = runBlocking {
            loadProgressFromDisk(videoId)
        }
        if (diskProgress != null) {
            // 加载到内存缓存
            progressCache[videoId] = diskProgress
            Log.d(TAG, "从磁盘加载进度: $videoId")
        }
        
        return diskProgress
    }
    
    /**
     * 获取视频播放进度（通过Video对象）
     */
    fun getVideoProgress(video: Video): VideoProgress? {
        return getVideoProgress(video.videoId.toString())
    }
    
    /**
     * 清除视频进度
     */
    fun clearVideoProgress(videoId: String) {
        // 从内存缓存移除
        progressCache.remove(videoId)
        
        // 从磁盘移除
        scope.launch {
            prefs.edit().remove(PROGRESS_KEY_PREFIX + videoId).apply()
            Log.d(TAG, "清除视频进度: $videoId")
        }
    }
    
    /**
     * 清除所有视频进度
     */
    fun clearAllProgress() {
        // 清空内存缓存
        progressCache.clear()
        
        // 清空磁盘存储
        scope.launch {
            prefs.edit().clear().apply()
            Log.d(TAG, "清除所有视频进度")
        }
    }
    
    /**
     * 获取所有已保存进度的视频ID列表
     */
    fun getAllProgressedVideoIds(): List<String> {
        val allKeys = prefs.all.keys
        return allKeys.filter { it.startsWith(PROGRESS_KEY_PREFIX) }
            .map { it.removePrefix(PROGRESS_KEY_PREFIX) }
    }
    
    /**
     * 获取进度统计信息
     */
    fun getProgressStats(): Map<String, Any> {
        val allProgress = getAllProgressedVideoIds().mapNotNull { videoId ->
            getVideoProgress(videoId)
        }
        
        return mapOf(
            "totalVideos" to allProgress.size,
            "averageProgress" to if (allProgress.isNotEmpty()) {
                allProgress.map { it.progress }.average()
            } else 0.0,
            "mostWatchedVideo" to (allProgress.maxByOrNull { it.watchCount }?.videoId ?: ""),
            "recentlyWatched" to allProgress.sortedByDescending { it.lastUpdateTime }
                .take(5)
                .map { it.videoId }
        )
    }
    
    /**
     * 保存进度到磁盘
     */
    private suspend fun saveProgressToDisk(progress: VideoProgress) {
        withContext(Dispatchers.IO) {
            try {
                val key = PROGRESS_KEY_PREFIX + progress.videoId
                prefs.edit()
                    .putString(key, progress.toJsonString())
                    .apply()
                
                Log.d(TAG, "进度已保存到磁盘: ${progress.videoId}")
            } catch (e: Exception) {
                Log.e(TAG, "保存进度到磁盘失败: ${progress.videoId}", e)
            }
        }
    }
    
    /**
     * 从磁盘加载进度
     */
    private suspend fun loadProgressFromDisk(videoId: String): VideoProgress? {
        return withContext(Dispatchers.IO) {
            try {
                val key = PROGRESS_KEY_PREFIX + videoId
                val jsonString = prefs.getString(key, null)
                
                if (jsonString != null) {
                    VideoProgress.fromJsonString(jsonString)
                } else {
                    null
                }
            } catch (e: Exception) {
                Log.e(TAG, "从磁盘加载进度失败: $videoId", e)
                null
            }
        }
    }
    
    /**
     * 检查是否应该恢复进度
     * 如果进度小于5%或大于95%，则不恢复
     */
    fun shouldRestoreProgress(progress: VideoProgress): Boolean {
        return progress.progress in 5..95
    }
    
    /**
     * 预加载所有进度到内存缓存
     */
    fun preloadAllProgress() {
        scope.launch {
            try {
                val allKeys = prefs.all.keys
                val progressKeys = allKeys.filter { it.startsWith(PROGRESS_KEY_PREFIX) }
                
                progressKeys.forEach { key ->
                    val videoId = key.removePrefix(PROGRESS_KEY_PREFIX)
                    val progress = loadProgressFromDisk(videoId)
                    if (progress != null) {
                        progressCache[videoId] = progress
                    }
                }
                
                Log.d(TAG, "预加载了 ${progressKeys.size} 个视频的进度")
            } catch (e: Exception) {
                Log.e(TAG, "预加载进度失败", e)
            }
        }
    }
}
