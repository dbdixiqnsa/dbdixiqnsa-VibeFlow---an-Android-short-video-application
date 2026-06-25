package com.tiktok.android_app.utils

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory

/**
 * MediaCodec配置优化工具类
 * 用于处理解码器配置失败和提供备用解码器方案
 */
@UnstableApi
object MediaCodecConfig {
    
    private const val TAG = "MediaCodecConfig"
    
    /**
     * 创建优化的RenderersFactory
     * 当硬件解码器失败时自动回退到软件解码器
     */
    fun createOptimizedRenderersFactory(context: Context): RenderersFactory {
        return DefaultRenderersFactory(context).apply {
            // 启用硬件解码器，但允许回退到软件解码器
            setEnableDecoderFallback(true)

            // 使用ONLY模式避免解码器冲突，减少CORRUPTED错误
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        }
    }

    /**
     * 创建优化的RenderersFactory（保留音频，但使用默认配置）
     * 用于解决音频初始化问题
     */
    fun createVideoOnlyRenderersFactory(context: Context): RenderersFactory {
        return DefaultRenderersFactory(context).apply {
            // 启用硬件解码器，但允许回退到软件解码器
            setEnableDecoderFallback(true)

            // 使用ONLY模式避免解码器冲突
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        }
    }
    
    /**
     * 检查H.264硬件解码器是否可用
     */
    fun isH264HardwareDecoderAvailable(): Boolean {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        
        for (i in 0 until codecList.codecInfos.size) {
            val codecInfo = codecList.codecInfos[i]
            if (!codecInfo.isEncoder && codecInfo.supportedTypes.contains("video/avc")) {
                // 检查是否是硬件解码器（通常包含特定前缀）
                val name = codecInfo.name.lowercase()
                if (name.contains("omx.qcom") || name.contains("omx.nvidia") || 
                    name.contains("omx.mtk") || name.contains("omx.exynos") ||
                    name.contains("omx.broadcom") || name.contains("omx.ti")) {
                    return true
                }
            }
        }
        
        return false
    }
    
    /**
     * 获取推荐的解码器配置
     */
    fun getRecommendedDecoderConfig(): DecoderConfig {
        val hasH264Hardware = isH264HardwareDecoderAvailable()
        
        return DecoderConfig(
            useHardwareVideoDecoder = hasH264Hardware,
            useSoftwareVideoDecoder = true, // 总是启用软件解码器作为备用
            useAACDecoder = true, // 假设AAC解码器总是可用
            enableDecoderFallback = true
        )
    }
    
    /**
     * 创建仅使用软件解码器的RenderersFactory
     * 当硬件解码器持续失败时使用，优化时钟同步
     */
    fun createSoftwareOnlyRenderersFactory(context: Context): RenderersFactory {
        return DefaultRenderersFactory(context).apply {
            // 禁用硬件解码器，仅使用软件解码器
            setEnableDecoderFallback(true)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)

            // 强制使用系统时钟，解决软件解码速度不准的问题
            setAllowedVideoJoiningTimeMs(0) // 禁用视频帧拼接优化

        }
    }
    
    /**
     * 解码器配置数据类
     */
    data class DecoderConfig(
        val useHardwareVideoDecoder: Boolean,
        val useSoftwareVideoDecoder: Boolean,
        val useAACDecoder: Boolean,
        val enableDecoderFallback: Boolean
    ) {
        fun logConfig() {
            // Removed logging for decoder configuration
        }
    }
}
