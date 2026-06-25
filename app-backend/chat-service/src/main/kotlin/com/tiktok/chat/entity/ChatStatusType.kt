package com.tiktok.chat.entity

/**
 * 聊天状态类型枚举
 */
enum class ChatStatusType {
    PENDING,    // 待确认
    CONFIRMED,  // 已确认
    REJECTED,   // 已拒绝
    BLOCKED,    // 已拉黑
    MUTUAL      // 互关
}