package com.tiktok.android_app.feed

import com.tiktok.android_app.model.Video
import java.util.*

/**
 * 无限视频Feed管理器
 * 实现无限循环播放，支持上下滚动查看历史视频
 */
class InfiniteVideoFeed {

    companion object {
        private const val INITIAL_LOAD_SIZE = 20 // 初始加载数量
        private const val LOAD_MORE_THRESHOLD = 5 // 预加载阈值
    }

    // 视频数据列表
    private val videoList = mutableListOf<Video>()

    // 当前播放位置
    private var currentIndex = 0

    // 历史记录栈（用于上翻）
    private val historyStack = Stack<Int>()

    // 是否启用无限循环
    private var infiniteMode = true

    /**
     * 初始化视频Feed
     */
    fun initialize(initialVideos: List<Video>) {
        videoList.clear()
        videoList.addAll(initialVideos)
        currentIndex = 0
        historyStack.clear()

        // 如果启用了无限循环，确保有足够的视频
        if (infiniteMode && videoList.size < INITIAL_LOAD_SIZE) {
            extendVideoList()
        }
    }

    /**
     * 获取当前视频
     */
    fun getCurrentVideo(): Video? {
        return if (currentIndex in videoList.indices) {
            videoList[currentIndex]
        } else {
            null
        }
    }

    /**
     * 获取指定位置的视频
     */
    fun getVideoAt(index: Int): Video? {
        // 如果请求的索引超出范围，根据无限循环模式处理
        if (infiniteMode && index >= videoList.size) {
            extendVideoList()
            return if (index < videoList.size) videoList[index] else null
        }

        return if (index in videoList.indices) videoList[index] else null
    }

    /**
     * 获取视频总数
     */
    fun getVideoCount(): Int {
        return if (infiniteMode) Int.MAX_VALUE else videoList.size
    }

    /**
     * 移动到下一个视频
     */
    fun moveToNext(): Video? {
        // 保存当前位置到历史记录
        historyStack.push(currentIndex)

        // 限制历史记录栈大小
        if (historyStack.size > 50) {
            historyStack.removeAt(0)
        }

        currentIndex++

        // 如果启用了无限循环且接近列表末尾，扩展列表
        if (infiniteMode && currentIndex >= videoList.size - LOAD_MORE_THRESHOLD) {
            extendVideoList()
        }

        return getCurrentVideo()
    }

    /**
     * 移动到上一个视频
     */
    fun moveToPrevious(): Video? {
        // 从历史记录中恢复位置
        if (historyStack.isNotEmpty()) {
            currentIndex = historyStack.pop()
            return getCurrentVideo()
        }

        // 如果没有历史记录，减少索引
        if (currentIndex > 0) {
            currentIndex--
            return getCurrentVideo()
        }

        return null
    }

    /**
     * 设置当前播放位置
     */
    fun setCurrentIndex(index: Int) {
        if (index >= 0) {
            // 保存当前位置到历史记录（如果不是连续的移动）
            if (kotlin.math.abs(index - currentIndex) > 1) {
                historyStack.push(currentIndex)
            }

            currentIndex = index

            // 如果启用了无限循环且接近列表末尾，扩展列表
            if (infiniteMode && currentIndex >= videoList.size - LOAD_MORE_THRESHOLD) {
                extendVideoList()
            }
        }
    }

    /**
     * 获取当前索引
     */
    fun getCurrentIndex(): Int {
        return currentIndex
    }

    /**
     * 检查是否可以上翻
     */
    fun canGoBack(): Boolean {
        return historyStack.isNotEmpty() || currentIndex > 0
    }

    /**
     * 检查是否可以下翻
     */
    fun canGoForward(): Boolean {
        return true // 无限模式下总是可以下翻
    }

    /**
     * 扩展视频列表（生成更多视频）
     */
    private fun extendVideoList() {
        val baseVideos = videoList.take(10) // 使用前10个视频作为基础
        val newVideos = mutableListOf<Video>()

        for (i in 0 until INITIAL_LOAD_SIZE) {
            val baseVideo = baseVideos[i % baseVideos.size]
            val newVideo = createVariationVideo(baseVideo, videoList.size + i)
            newVideos.add(newVideo)
        }

        videoList.addAll(newVideos)
    }

    /**
     * 创建视频变体（用于无限循环）
     */
    private fun createVariationVideo(baseVideo: Video, newId: Int): Video {
        return baseVideo.copy(
            videoId = newId.toLong(),
            title = "${baseVideo.title} (变体 ${newId})",
            viewCount = baseVideo.viewCount + (newId * 100L),
            likeCount = baseVideo.likeCount + (newId * 10L)
        )
    }

    /**
     * 设置无限循环模式
     */
    fun setInfiniteMode(enabled: Boolean) {
        infiniteMode = enabled
        if (enabled && videoList.size < INITIAL_LOAD_SIZE) {
            extendVideoList()
        }
    }

    /**
     * 清理历史记录
     */
    fun clearHistory() {
        historyStack.clear()
    }

    /**
     * 获取调试信息
     */
    fun getDebugInfo(): String {
        return "InfiniteVideoFeed: " +
                "currentIndex=$currentIndex, " +
                "totalVideos=${videoList.size}, " +
                "historySize=${historyStack.size}, " +
                "infiniteMode=$infiniteMode"
    }
}
