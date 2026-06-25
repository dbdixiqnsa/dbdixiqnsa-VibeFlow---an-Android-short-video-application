package com.tiktok.android_app.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DataSource
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * TikTok视频播放器池管理器
 * 负责播放器的创建、复用和释放
 */
@UnstableApi
class VideoPoolManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "VideoPoolManager"
        private const val MAX_POOL_SIZE = 3 // 减少池大小，提高内存效率

        @Volatile
        private var INSTANCE: VideoPoolManager? = null

        fun getInstance(context: Context): VideoPoolManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VideoPoolManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    // 播放器池
    private val availablePlayers = ConcurrentLinkedQueue<ExoPlayer>()
    private val poolSize = AtomicInteger(0)

    /**
     * 获取播放器实例
     */
    fun acquirePlayer(): ExoPlayer {
        // 优先从池中获取
        val player = availablePlayers.poll()

        return if (player != null) {
            // 重置播放器状态
            resetPlayer(player)
            player
        } else {
            // 创建新播放器
            createNewPlayer()
        }
    }

    /**
     * 释放播放器实例
     */
    fun releasePlayer(player: ExoPlayer) {
        try {
            // 重置播放器状态
            player.stop()
            player.clearMediaItems()
            player.playWhenReady = false

            // 如果池未满，放回池中
            if (availablePlayers.size < MAX_POOL_SIZE) {
                availablePlayers.offer(player)
            } else {
                // 池已满，释放播放器
                player.release()
                poolSize.decrementAndGet()
            }
        } catch (e: Exception) {
            // 如果释放失败，直接释放播放器
            try {
                player.release()
            } catch (releaseException: Exception) {
                // 忽略释放异常
            }
            poolSize.decrementAndGet()
        }
    }

    /**
     * 创建新播放器
     */
    private fun createNewPlayer(): ExoPlayer {
        val dataSourceFactory = DefaultDataSource.Factory(context)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                1000,  // min buffer
                2000,  // max buffer
                500,   // buffer for playback
                1000   // buffer after rebuffer
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()

        poolSize.incrementAndGet()
        return player
    }

    /**
     * 重置播放器状态
     */
    private fun resetPlayer(player: ExoPlayer) {
        try {
            player.stop()
            player.clearMediaItems()
            player.playWhenReady = false
            player.seekTo(0)
        } catch (e: Exception) {
            // 重置失败，忽略
        }
    }

    /**
     * 清理所有播放器
     */
    fun cleanup() {
        availablePlayers.forEach { player ->
            try {
                player.release()
            } catch (e: Exception) {
                // 忽略释放异常
            }
        }
        availablePlayers.clear()
        poolSize.set(0)
    }

    /**
     * 获取池状态信息
     */
    fun getPoolStats(): String {
        return "Pool: available=${availablePlayers.size}, total=${poolSize.get()}"
    }
}
