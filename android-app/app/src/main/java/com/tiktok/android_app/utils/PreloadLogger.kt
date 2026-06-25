package com.tiktok.android_app.utils

import android.util.Log

/**
 * 预加载功能日志工具
 * 用于调试和监控预加载功能的工作状态
 */
object PreloadLogger {
    
    private const val TAG = "VideoPreload"
    private const val DEBUG = true
    
    /**
     * 记录预加载开始
     */
    fun logPreloadStart(page: Int, batchSize: Int) {
        if (DEBUG) {
            Log.d(TAG, "🚀 开始预加载第 $page 页，批次大小: $batchSize")
        }
    }
    
    /**
     * 记录预加载完成
     */
    fun logPreloadComplete(page: Int, videoCount: Int, duration: Long) {
        if (DEBUG) {
            Log.d(TAG, "✅ 预加载第 $page 页完成，加载了 $videoCount 个视频，耗时: ${duration}ms")
        }
    }
    
    /**
     * 记录预加载错误
     */
    fun logPreloadError(page: Int, error: String) {
        if (DEBUG) {
            Log.e(TAG, "❌ 预加载第 $page 页失败: $error")
        }
    }
    
    /**
     * 记录缓存命中
     */
    fun logCacheHit(videoId: Long) {
        if (DEBUG) {
            Log.d(TAG, "🎯 缓存命中: 视频ID $videoId")
        }
    }
    
    /**
     * 记录缓存未命中
     */
    fun logCacheMiss(videoId: Long) {
        if (DEBUG) {
        }
    }
    
    /**
     * 记录缓存清理
     */
    fun logCacheCleanup(clearedCount: Int, remainingCount: Int) {
        if (DEBUG) {
            Log.d(TAG, "🧹 缓存清理: 清理了 $clearedCount 个，剩余 $remainingCount 个")
        }
    }
    
    /**
     * 记录视频播放
     */
    fun logVideoPlay(videoId: Long, position: Int) {
        if (DEBUG) {
            Log.d(TAG, "▶️ 播放视频: ID=$videoId, 位置=$position")
        }
    }
    
    /**
     * 记录视频暂停
     */
    fun logVideoPause(videoId: Long, position: Int) {
        if (DEBUG) {
            Log.d(TAG, "⏸️ 暂停视频: ID=$videoId, 位置=$position")
        }
    }
    
    /**
     * 记录滑动事件
     */
    fun logScrollEvent(fromPosition: Int, toPosition: Int) {
        if (DEBUG) {
            Log.d(TAG, "📱 滑动: 从位置 $fromPosition 到 $toPosition")
        }
    }
    
    /**
     * 记录观看行为
     */
    fun logWatchBehavior(videoId: Long, watchTime: Int, isCompleted: Boolean) {
        if (DEBUG) {
            val status = if (isCompleted) "完成" else "未完成"
            Log.d(TAG, "👀 观看行为: 视频ID=$videoId, 观看时间=${watchTime}s, 状态=$status")
        }
    }
    
    /**
     * 记录内存使用情况
     */
    fun logMemoryUsage(usedMemory: Long, maxMemory: Long) {
        if (DEBUG) {
            val usagePercent = (usedMemory * 100 / maxMemory).toInt()
            Log.d(TAG, "💾 内存使用: ${usedMemory / 1024 / 1024}MB / ${maxMemory / 1024 / 1024}MB ($usagePercent%)")
        }
    }
    
    /**
     * 记录网络状态
     */
    fun logNetworkStatus(isConnected: Boolean, networkType: String) {
        if (DEBUG) {
            val status = if (isConnected) "已连接" else "未连接"
            Log.d(TAG, "🌐 网络状态: $status ($networkType)")
        }
    }
}
