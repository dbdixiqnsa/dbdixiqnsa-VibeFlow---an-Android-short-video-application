package com.tiktok.android_app.manager

import android.content.Context
import android.util.Log
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.model.User
import com.tiktok.android_app.utils.DevModeConfig
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*

/**
 * 视频缓存管理器
 * 实现内存和磁盘缓存，优化视频加载性能
 */
class VideoCacheManager private constructor(private val context: Context) {
    
    companion object {
        private const val TAG = "TikTokVideoCache"
        private const val CACHE_DIR_NAME = "video_cache"
        // 堆内存占用超过此比例时触发 LRU 淘汰，正常情况下内存缓存无上限
        private const val HEAP_PRESSURE_THRESHOLD = 0.80
        
        @Volatile
        private var INSTANCE: VideoCacheManager? = null
        
        fun getInstance(context: Context): VideoCacheManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VideoCacheManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    // 内存缓存 - 使用 LinkedHashMap 维护 LRU 访问顺序，无固定条数上限
    // 仅在 JVM 堆占用超过 HEAP_PRESSURE_THRESHOLD 时才触发 LRU 淘汰
    private val memoryCache = LinkedHashMap<String, CachedVideoData>(64, 0.75f, true)
    
    // 缓存访问顺序记录（用于 LRU）
    private val cacheAccessOrder = LinkedHashMap<String, Long>()

    // 永久视频 ID 注册表 —— 从不被 LRU 淘汰，记录所有曾经出现过的视频 ID
    private val watchedVideoIds = LinkedHashSet<String>()
    
    // 磁盘缓存目录
    private val cacheDir = File(context.cacheDir, CACHE_DIR_NAME)
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // 缓存统计
    private var memoryHitCount = 0
    private var memoryMissCount = 0
    private var diskHitCount = 0
    private var diskMissCount = 0
    
    // 下载状态管理
    @Volatile
    private var isDownloadPaused = false

    // 正在进行的下载任务映射 (videoId -> Job)
    private val activeDownloadJobs = ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    
    init {
        // 确保缓存目录存在
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        
        // 清理过期的磁盘缓存
        cleanupExpiredDiskCache()
        
        // 如果在开发模式下禁用了预加载或缓存，初始就暂停下载以避免任何网络请求
        if (!DevModeConfig.ENABLE_VIDEO_PRELOAD || !DevModeConfig.ENABLE_VIDEO_CACHE) {
            Log.d(TAG, "开发模式：视频预加载或缓存被禁用，初始化为已暂停下载状态")
            isDownloadPaused = true
        }
    }
    
    /**
     * 判断当前 JVM 堆是否处于压力状态（使用率 > HEAP_PRESSURE_THRESHOLD）
     */
    private fun isHeapUnderPressure(): Boolean {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        val max = runtime.maxMemory()
        return used.toDouble() / max.toDouble() > HEAP_PRESSURE_THRESHOLD
    }

    /**
     * 缓存视频数据类
     */
    data class CachedVideoData(
        val video: Video,
        val localPath: String?,
        val cacheTime: Long,
        val fileSize: Long = 0
    )
    
    /**
     * 获取缓存的视频数据
     */
    fun getCachedVideo(videoId: String): CachedVideoData? {
        // 首先检查内存缓存
        synchronized(memoryCache) {
            val memoryData = memoryCache[videoId]
            if (memoryData != null) {
                if (memoryData.localPath == null || isCacheFileUsable(File(memoryData.localPath))) {
                    memoryHitCount++
                    // 更新访问顺序
                    cacheAccessOrder[videoId] = System.currentTimeMillis()
                    Log.d(TAG, "内存缓存命中: $videoId")
                    return memoryData
                } else {
                    Log.w(TAG, "内存缓存引用的文件不可用，移除: $videoId")
                    memoryCache.remove(videoId)
                    cacheAccessOrder.remove(videoId)
                }
            }
        }
        
        memoryMissCount++
        
        // 检查磁盘缓存
        val diskData = getDiskCachedVideo(videoId)
        if (diskData != null) {
            diskHitCount++
            Log.d(TAG, "磁盘缓存命中: $videoId")
            
            // 将磁盘缓存数据加载到内存缓存
            synchronized(memoryCache) {
                memoryCache[videoId] = diskData
                cacheAccessOrder[videoId] = System.currentTimeMillis()
            }
            return diskData
        }
        
        diskMissCount++
        return null
    }
    
    /**
     * 缓存视频数据
     */
    fun cacheVideo(video: Video, localPath: String? = null) {
        val videoId = video.videoId.toString()
        val cachedData = CachedVideoData(
            video = video,
            localPath = localPath,
            cacheTime = System.currentTimeMillis(),
            fileSize = localPath?.let { File(it).length() } ?: 0
        )

        // 注册到永久 ID 注册表（不受 LRU 影响）
        synchronized(watchedVideoIds) {
            watchedVideoIds.add(videoId)
        }

        // 添加到内存缓存（无固定条数上限，仅在堆压力超过阈值时触发 LRU 淘汰）
        // 淘汰只移除内存数据，磁盘文件和 watchedVideoIds ID 永远保留
        synchronized(memoryCache) {
            while (isHeapUnderPressure() && memoryCache.isNotEmpty()) {
                val eldestKey = cacheAccessOrder.keys.firstOrNull()
                if (eldestKey != null) {
                    memoryCache.remove(eldestKey)
                    cacheAccessOrder.remove(eldestKey)
                    Log.d(TAG, "LRU淘汰内存缓存(堆压力): $eldestKey (磁盘文件与 ID 保留)")
                } else break
            }

            memoryCache[videoId] = cachedData
            cacheAccessOrder[videoId] = System.currentTimeMillis()
        }
        
        // 如果提供了本地路径，也保存到磁盘缓存
        if (localPath != null) {
            saveToDiskCache(videoId, cachedData)
        }
        
        Log.d(TAG, "缓存视频: $videoId")
    }
    
    /**
     * 预加载视频到缓存
     */
    fun preloadVideo(video: Video) {
        val videoId = video.videoId.toString()

        // 如果开发配置禁用了预加载，直接跳过，避免网络请求
        if (!DevModeConfig.ENABLE_VIDEO_PRELOAD) {
            Log.d(TAG, "预加载已禁用（开发模式），跳过: $videoId")
            return
        }

        // 如果已经在下载中，跳过
        if (activeDownloadJobs.containsKey(videoId)) {
            Log.d(TAG, "视频已在下载中，跳过预加载: $videoId")
            return
        }

        val job = scope.launch {
            try {
                // 检查下载是否被暂停
                if (isDownloadPaused) {
                    Log.d(TAG, "下载已暂停，取消预加载: $videoId")
                    return@launch
                }
                
                // 检查是否已经缓存
                if (getCachedVideo(videoId) != null) {
                    Log.d(TAG, "视频已缓存，跳过预加载: $videoId")
                    return@launch
                }
                
                // 下载视频到本地缓存
                val localPath = downloadVideoToCache(video.videoUrl ?: "", videoId)
                if (localPath != null) {
                    cacheVideo(video, localPath)
                } else {
                    // 预加载失败，静默处理
                }

            } catch (e: Exception) {
                // 预加载失败，静默处理
                Log.e(TAG, "预加载视频失败: $videoId", e)
            } finally {
                // 清理任务记录
                activeDownloadJobs.remove(videoId)
            }
        }

        activeDownloadJobs[videoId] = job
    }
    
    /**
     * 下载视频到缓存目录
     */
    private suspend fun downloadVideoToCache(videoUrl: String, videoId: String): String? {
        return withContext(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val url = URL(videoUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.connectTimeout = 10000
                connection.readTimeout = 30000
                connection.doInput = true
                
                // 获取文件大小（如果服务器支持）
                val contentLength = connection.contentLength

                val inputStream = connection.inputStream
                val finalFile = File(cacheDir, "${videoId}.mp4")
                tempFile = File(cacheDir, "${videoId}_${System.currentTimeMillis()}.download")
                
                val outputStream = FileOutputStream(tempFile)
                val buffer = ByteArray(8192)
                var bytesRead: Int
                var totalBytesRead = 0L
                
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    totalBytesRead += bytesRead
                    
                    // 每下载1MB打印一次进度
                    if (totalBytesRead % (1024 * 1024) == 0L) {
                        Log.d(TAG, "下载进度: $videoId, ${totalBytesRead / 1024}KB")
                    }
                }
                
                inputStream.close()
                outputStream.close()
                connection.disconnect()
                
                // 简化验证：只检查文件大小
                if (!isCacheFileUsable(tempFile)) {
                    Log.e(TAG, "下载的文件损坏: $videoId")
                    tempFile.delete()
                    return@withContext null
                }
                
                if (finalFile.exists()) {
                    finalFile.delete()
                }
                
                if (!tempFile.renameTo(finalFile)) {
                    Log.w(TAG, "重命名缓存文件失败，尝试拷贝: $videoId")
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                
                Log.d(TAG, "视频下载完成: $videoId, 大小: ${finalFile.length()} bytes")
                finalFile.absolutePath
                
            } catch (e: Exception) {
                // 清理可能损坏的文件
                tempFile?.let { file ->
                    if (file.exists()) {
                        file.delete()
                    }
                }
                null
            }
        }
    }
    
    /**
     * 获取磁盘缓存的视频数据
     */
    private fun getDiskCachedVideo(videoId: String): CachedVideoData? {
        val cacheFile = File(cacheDir, "${videoId}.mp4")
        // 简化验证：isCacheFileUsable 已检查文件是否存在、可读、大小 >= 1024
        if (isCacheFileUsable(cacheFile)) {
            return CachedVideoData(
                video = createMockVideoForCache(videoId, cacheFile.length()),
                localPath = cacheFile.absolutePath,
                cacheTime = cacheFile.lastModified(),
                fileSize = cacheFile.length()
            )
        }
        return null
    }
    
    private fun isCacheFileUsable(file: File?): Boolean {
        if (file == null || !file.exists() || !file.canRead() || file.length() < 10240) {
            // 小于 10 KB 的文件视为不完整
            return false
        }
        // 读取前 8 字节做 MP4/QuickTime box-header 快速校验：
        // [0..3] = box size (big-endian int, 必须 >= 8)
        // [4..7] = box type (ASCII，常见首 box: ftyp / moov / mdat / free / wide / skip)
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(8)
                if (raf.read(header) < 8) return@use false
                val boxSize = ((header[0].toInt() and 0xFF) shl 24) or
                              ((header[1].toInt() and 0xFF) shl 16) or
                              ((header[2].toInt() and 0xFF) shl 8)  or
                               (header[3].toInt() and 0xFF)
                val boxType = String(header, 4, 4, Charsets.ISO_8859_1)
                val knownTypes = setOf("ftyp", "moov", "mdat", "free", "wide", "skip", "pnot")
                boxSize >= 8 && boxType in knownTypes
            }
        } catch (e: Exception) {
            Log.w(TAG, "MP4 头部校验失败，文件可能损坏: ${file.name}, ${e.message}")
            false
        }
    }
    
    fun getVerifiedLocalCachePath(videoId: String): String? {
        val cachedVideo = getCachedVideo(videoId) ?: return null
        val localPath = cachedVideo.localPath ?: return null
        val file = File(localPath)
        // 简化验证：只使用 isCacheFileUsable
        return if (isCacheFileUsable(file)) {
            localPath
        } else {
            Log.w(TAG, "缓存文件不可用，将返回空路径: $videoId")
            synchronized(memoryCache) {
                memoryCache.remove(videoId)
                cacheAccessOrder.remove(videoId)
            }
            null
        }
    }
    
    /**
     * 为缓存创建模拟视频数据
     */
    private fun createMockVideoForCache(videoId: String, fileSize: Long): Video {
        val videoIdLong = videoId.toLongOrNull() ?: System.currentTimeMillis()
        val userId = (videoIdLong % 1000) + 1000L // 生成不同的用户ID
        
        return Video(
            videoId = videoIdLong,
            userId = userId,
            title = "缓存视频 ${videoId}",
            description = "这是一个缓存的视频内容，用于演示TikTok应用功能",
                cover = "",
            videoUrl = "https://sample-videos.com/zip/10/mp4/SampleVideo_1280x720_1mb.mp4",
            duration = 30000L, // 30秒
            size = fileSize,
            width = 720,
            height = 1280,
            fps = 30,
            bitrate = 2000000L, // 2Mbps
            format = "mp4",
            tags = listOf("缓存", "演示", "TikTok"),
            privacy = 0, // 公开
            status = 2, // 已完成
            viewCount = (videoIdLong % 10000) + 1000L,
            likeCount = (videoIdLong % 1000) + 100L,
            commentCount = (videoIdLong % 100) + 10L,
            shareCount = (videoIdLong % 50) + 5L,
            favoriteCount = (videoIdLong % 300) + 30L,
            isLiked = false,
            isFavorited = false,
            createdAt = "2024-01-01T00:00:00Z",
            author = createMockUser(userId)
        )
    }
    
    /**
     * 创建模拟用户数据
     */
    private fun createMockUser(userId: Long): User {
        return User(
            userId = userId,
            username = "user_${userId}",
            nickname = "用户${userId}",
            avatar = "",
            gender = (userId % 3).toInt(), // 0-2
            birthday = "1990-01-01",
            signature = "这是用户${userId}的个性签名",
            followCount = (userId % 500) + 50L,
            followerCount = (userId % 2000) + 100L,
            videoCount = (userId % 100) + 10L,
            likeCount = (userId % 5000) + 500L,
            isFollowed = false,
            createdAt = "2024-01-01T00:00:00Z",
            updatedAt = "2024-01-01T00:00:00Z"
        )
    }
    
    /**
     * 保存到磁盘缓存
     */
    private fun saveToDiskCache(videoId: String, cachedData: CachedVideoData) {
        // 这里可以保存缓存元数据到文件
        // 实际实现中可以使用数据库或JSON文件存储缓存信息
    }
    
    /**
     * 清理指定视频的缓存
     */
    fun clearVideoCache(videoId: String) {
        try {
            synchronized(memoryCache) {
                memoryCache.remove(videoId)
                cacheAccessOrder.remove(videoId)
            }
            val cacheFile = File(cacheDir, "${videoId}.mp4")
            if (cacheFile.exists()) {
                cacheFile.delete()
                Log.d(TAG, "已删除缓存文件: $videoId")
            }
        } catch (e: Exception) {
            Log.e(TAG, "清理缓存失败: $videoId, 错误: ${e.message}")
        }
    }

    /**
     * 使缓存失效并在后台重新下载，用于播放失败/文件损坏时的自动恢复。
     * 立即返回；下载完成后通过 [onComplete] 回调通知（主线程之外）。
     */
    fun invalidateAndRedownload(video: Video, onComplete: ((localPath: String?) -> Unit)? = null) {
        val videoId = video.videoId.toString()

        // 取消正在进行的下载任务
        activeDownloadJobs[videoId]?.cancel()
        activeDownloadJobs.remove(videoId)

        // 清除损坏的缓存（内存 + 磁盘）
        clearVideoCache(videoId)

        Log.d(TAG, "开始重新下载损坏视频: $videoId")

        val job = scope.launch {
            try {
                val localPath = downloadVideoToCache(video.videoUrl ?: "", videoId)
                if (localPath != null) {
                    cacheVideo(video, localPath)
                    Log.d(TAG, "重新下载完成: $videoId")
                    onComplete?.invoke(localPath)
                } else {
                    Log.w(TAG, "重新下载失败: $videoId")
                    onComplete?.invoke(null)
                }
            } catch (e: Exception) {
                Log.e(TAG, "重新下载异常: $videoId", e)
                onComplete?.invoke(null)
            } finally {
                activeDownloadJobs.remove(videoId)
            }
        }
        activeDownloadJobs[videoId] = job
    }
    
    /**
     * 清理所有缓存
     */
    fun clearAllCache() {
        try {
            // 清理内存缓存
            synchronized(memoryCache) {
                memoryCache.clear()
                cacheAccessOrder.clear()
            }
            
            // 清理磁盘缓存
            cacheDir.listFiles()?.forEach { file ->
                file.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "清理所有缓存失败: ${e.message}")
        }
    }
    
    /**
     * 清理磁盘缓存中的临时下载文件（.download 后缀）。
     * 正式缓存文件（.mp4）在 App 运行期间永久保留，App 关闭后由 releaseCompletely() 清理。
     */
    private fun cleanupExpiredDiskCache() {
        scope.launch {
            try {
                // 只清理可能残留的不完整下载临时文件
                cacheDir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".download")) {
                        file.delete()
                        Log.d(TAG, "清理残留临时文件: ${file.name}")
                    }
                }
                Log.d(TAG, "磁盘缓存检查完成（正式缓存文件永久保留至 App 关闭）")
            } catch (e: Exception) {
                Log.e(TAG, "清理临时文件失败: ${e.message}")
            }
        }
    }
    
    /**
     * 注册视频 ID 到永久注册表（不受 LRU 淘汰）
     */
    fun registerVideoId(videoId: String) {
        synchronized(watchedVideoIds) {
            watchedVideoIds.add(videoId)
        }
    }

    /**
     * 返回所有曾经出现过的视频 ID（永久列表，不受 LRU 影响）
     */
    fun getAllWatchedVideoIds(): List<String> {
        return synchronized(watchedVideoIds) {
            watchedVideoIds.toList()
        }
    }

    /**
     * 判断某个视频 ID 是否曾经出现过
     */
    fun isVideoIdKnown(videoId: String): Boolean {
        return synchronized(watchedVideoIds) {
            watchedVideoIds.contains(videoId)
        }
    }

    /**
     * 获取缓存统计信息
     */
    fun getCacheStats(): String {
        val memoryHitRate = if (memoryHitCount + memoryMissCount > 0) {
            memoryHitCount.toFloat() / (memoryHitCount + memoryMissCount) * 100
        } else 0f
        
        val diskHitRate = if (diskHitCount + diskMissCount > 0) {
            diskHitCount.toFloat() / (diskHitCount + diskMissCount) * 100
        } else 0f
        
        val memorySize = memoryCache.size
        val diskSize = cacheDir.listFiles()?.sumOf { it.length() } ?: 0
        
        return "缓存统计: 内存命中率=${String.format("%.1f", memoryHitRate)}%, " +
                "磁盘命中率=${String.format("%.1f", diskHitRate)}%, " +
                "内存大小=${memorySize}个, " +
                "磁盘大小=${diskSize / 1024}KB"
    }
    
    /**
     * 暂停所有下载任务
     */
    fun pauseAllDownloads() {
        Log.d(TAG, "暂停所有下载任务")
        isDownloadPaused = true

        // 取消所有正在进行的下载任务
        activeDownloadJobs.forEach { entry ->
            val (videoId, job) = entry
            if (job.isActive) {
                Log.d(TAG, "取消下载任务: $videoId")
                job.cancel()
            }
        }
        activeDownloadJobs.clear()

        Log.d(TAG, "所有下载任务已暂停")
    }

    /**
     * 恢复下载功能（但不自动重新开始已暂停的任务）
     */
    fun resumeDownloads() {
        Log.d(TAG, "恢复下载功能")
        isDownloadPaused = false
        Log.d(TAG, "下载功能已恢复")
    }

    /**
     * 停止所有下载任务（用于页面切换）
     */
    fun stopAllDownloads() {
        Log.d(TAG, "停止所有下载任务")
        isDownloadPaused = true

        // 取消所有正在进行的下载任务
        activeDownloadJobs.forEach { entry ->
            val (videoId, job) = entry
            if (job.isActive) {
                Log.d(TAG, "取消下载任务: $videoId")
                job.cancel()
            }
        }
        activeDownloadJobs.clear()

        Log.d(TAG, "所有下载任务已停止")
    }

    /**
     * 重新开始下载功能（用于回到首页）
     */
    fun restartDownloads() {
        Log.d(TAG, "重新开始下载功能")
        isDownloadPaused = false
        // 下载任务会在需要时重新开始，这里不需要特殊处理
    }

    /**
     * 获取当前下载状态
     */
    fun getDownloadStatus(): String {
        val activeCount = activeDownloadJobs.size
        val isPaused = isDownloadPaused
        return "下载状态: 活跃任务=$activeCount, 已暂停=$isPaused"
    }
    
    /**
     * 轻量释放：仅停止后台下载任务，内存缓存和磁盘缓存全部保留直到 App 关闭。
     * 调用时机：页面切换 / 不可见时
     */
    fun release() {
        // 只停止下载，不清除任何缓存
        stopAllDownloads()
        isDownloadPaused = false
        Log.d(TAG, "release() 调用：下载已暂停，内存/磁盘缓存保留至 App 关闭")
    }
    
    /**
     * 完全释放所有缓存（内存+磁盘）
     * 调用时机：App 退出时
     */
    fun releaseCompletely() {
        // 停止所有下载
        stopAllDownloads()
        
        // 清除内存缓存
        synchronized(memoryCache) {
            memoryCache.clear()
            cacheAccessOrder.clear()
        }
        
        // 清除磁盘缓存
        try {
            cacheDir.listFiles()?.forEach { file ->
                file.delete()
            }
            Log.d(TAG, "完全清除所有磁盘缓存")
        } catch (e: Exception) {
            Log.e(TAG, "清除磁盘缓存失败: ${e.message}")
        }
        
        // 清空永久 ID 注册表
        synchronized(watchedVideoIds) {
            watchedVideoIds.clear()
        }

        scope.cancel()
        activeDownloadJobs.clear()
    }
    
    /**
     * 清除所有内存缓存
     */
    fun clearAllMemoryCache() {
        synchronized(memoryCache) {
            memoryCache.clear()
            cacheAccessOrder.clear()
        }
        Log.d(TAG, "已清除所有内存缓存")
    }
    
    /**
     * 清除所有磁盘缓存
     */
    fun clearAllDiskCache() {
        try {
            cacheDir.listFiles()?.forEach { file ->
                file.delete()
            }
            Log.d(TAG, "已清除所有磁盘缓存")
        } catch (e: Exception) {
            Log.e(TAG, "清除磁盘缓存失败: ${e.message}")
        }
    }
    
    /**
     * 获取缓存目录路径
     */
    fun getCacheDirPath(): String {
        return cacheDir.absolutePath
    }
    
    /**
     * 获取指定视频的缓存文件路径
     */
    fun getCacheFilePath(videoId: String): String? {
        val file = File(cacheDir, "${videoId}.mp4")
        return if (file.exists()) file.absolutePath else null
    }
}