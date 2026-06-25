package com.tiktok.android_app.config

/**
 * 腾讯地图 API Key 管理器
 * 支持多个 key 自动切换，当某个 key 达到每日调用上限时自动切换到下一个 key
 */
object MapConfig {

    // ==================== 腾讯地图 API Key 列表 ====================
    // 建议按使用频率排序，把最常用的放在前面
    // 当某个 key 达到每日调用上限时，会自动切换到下一个 key

    /**
     * 腾讯地图 API Key 列表
     * 按优先级排序，第一个是主 key，其他是备用 key
     * 当前使用：
     * 1. EE6BZ-WI3CJ-AHYF5-DPBLK-VZCNF-ZDFBJ (主 key)
     * 2. QCQBZ-3HIYT-Y67X2-L274B-SKTGE-HHB2Y (备用 key)
     */
    val TENCENT_MAP_KEYS: List<String> = listOf(
        "EE6BZ-WI3CJ-AHYF5-DPBLK-VZCNF-ZDFBJ",  // 主 key
        "QCQBZ-3HIYT-Q67X2-L274B-SKTGE-HHB2Y"   // 备用 key
    )

    /**
     * 当前使用的 key 索引
     * 0 = 第一个 key (主 key)
     * 1 = 第二个 key (备用 key)
     * 以此类推
     */
    @Volatile
    private var currentKeyIndex: Int = 0

    /**
     * 每个 key 的重试次数计数器
     * 当某个 key 达到每日调用上限时，记录该 key 需要切换
     */
    private val keyRetryCount: MutableMap<Int, Int> = mutableMapOf()

    /**
     * 获取当前正在使用的 key
     * @return 当前使用的腾讯地图 API key
     */
    fun getCurrentTencentMapKey(): String {
        return TENCENT_MAP_KEYS.getOrElse(currentKeyIndex) {
            TENCENT_MAP_KEYS.firstOrNull() ?: ""
        }
    }

    /**
     * 获取当前 key 的索引
     */
    fun getCurrentKeyIndex(): Int = currentKeyIndex

    /**
     * 切换到下一个可用的 key
     * @return 切换后的 key，如果所有 key 都不可用则返回 null
     */
    @Synchronized
    fun switchToNextKey(): String? {
        // 记录当前 key 已经尝试过
        keyRetryCount[currentKeyIndex] = (keyRetryCount[currentKeyIndex] ?: 0) + 1

        // 尝试切换到下一个 key
        val nextIndex = (currentKeyIndex + 1) % TENCENT_MAP_KEYS.size

        // 如果轮询一圈回到了起点
        if (nextIndex == 0) {
            // 检查主 key (index=0) 的重试次数
            val mainKeyRetries = keyRetryCount[0] ?: 0
            val currentKeyRetries = keyRetryCount[currentKeyIndex] ?: 0

            // 如果主 key 失败次数更少，尝试切换回主 key（可能是额度刷新了）
            if (mainKeyRetries <= currentKeyRetries) {
                currentKeyIndex = 0
                keyRetryCount[0] = mainKeyRetries + 1
                val newKey = getCurrentTencentMapKey()
                android.util.Log.d("MapConfig", "轮询回到主 key[0]: $newKey (重试次数: $mainKeyRetries -> ${mainKeyRetries + 1})")
                return newKey
            }

            // 所有 key 都失败过，重置计数
            android.util.Log.d("MapConfig", "所有 key 都尝试过了，重置计数器")
            keyRetryCount.clear()
            return null
        }

        // 切换到下一个 key
        currentKeyIndex = nextIndex
        val newKey = getCurrentTencentMapKey()
        android.util.Log.d("MapConfig", "切换到备用 key[$currentKeyIndex]: $newKey")
        return newKey
    }

    /**
     * 重置所有 key 的状态
     * 当需要重新开始使用第一个 key 时调用
     */
    @Synchronized
    fun resetAllKeys() {
        currentKeyIndex = 0
        keyRetryCount.clear()
        android.util.Log.d("MapConfig", "已重置所有 key 状态")
    }

    /**
     * 获取所有 key 的使用状态
     */
    fun getKeyStatus(): String {
        return TENCENT_MAP_KEYS.mapIndexed { index, key ->
            val prefix = if (index == currentKeyIndex) "●" else "○"
            val retry = keyRetryCount[index] ?: 0
            "$prefix Key[$index]: ${key.take(8)}... (重试:$retry)"
        }.joinToString("\n")
    }

    /**
     * 检查当前 key 是否达到每日调用上限 (status=121)
     * @param status API 返回的状态码
     * @return 如果是上限错误则返回 true
     */
    fun isQuotaExceeded(status: Int): Boolean {
        return status == 121
    }

    // ==================== 腾讯地图 API Key (单个 key 兼容旧代码) ====================

    /**
     * 获取主 key (兼容旧代码)
     * @deprecated 请使用 getCurrentTencentMapKey() 代替
     */
    @Deprecated("请使用 getCurrentTencentMapKey()", ReplaceWith("getCurrentTencentMapKey()"))
    const val TENCENT_MAP_KEY: String = "EE6BZ-WI3CJ-AHYF5-DPBLK-VZCNF-ZDFBJ"

    // ==================== 天地图 API 密钥 ====================

    // 天地图 API 密钥
    const val TIANDITU_MAP_KEY: String = "5a2581e9922fd40b61bae64edcf41193"
}
