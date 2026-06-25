package com.tiktok.android_app.manager

import android.content.Context
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 视频缓存预加载管理器
 * 基于VideoCache实现视频预加载和缓存
 */
class VideoCachePreloadManager private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var INSTANCE: VideoCachePreloadManager? = null

        fun getInstance(context: Context): VideoCachePreloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VideoCachePreloadManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    // 预加载任务映射
    private val preloadTasks = ConcurrentHashMap<String, PreloadTask>()

    // 线程池
    private val executor: ScheduledExecutorService = Executors.newScheduledThreadPool(3)

    // 缓存代理URL映射
    private val proxyUrlMap = ConcurrentHashMap<String, String>()

    // 预加载状态
    @Volatile
    private var isPreloadingPaused = false

    // 待恢复的预加载任务队列（当暂停时暂存的任务）
    private val pendingPreloadTasks = ConcurrentHashMap<String, PreloadTask>()
    
    /**
     * 添加预加载任务
     */
    fun addPreloadTask(videoUrl: String, position: Int) {
        if (preloadTasks.containsKey(videoUrl)) {
            return // 已经在预加载中
        }

        val task = PreloadTask(videoUrl, position)

        if (isPreloadingPaused) {
            // 预加载暂停中，将任务添加到待恢复队列
            pendingPreloadTasks[videoUrl] = task
            Log.d("VideoCachePreloadManager", "预加载暂停中，暂存任务: $videoUrl, position: $position")
        } else {
            // 正常添加预加载任务
            preloadTasks[videoUrl] = task

            // 异步执行预加载
            executor.submit {
                try {
                    preloadVideo(videoUrl)
                } catch (e: Exception) {
                    Log.e("VideoCachePreloadManager", "预加载失败: $videoUrl", e)
                    preloadTasks.remove(videoUrl)
                }
            }

            Log.d("VideoCachePreloadManager", "添加预加载任务: $videoUrl, position: $position")
        }
    }
    
    /**
     * 移除预加载任务
     */
    fun removePreloadTask(videoUrl: String) {
        preloadTasks.remove(videoUrl)
        Log.d("VideoCachePreloadManager", "移除预加载任务: $videoUrl")
    }
    
    /**
     * 获取播放URL（直接返回原始URL）
     */
    fun getPlayUrl(originalUrl: String): String {
        // 直接返回原始URL，不使用代理
        Log.d("VideoCachePreloadManager", "使用原始URL: $originalUrl")
        return originalUrl
    }
    
    /**
     * 预加载视频
     */
    private fun preloadVideo(videoUrl: String) {
        try {
            // 这里应该实现真正的视频预加载逻辑
            // 由于没有实际的VideoCache库，这里只是模拟
            
            // 模拟预加载过程
            Thread.sleep(1000)
            
            // 生成代理URL
            val proxyUrl = generateProxyUrl(videoUrl)
            proxyUrlMap[videoUrl] = proxyUrl
            
            Log.d("VideoCachePreloadManager", "预加载完成: $videoUrl")
            
        } catch (e: Exception) {
            Log.e("VideoCachePreloadManager", "预加载视频失败: $videoUrl", e)
        }
    }
    
    /**
     * 生成代理URL
     * 模拟VideoCache的代理服务
     */
    private fun generateProxyUrl(originalUrl: String): String {
        // 模拟本地代理服务地址
        return "http://127.0.0.1:8090/$originalUrl"
    }
    
    /**
     * 暂停预加载
     */
    fun pausePreload(currentPosition: Int, isReverseScroll: Boolean) {
        Log.d("VideoCachePreloadManager", "暂停预加载: position=$currentPosition, reverse=$isReverseScroll")
        isPreloadingPaused = true
        // 取消所有正在执行的预加载任务，但保留任务状态以便恢复
        Log.d("VideoCachePreloadManager", "预加载已暂停")
    }

    /**
     * 恢复预加载
     */
    fun resumePreload(currentPosition: Int, isReverseScroll: Boolean) {
        Log.d("VideoCachePreloadManager", "恢复预加载: position=$currentPosition, reverse=$isReverseScroll")

        if (!isPreloadingPaused) {
            Log.d("VideoCachePreloadManager", "预加载未暂停，无需恢复")
            return
        }

        isPreloadingPaused = false

        // 恢复所有待恢复的任务
        val tasksToResume = pendingPreloadTasks.toMap()
        pendingPreloadTasks.clear()

        tasksToResume.forEach { (videoUrl, task) ->
            if (!preloadTasks.containsKey(videoUrl)) {
                preloadTasks[videoUrl] = task
                executor.submit {
                    try {
                        preloadVideo(videoUrl)
                    } catch (e: Exception) {
                        Log.e("VideoCachePreloadManager", "恢复预加载失败: $videoUrl", e)
                        preloadTasks.remove(videoUrl)
                    }
                }
            }
        }

        Log.d("VideoCachePreloadManager", "预加载已恢复，恢复了 ${tasksToResume.size} 个任务")
    }

    /**
     * 停止所有预加载任务（用于页面切换）
     */
    fun stopAllPreloadTasks() {
        Log.d("VideoCachePreloadManager", "停止所有预加载任务")
        isPreloadingPaused = true

        // 清空待恢复的任务队列
        pendingPreloadTasks.clear()

        // 标记所有正在进行的任务为暂停状态，但不立即取消线程
        // （因为取消线程可能会导致资源泄露，让它们自然结束）
        Log.d("VideoCachePreloadManager", "所有预加载任务已停止")
    }

    /**
     * 重新开始所有预加载任务（用于回到首页）
     */
    fun restartAllPreloadTasks() {
        Log.d("VideoCachePreloadManager", "重新开始所有预加载任务")
        isPreloadingPaused = false
        // 预加载任务会在需要时重新添加，这里不需要特殊处理
    }
    
    /**
     * 释放资源
     */
    fun release() {
        executor.shutdown()
        preloadTasks.clear()
        proxyUrlMap.clear()
        pendingPreloadTasks.clear()
        isPreloadingPaused = false
        Log.d("VideoCachePreloadManager", "释放资源")
    }
    
    /**
     * 预加载任务
     */
    private data class PreloadTask(
        val videoUrl: String,
        val position: Int,
        val startTime: Long = System.currentTimeMillis()
    )
}
