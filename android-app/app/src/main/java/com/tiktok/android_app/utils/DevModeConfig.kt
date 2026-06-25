package com.tiktok.android_app.utils

/**
 * 开发模式配置类
 * 用于控制开发阶段的各种功能开关，防止开发时造成不必要的资源消耗
 */
object DevModeConfig {

    /**
     * 是否启用视频播放功能
     * 统一控制视频播放、缓存、预加载等功能
     * 设置为 true 启用视频功能，false 禁用（仅显示缩略图）
     */
    const val ENABLE_VIDEO_PLAYBACK = true

    /**
     * 是否启用视频缓存功能
     * 基于 ENABLE_VIDEO_PLAYBACK 自动计算
     */
    val ENABLE_VIDEO_CACHE: Boolean
        get() = ENABLE_VIDEO_PLAYBACK

    /**
     * 是否启用视频预加载功能
     * 基于 ENABLE_VIDEO_PLAYBACK 自动计算
     */
    val ENABLE_VIDEO_PRELOAD: Boolean
        get() = ENABLE_VIDEO_PLAYBACK

    /**
     * 是否启用视频进度保存功能
     * 基于 ENABLE_VIDEO_PLAYBACK 自动计算
     */
    val ENABLE_PROGRESS_SAVE: Boolean
        get() = ENABLE_VIDEO_PLAYBACK

    /**
     * 是否启用网络请求日志
     * 开发模式下启用更详细的网络请求日志
     */
    val ENABLE_NETWORK_LOGGING = ENABLE_VIDEO_PLAYBACK

    /**
     * 是否启用性能监控
     * 开发模式下启用性能监控，帮助调试
     */
    val ENABLE_PERFORMANCE_MONITORING = ENABLE_VIDEO_PLAYBACK

    /**
     * 是否启用动画效果
     * 基于 ENABLE_VIDEO_PLAYBACK 自动计算
     */
    val ENABLE_ANIMATIONS: Boolean
        get() = ENABLE_VIDEO_PLAYBACK

    /**
     * 开发模式日志前缀
     */
    const val DEV_LOG_PREFIX = "DEV_MODE: "

    /**
     * 检查视频功能是否启用
     */
    fun isVideoEnabled(): Boolean {
        return ENABLE_VIDEO_PLAYBACK
    }

    /**
     * 获取当前配置状态的描述
     */
    fun getConfigStatus(): String {
        return """
            开发模式配置状态:
            - 视频播放功能: $ENABLE_VIDEO_PLAYBACK
            - 视频缓存: $ENABLE_VIDEO_CACHE
            - 视频预加载: $ENABLE_VIDEO_PRELOAD
            - 进度保存: $ENABLE_PROGRESS_SAVE
            - 网络日志: $ENABLE_NETWORK_LOGGING
            - 性能监控: $ENABLE_PERFORMANCE_MONITORING
            - 动画效果: $ENABLE_ANIMATIONS
        """.trimIndent()
    }
}
