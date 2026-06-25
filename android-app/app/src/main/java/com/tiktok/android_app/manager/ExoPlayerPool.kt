package com.tiktok.android_app.manager

import android.content.Context
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.common.Player
import androidx.media3.common.C
import com.tiktok.android_app.utils.MediaCodecConfig
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * ExoPlayer实例池管理器
 * 复用ExoPlayer实例，减少创建和销毁开销
 * 播放器动态分配，不与特定videoId绑定
 */
@UnstableApi
class ExoPlayerPool private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ExoPlayerPool"
        private const val MAX_POOL_SIZE = 12 // 最大池大小 - 支持当前视频 ±3 邻近 + 预加载缓冲
        private const val CLEANUP_INTERVAL_MINUTES = 5L // 清理间隔5分钟
        private const val PLAYER_IDLE_TIMEOUT_MINUTES = 10L // 播放器空闲超时10分钟

        @Volatile
        private var INSTANCE: ExoPlayerPool? = null

        fun getInstance(context: Context): ExoPlayerPool {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ExoPlayerPool(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    // 可用的播放器队列
    private val availablePlayers = ConcurrentLinkedQueue<PooledExoPlayer>()

    // 正在使用的播放器集合（不再用videoId绑定，改为动态分配）
    private val usedPlayers = ConcurrentLinkedQueue<PooledExoPlayer>()

    // 池大小计数器
    private val poolSize = AtomicInteger(0)

    // 视频缓存管理器
    private val videoCacheManager = VideoCacheManager.getInstance(context)

    // 定期清理调度器
    private val cleanupScheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "ExoPlayerPool-Cleanup").apply { isDaemon = true }
    }

    // 初始化定期清理任务
    init {
        startPeriodicCleanup()
    }

    /**
     * 动态获取一个可用的播放器实例
     * 不再与特定videoId绑定，播放器可以播放任何视频
     * @return ExoPlayer 实例，如果获取失败返回null
     */
    fun acquirePlayer(): ExoPlayer? {
        // 最多重试3次获取有效的播放器
        var retryCount = 0
        val maxRetries = 3

        while (retryCount < maxRetries) {
            try {
                val player = acquirePlayerInternal()
                if (player != null) {
                    // 验证播放器是否真正可用
                    if (verifyPlayer(player)) {
                        return player
                    } else {
                        // 验证失败，释放并重试
                        Log.w(TAG, "播放器验证失败，准备重试: $retryCount")
                        // 不需要释放，因为acquirePlayerInternal已经处理
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "获取播放器异常: ${e.message}, 重试: $retryCount")
            }
            retryCount++
            // 短暂等待后重试
            if (retryCount < maxRetries) {
                Thread.sleep(50)
            }
        }

        Log.e(TAG, "获取播放器失败，已达到最大重试次数: $maxRetries")
        return null
    }

    /**
     * 验证播放器是否真正可用
     */
    private fun verifyPlayer(player: ExoPlayer): Boolean {
        return try {
            // 尝试执行一个实际操作来验证播放器
            player.playWhenReady = false
            player.seekTo(player.currentPosition)
            true
        } catch (e: IllegalStateException) {
            if (e.message?.contains("dead thread") == true ||
                e.cause?.message?.contains("dead thread") == true) {
                Log.w(TAG, "播放器内部线程已死亡")
            } else {
                Log.w(TAG, "播放器状态异常: ${e.message}")
            }
            false
        } catch (e: Exception) {
            Log.w(TAG, "验证播放器时出错: ${e.message}")
            false
        }
    }

    /**
     * 内部获取播放器实例逻辑 - 动态分配，不绑定videoId
     */
    private fun acquirePlayerInternal(): ExoPlayer? {
        synchronized(this) {
            // 首先尝试从可用池中获取
            var pooledPlayer = availablePlayers.poll()

            if (pooledPlayer == null && poolSize.get() < MAX_POOL_SIZE) {
                // 创建新的播放器
                pooledPlayer = createNewPlayer()
                poolSize.incrementAndGet()
            }

            // 如果池已满且没有可用播放器，尝试清理空闲播放器
            if (pooledPlayer == null && poolSize.get() >= MAX_POOL_SIZE) {
                Log.d(TAG, "池已满，尝试清理空闲播放器")
                performPeriodicCleanup()

                // 再次尝试获取播放器
                pooledPlayer = availablePlayers.poll()
            }

            // 如果仍然没有可用播放器，强制清理一个最旧的播放器
            if (pooledPlayer == null) {
                Log.w(TAG, "池已满且无空闲播放器，强制清理最旧的播放器")
                pooledPlayer = forceCleanupOldestPlayer()
            }

            if (pooledPlayer != null) {
                // 检查播放器是否已损坏（通过检查线程状态）
                val player = pooledPlayer.player
                var isPlayerValid = true

                // 尝试执行一个实际操作来检查播放器是否还活着
                try {
                    // 尝试设置 playWhenReady 来触发内部 Handler 通信
                    player.playWhenReady = false
                    // 尝试 seek 到当前位置
                    player.seekTo(player.currentPosition)
                } catch (e: IllegalStateException) {
                    // 检查是否是 "Handler on a dead thread" 错误
                    if (e.message?.contains("dead thread") == true ||
                        e.cause?.message?.contains("dead thread") == true) {
                        isPlayerValid = false
                        Log.w(TAG, "播放器内部线程已死亡: ${e.message}")
                    } else {
                        // 其他 IllegalStateException，可能需要重新创建
                        isPlayerValid = false
                        Log.w(TAG, "播放器状态异常: ${e.message}")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "检查播放器有效性时出错: ${e.message}")
                }

                // 如果播放器无效，释放并创建新的
                if (!isPlayerValid) {
                    try {
                        player.release()
                    } catch (releaseEx: Exception) {
                        Log.w(TAG, "释放播放器时出错: ${releaseEx.message}")
                    }
                    poolSize.decrementAndGet()
                    pooledPlayer = createNewPlayer()
                    poolSize.incrementAndGet()
                } else {
                    // 重置播放器状态
                    try {
                        resetPlayer(pooledPlayer)
                    } catch (e: Exception) {
                        Log.w(TAG, "重置播放器失败，释放并创建新的: ${e.message}")
                        // 释放损坏的播放器
                        try {
                            pooledPlayer.player.release()
                        } catch (releaseEx: Exception) {
                            Log.w(TAG, "释放播放器时出错: ${releaseEx.message}")
                        }
                        poolSize.decrementAndGet()
                        // 创建新的播放器
                        pooledPlayer = createNewPlayer()
                        poolSize.incrementAndGet()
                    }
                }

                // 标记为使用中
                pooledPlayer.lastUsedTime = System.currentTimeMillis()
                usedPlayers.offer(pooledPlayer)

                return pooledPlayer.player
            }

            Log.w(TAG, "无法获取播放器，池已满且无法清理")
            return null
        }
    }

    /**
     * 强制清理最旧的播放器来获取可用播放器
     */
    private fun forceCleanupOldestPlayer(): PooledExoPlayer? {
        synchronized(this) {
            // 尝试从使用中的播放器找一个最旧的
            var oldestPlayer: PooledExoPlayer? = null
            var oldestTime = Long.MAX_VALUE

            for (player in usedPlayers) {
                if (player.lastUsedTime < oldestTime) {
                    oldestTime = player.lastUsedTime
                    oldestPlayer = player
                }
            }

            if (oldestPlayer != null) {
                // 从使用集合中移除
                usedPlayers.remove(oldestPlayer)
                // 释放播放器
                try {
                    oldestPlayer.player.release()
                } catch (e: Exception) {
                    Log.w(TAG, "释放最旧播放器时出错: ${e.message}")
                }
                poolSize.decrementAndGet()
                Log.w(TAG, "已强制清理最旧播放器，当前池大小: ${poolSize.get()}")

                // 创建新的播放器
                return createNewPlayer()
            }

            return null
        }
    }

    /**
     * 释放播放器实例，将其返回到池中供复用
     * @param player 要释放的播放器实例
     */
    fun releasePlayer(player: ExoPlayer) {
        synchronized(this) {
            // 查找并移除该播放器
            var pooledPlayer: PooledExoPlayer? = null
            val iterator = usedPlayers.iterator()

            while (iterator.hasNext()) {
                val pp = iterator.next()
                if (pp.player === player) {
                    pooledPlayer = pp
                    iterator.remove()
                    break
                }
            }

            if (pooledPlayer != null) {
                Log.d(TAG, "释放播放器: 播放器实例: ${pooledPlayer.player.hashCode()}")

                // 停止播放并重置状态
                val p = pooledPlayer.player
                try {
                    // 尝试一个简单操作来检测播放器是否还活着
                    p.playWhenReady = false
                } catch (e: IllegalStateException) {
                    // 播放器内部线程已死亡，直接释放，不调用 stop
                    Log.w(TAG, "播放器已死亡，直接释放")
                    try {
                        p.release()
                    } catch (releaseEx: Exception) {
                        Log.w(TAG, "释放播放器时出错: ${releaseEx.message}")
                    }
                    poolSize.decrementAndGet()
                    Log.d(TAG, "死亡播放器已释放，当前池大小: ${poolSize.get()}")
                    return
                }

                try {
                    p.stop()
                    p.clearMediaItems()
                    p.playWhenReady = false
                    p.seekTo(0)
                } catch (e: Exception) {
                    Log.w(TAG, "重置播放器状态失败: ${e.message}")
                }

                // 重置状态
                pooledPlayer.lastUsedTime = System.currentTimeMillis()

                // 放回池中
                availablePlayers.offer(pooledPlayer)

                Log.d(TAG, "播放器已放回池中，当前池大小: 可用=${availablePlayers.size}, 使用中=${usedPlayers.size}")
            } else {
                Log.w(TAG, "尝试释放不存在的播放器")
            }
        }
    }

    /**
     * 释放指定videoId的播放器（兼容旧API）
     * 由于不再绑定videoId，此方法遍历查找对应的播放器
     */
    @Deprecated("请使用 releasePlayer(player: ExoPlayer) 代替", ReplaceWith("releasePlayer(player)"))
    fun releasePlayer(videoId: String) {
        // 保留此方法以兼容旧代码，但不执行任何操作
        // 实际的播放器管理通过 releasePlayer(player) 完成
        Log.d(TAG, "releasePlayer(videoId) 已废弃，请使用 releasePlayer(player)")
    }
    
    /**
     * 创建新的播放器
     */
    private fun createNewPlayer(): PooledExoPlayer {
        try {
            val dataSourceFactory = DefaultDataSource.Factory(context)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            
            // 获取推荐的解码器配置
            val decoderConfig = MediaCodecConfig.getRecommendedDecoderConfig()
            decoderConfig.logConfig()
            
            // 强制使用视频专用配置，避免音频初始化问题
            val renderersFactory = MediaCodecConfig.createVideoOnlyRenderersFactory(context)
            
            val player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .setRenderersFactory(renderersFactory)
                .setLoadControl(
                    androidx.media3.exoplayer.DefaultLoadControl.Builder()
                        .setBufferDurationsMs(
                            1000,  // 最小缓冲时间 - 减少到1秒，快速启动
                            3000,  // 最大缓冲时间 - 减少到3秒，降低内存压力
                            500,   // 播放缓冲时间 - 减少到500ms，快速开始播放
                            1000   // 重新缓冲时间 - 减少到1秒，快速恢复
                        )
                        .setBackBuffer(
                            2000,  // 后缓冲时间2秒，减少内存占用
                            true   // 保留后缓冲
                        )
                        .setPrioritizeTimeOverSizeThresholds(true) // 优先考虑时间而非大小
                        .setTargetBufferBytes(2 * 1024 * 1024) // 限制缓冲区大小为2MB
                        .build()
                )
                .build()

            // 完全禁用播放器的日志输出
            try {
                // 方法1: 通过反射替换播放器的logger为null或静默对象
                val playerClass = player.javaClass
                try {
                    val loggerField = playerClass.getDeclaredField("logger")
                    loggerField.isAccessible = true
                    loggerField.set(player, null) // 设置为null
                } catch (e1: Exception) {
                    // 如果找不到logger字段，尝试其他方法
                    try {
                        // 方法2: 设置播放器的内部状态为静默
                        val logLevelField = playerClass.getDeclaredField("logLevel")
                        logLevelField.isAccessible = true
                        logLevelField.setInt(player, 6) // OFF level
                    } catch (e2: Exception) {
                        // 方法3: 设置全局Media3日志级别
                        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
                    }
                }

                // 方法4: 直接设置系统属性
                System.setProperty("log.tag.ExoPlayerImpl", "SILENT")
                System.setProperty("log.tag.ExoPlayerImplInternal", "SILENT")

            } catch (e: Exception) {
                // 最后的尝试：设置全局日志级别
                try {
                    androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
                } catch (finalE: Exception) {
                    // 所有方法都失败了，静默忽略
                }
            }

            // Mute by default — only unmuted when explicitly started as the active video
            player.volume = 0f

            return PooledExoPlayer(player)
        } catch (e: Exception) {
            Log.e(TAG, "创建播放器失败", e)
            throw e
        }
    }
    
    /**
     * 重置播放器状态
     */
    private fun resetPlayer(pooledPlayer: PooledExoPlayer) {
        try {
            val player = pooledPlayer.player

            // 检查播放器是否已释放
            if (player.playbackState == Player.STATE_IDLE && !player.playWhenReady) {
                // 播放器已经处于空闲状态，无需重置
                return
            }

            // 强制重置播放器状态
            player.stop()
            player.clearMediaItems()
            player.playWhenReady = false
            player.seekTo(0)

            // 重置播放器配置
            player.repeatMode = Player.REPEAT_MODE_ONE

            // 确保播放速度为正常速度（1.0倍速），解决软件解码速度过快的问题
            player.setPlaybackSpeed(1.0f)

            // Keep player muted until explicitly started as the active video
            player.volume = 0f

            // 等待播放器状态稳定
            Thread.sleep(50) // 给 MediaCodec 时间完成清理

            // 确保播放器处于IDLE状态
            if (player.playbackState != Player.STATE_IDLE) {
                Log.w(TAG, "播放器状态异常: ${player.playbackState}，强制重置")
                // 如果状态异常，尝试重新创建播放器
                throw IllegalStateException("播放器状态异常: ${player.playbackState}")
            }

        } catch (e: IllegalStateException) {
            // 播放器可能已被释放，重新创建
            Log.w(TAG, "播放器已释放，需要重新创建: ${e.message}")
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "重置播放器失败", e)
            // 如果重置失败，释放播放器并创建新的
            try {
                pooledPlayer.player.release()
            } catch (releaseException: Exception) {
                Log.w(TAG, "释放播放器时出错: ${releaseException.message}")
            }
            throw e
        }
    }
    
    /**
     * 清理损坏的播放器（兼容旧API）
     * 由于不再绑定videoId，此方法不再需要
     */
    @Deprecated("不再需要此方法，播放器动态分配自动处理异常")
    fun cleanupCorruptedPlayer(videoId: String) {
        Log.d(TAG, "cleanupCorruptedPlayer(videoId) 已废弃，播放器动态管理")
    }

    /**
     * 获取池状态信息
     */
    fun getPoolStatus(): String {
        return "池状态: 可用=${availablePlayers.size}, 使用中=${usedPlayers.size}, 总数=${poolSize.get()}"
    }
    
    /**
     * 启动定期清理任务
     */
    private fun startPeriodicCleanup() {
        cleanupScheduler.scheduleWithFixedDelay({
            try {
                performPeriodicCleanup()
            } catch (e: Exception) {
                Log.e(TAG, "定期清理任务出错", e)
            }
        }, CLEANUP_INTERVAL_MINUTES, CLEANUP_INTERVAL_MINUTES, TimeUnit.MINUTES)
        
        Log.d(TAG, "定期清理任务已启动，间隔: ${CLEANUP_INTERVAL_MINUTES}分钟")
    }
    
    /**
     * 执行定期清理
     */
    private fun performPeriodicCleanup() {
        synchronized(this) {
            val currentTime = System.currentTimeMillis()
            val idleTimeoutMs = PLAYER_IDLE_TIMEOUT_MINUTES * 60 * 1000
            
            Log.d(TAG, "开始定期清理，当前池状态: ${getPoolStatus()}")
            
            // 清理空闲时间过长的可用播放器
            val iterator = availablePlayers.iterator()
            var cleanedCount = 0
            
            while (iterator.hasNext()) {
                val pooledPlayer = iterator.next()
                val idleTime = currentTime - pooledPlayer.lastUsedTime
                
                if (idleTime > idleTimeoutMs) {
                    Log.d(TAG, "清理空闲播放器，空闲时间: ${idleTime / 1000}秒")
                    try {
                        pooledPlayer.player.release()
                    } catch (e: Exception) {
                        Log.w(TAG, "释放空闲播放器时出错: ${e.message}")
                    }
                    iterator.remove()
                    poolSize.decrementAndGet()
                    cleanedCount++
                }
            }
            
            // 检查使用中的播放器是否有异常
            val usedIterator = usedPlayers.iterator()
            while (usedIterator.hasNext()) {
                val pooledPlayer = usedIterator.next()

                try {
                    val player = pooledPlayer.player
                    // 检查播放器状态是否异常
                    if (player.playbackState == Player.STATE_ENDED ||
                        player.playbackState == Player.STATE_IDLE) {

                        val idleTime = currentTime - pooledPlayer.lastUsedTime
                        if (idleTime > idleTimeoutMs) {
                            Log.w(TAG, "发现异常的使用中播放器，状态: ${player.playbackState}")
                            try {
                                player.release()
                            } catch (e: Exception) {
                                Log.w(TAG, "释放异常播放器时出错: ${e.message}")
                            }
                            usedIterator.remove()
                            poolSize.decrementAndGet()
                            cleanedCount++
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "检查使用中播放器状态时出错: ${e.message}")
                    try {
                        pooledPlayer.player.release()
                    } catch (releaseException: Exception) {
                        Log.w(TAG, "释放异常播放器时出错: ${releaseException.message}")
                    }
                    usedIterator.remove()
                    poolSize.decrementAndGet()
                    cleanedCount++
                }
            }
            
            if (cleanedCount > 0) {
                Log.d(TAG, "定期清理完成，清理了 $cleanedCount 个播放器，当前池状态: ${getPoolStatus()}")
            } else {
                Log.d(TAG, "定期清理完成，无需清理，当前池状态: ${getPoolStatus()}")
            }
        }
    }
    
    /**
     * 强制清理所有多余播放器
     */
    fun forceCleanupExcessPlayers() {
        synchronized(this) {
            Log.d(TAG, "开始强制清理多余播放器，当前池状态: ${getPoolStatus()}")
            
            var cleanedCount = 0
            
            // 清理所有可用播放器（保留1个）
            while (availablePlayers.size > 1) {
                val pooledPlayer = availablePlayers.poll()
                if (pooledPlayer != null) {
                    try {
                        pooledPlayer.player.release()
                    } catch (e: Exception) {
                        Log.w(TAG, "释放多余播放器时出错: ${e.message}")
                    }
                    poolSize.decrementAndGet()
                    cleanedCount++
                }
            }
            
            // 清理长时间未使用的播放器
            val currentTime = System.currentTimeMillis()
            val shortTimeoutMs = 2 * 60 * 1000 // 2分钟超时
            
            val iterator = availablePlayers.iterator()
            while (iterator.hasNext()) {
                val pooledPlayer = iterator.next()
                val idleTime = currentTime - pooledPlayer.lastUsedTime
                
                if (idleTime > shortTimeoutMs) {
                    try {
                        pooledPlayer.player.release()
                    } catch (e: Exception) {
                        Log.w(TAG, "释放长时间空闲播放器时出错: ${e.message}")
                    }
                    iterator.remove()
                    poolSize.decrementAndGet()
                    cleanedCount++
                }
            }
            
            Log.d(TAG, "强制清理完成，清理了 $cleanedCount 个多余播放器，当前池状态: ${getPoolStatus()}")
        }
    }
    
    /**
     * 获取详细的池状态信息
     */
    fun getDetailedPoolStatus(): String {
        synchronized(this) {
            val currentTime = System.currentTimeMillis()
            val usedPlayerInfo = usedPlayers.map { pooledPlayer ->
                val idleTime = (currentTime - pooledPlayer.lastUsedTime) / 1000
                "Player${pooledPlayer.player.hashCode()}(空闲${idleTime}s)"
            }.joinToString(", ")

            val availablePlayerInfo = availablePlayers.map { pooledPlayer ->
                val idleTime = (currentTime - pooledPlayer.lastUsedTime) / 1000
                "Player${pooledPlayer.player.hashCode()}(空闲${idleTime}s)"
            }.joinToString(", ")

            return buildString {
                appendLine("=== 播放器池详细状态 ===")
                appendLine("总播放器数: ${poolSize.get()}")
                appendLine("使用中: ${usedPlayers.size} - [$usedPlayerInfo]")
                appendLine("可用: ${availablePlayers.size} - [$availablePlayerInfo]")
                appendLine("最大池大小: $MAX_POOL_SIZE")
                appendLine("清理间隔: ${CLEANUP_INTERVAL_MINUTES}分钟")
                appendLine("空闲超时: ${PLAYER_IDLE_TIMEOUT_MINUTES}分钟")
            }
        }
    }
    
    /**
     * 释放所有播放器
     */
    fun releaseAll() {
        synchronized(this) {
            // 停止定期清理任务
            try {
                cleanupScheduler.shutdown()
                if (!cleanupScheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    cleanupScheduler.shutdownNow()
                }
            } catch (e: Exception) {
                Log.w(TAG, "停止清理调度器时出错: ${e.message}")
            }

            // 释放所有使用中的播放器
            usedPlayers.forEach { pooledPlayer: PooledExoPlayer ->
                try {
                    pooledPlayer.player.release()
                } catch (e: Exception) {
                    Log.w(TAG, "释放使用中播放器时出错: ${e.message}")
                }
            }
            usedPlayers.clear()

            // 释放所有可用播放器
            availablePlayers.forEach { pooledPlayer: PooledExoPlayer ->
                try {
                    pooledPlayer.player.release()
                } catch (e: Exception) {
                    Log.w(TAG, "释放可用播放器时出错: ${e.message}")
                }
            }
            availablePlayers.clear()

            poolSize.set(0)
            Log.d(TAG, "释放所有播放器完成")
        }
    }

    /**
     * 强制释放所有使用中的播放器并清空池
     * 用于从其他页面（如视频播放页）返回首页时，确保使用全新的播放器
     */
    fun releaseAndClearAllUsed() {
        synchronized(this) {
            Log.d(TAG, "强制释放所有使用中的播放器")

            // 首先释放所有使用中的播放器
            val usedList = usedPlayers.toList()
            usedPlayers.clear()

            for (pooledPlayer in usedList) {
                try {
                    // 先检查播放器是否还活着
                    try {
                        pooledPlayer.player.playWhenReady = false
                        // 播放器还活着，释放回池中
                        pooledPlayer.player.stop()
                        pooledPlayer.player.clearMediaItems()
                        pooledPlayer.player.playWhenReady = false
                        pooledPlayer.player.seekTo(0)
                        pooledPlayer.lastUsedTime = System.currentTimeMillis()
                        availablePlayers.offer(pooledPlayer)
                    } catch (e: IllegalStateException) {
                        // 播放器已死亡，直接释放
                        Log.w(TAG, "使用中的播放器已死亡，跳过释放")
                        try {
                            pooledPlayer.player.release()
                        } catch (releaseEx: Exception) {
                            Log.w(TAG, "释放播放器时出错: ${releaseEx.message}")
                        }
                        poolSize.decrementAndGet()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "释放使用中播放器时出错: ${e.message}")
                }
            }

            // 然后释放所有可用播放器
            val availableList = availablePlayers.toList()
            availablePlayers.clear()

            for (pooledPlayer in availableList) {
                try {
                    // 先检查播放器是否还活着
                    try {
                        pooledPlayer.player.playWhenReady = false
                        // 播放器还活着，正常释放
                        pooledPlayer.player.release()
                    } catch (e: IllegalStateException) {
                        // 播放器已死亡，直接忽略
                        Log.w(TAG, "可用池中的播放器已死亡，跳过释放")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "释放可用播放器时出错: ${e.message}")
                }
                poolSize.decrementAndGet()
            }

            // 确保池为空
            availablePlayers.clear()
            usedPlayers.clear()
            poolSize.set(0)
            Log.d(TAG, "强制释放所有播放器完成")
        }
    }

    /**
     * 池化的ExoPlayer包装类
     * 不再绑定videoId，播放器可以动态播放任何视频
     */
    private data class PooledExoPlayer(
        val player: ExoPlayer,
        var lastUsedTime: Long = System.currentTimeMillis()
    )
}
