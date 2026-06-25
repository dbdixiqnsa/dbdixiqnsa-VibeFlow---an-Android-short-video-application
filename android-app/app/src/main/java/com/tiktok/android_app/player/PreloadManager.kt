package com.tiktok.android_app.player

import android.content.Context
import android.util.Log
import com.tiktok.android_app.model.Video
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * TikTok视频预缓存管理器
 * 模拟网络请求，实现智能预缓存
 */
class PreloadManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "PreloadManager"
        private const val PRELOAD_DISTANCE = 2 // 预缓存前后2个视频
        private const val CACHE_DIR = "tiktok_cache"

        @Volatile
        private var INSTANCE: PreloadManager? = null

        fun getInstance(context: Context): PreloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PreloadManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // 缓存目录
    private val cacheDir = File(context.cacheDir, CACHE_DIR).apply {
        if (!exists()) mkdirs()
    }

    // 预缓存任务映射
    private val preloadTasks = ConcurrentHashMap<String, Job>()

    // 内存缓存（简单的URL到本地路径映射）
    private val memoryCache = ConcurrentHashMap<String, String>()

    init {
        // 启动时清理过期缓存
        cleanupExpiredCache()
    }

    /**
     * 预缓存指定位置的视频
     */
    fun preloadVideos(videos: List<Video>, currentPosition: Int) {
        // 取消之前的预缓存任务
        preloadTasks.values.forEach { it.cancel() }
        preloadTasks.clear()

        // 计算需要预缓存的范围
        val startIndex = maxOf(0, currentPosition - PRELOAD_DISTANCE)
        val endIndex = minOf(videos.size - 1, currentPosition + PRELOAD_DISTANCE)

        // 启动新的预缓存任务
        for (i in startIndex..endIndex) {
            if (i != currentPosition) { // 不预缓存当前正在播放的视频
                val video = videos[i]
                preloadVideo(video)
            }
        }
    }

    /**
     * 预缓存单个视频
     */
    private fun preloadVideo(video: Video) {
        val videoId = video.videoId.toString()

        // 如果已经在预缓存中，跳过
        if (preloadTasks.containsKey(videoId)) {
            return
        }

        // 如果已经缓存，跳过
        if (isVideoCached(videoId)) {
            return
        }

        val job = scope.launch {
            try {
                Log.d(TAG, "开始预缓存视频: $videoId")

                // 模拟网络延迟
                delay(100)

                // 下载视频（实际项目中这里会调用真实的下载逻辑）
                val localPath = simulateDownload(video)
                if (localPath != null) {
                    video.videoUrl?.let { memoryCache[it] = localPath }
                    Log.d(TAG, "预缓存完成: $videoId -> $localPath")
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(TAG, "预缓存失败: $videoId", e)
                }
            } finally {
                preloadTasks.remove(videoId)
            }
        }

        preloadTasks[videoId] = job
    }

    /**
     * 获取缓存的视频路径
     */
    fun getCachedVideoPath(videoUrl: String): String? {
        return memoryCache[videoUrl]
    }

    /**
     * 检查视频是否已缓存
     */
    fun isVideoCached(videoId: String): Boolean {
        return memoryCache.containsKey(videoId)
    }

    /**
     * 取消所有预缓存任务
     */
    fun cancelAllPreloads() {
        preloadTasks.values.forEach { it.cancel() }
        preloadTasks.clear()
    }

    /**
     * 模拟下载过程（实际项目中会实现真实的下载）
     * 现在直接返回原始URL，跳过本地缓存模拟
     */
    private suspend fun simulateDownload(video: Video): String? {
        return withContext(Dispatchers.IO) {
            try {
                // 模拟网络请求延迟
                delay(200)

                // 直接返回原始视频URL（跳过本地缓存）
                // 在生产环境中，这里应该下载并缓存视频文件
                video.videoUrl
            } catch (e: Exception) {
                Log.e(TAG, "预缓存失败: ${video.videoId}", e)
                null
            }
        }
    }

    /**
     * 清理过期缓存
     */
    private fun cleanupExpiredCache() {
        scope.launch {
            try {
                val currentTime = System.currentTimeMillis()
                val expireTime = 24 * 60 * 60 * 1000L // 24小时

                cacheDir.listFiles()?.forEach { file ->
                    if (currentTime - file.lastModified() > expireTime) {
                        file.delete()
                        Log.d(TAG, "清理过期缓存文件: ${file.name}")
                    }
                }

                // 限制缓存大小
                limitCacheSize()
            } catch (e: Exception) {
                Log.e(TAG, "清理缓存失败", e)
            }
        }
    }

    /**
     * 限制缓存大小
     */
    private fun limitCacheSize() {
        val maxCacheSize = 100 * 1024 * 1024L // 100MB
        val files = cacheDir.listFiles()?.sortedBy { it.lastModified() } ?: return

        var totalSize = 0L
        val filesToDelete = mutableListOf<File>()

        for (file in files.reversed()) { // 从新到旧遍历
            totalSize += file.length()
            if (totalSize > maxCacheSize) {
                filesToDelete.add(file)
            }
        }

        filesToDelete.forEach { file ->
            file.delete()
            Log.d(TAG, "删除缓存文件以控制大小: ${file.name}")
        }
    }

    /**
     * 释放资源
     */
    fun release() {
        scope.cancel()
        memoryCache.clear()
        preloadTasks.clear()
    }
}
