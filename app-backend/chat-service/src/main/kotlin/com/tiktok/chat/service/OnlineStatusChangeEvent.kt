package com.tiktok.chat.service

import com.tiktok.chat.entity.OnlineStatusType

/**
 * 在线状态变更事件
 */
data class OnlineStatusChangeEvent(
    val userId: Long,
    val status: OnlineStatusType,
    val lastSeen: java.time.LocalDateTime? = null
)