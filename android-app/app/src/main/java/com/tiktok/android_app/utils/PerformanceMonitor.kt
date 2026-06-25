package com.tiktok.android_app.utils

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 性能监控工具
 * 用于监控视频播放器的性能指标
 */
object PerformanceMonitor {
    
    private const val TAG = "PerformanceMonitor"
    
    // 性能计数器
    private val counters = ConcurrentHashMap<String, AtomicLong>()
    
    // 开始时间记录
    private val startTimes = ConcurrentHashMap<String, Long>()
    
    /**
     * 开始计时
     */
    fun startTiming(key: String) {
        startTimes[key] = System.currentTimeMillis()
    }
    
    /**
     * 结束计时并记录
     */
    fun endTiming(key: String) {
        val startTime = startTimes.remove(key)
        if (startTime != null) {
            val duration = System.currentTimeMillis() - startTime
            Log.d(TAG, "⏱️ $key: ${duration}ms")
        }
    }
    
    /**
     * 增加计数器
     */
    fun incrementCounter(key: String) {
        counters.computeIfAbsent(key) { AtomicLong(0) }.incrementAndGet()
    }
    
    /**
     * 获取计数器值
     */
    fun getCounter(key: String): Long {
        return counters[key]?.get() ?: 0
    }
    
    /**
     * 记录性能指标
     */
    fun recordMetric(key: String, value: Long) {
        Log.d(TAG, "📊 $key: $value")
    }
    
    /**
     * 获取所有计数器统计
     */
    fun getStats(): String {
        val stats = StringBuilder()
        stats.append("📈 性能统计:\n")
        counters.forEach { (key, value) ->
            stats.append("  $key: ${value.get()}\n")
        }
        return stats.toString()
    }
    
    /**
     * 重置所有计数器
     */
    fun reset() {
        counters.clear()
        startTimes.clear()
        Log.d(TAG, "🔄 性能计数器已重置")
    }
}
