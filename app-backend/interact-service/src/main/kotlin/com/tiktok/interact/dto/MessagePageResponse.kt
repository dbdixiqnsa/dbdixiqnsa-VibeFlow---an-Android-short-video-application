package com.tiktok.interact.dto

/**
 * 用户基本信息DTO
 */
data class UserInfoDto(
    val userId: Long,
    val username: String,
    val nickname: String,
    val avatar: String?
)

/**
 * 消息页面响应数据
 */
data class MessagePageResponse(
    val userId: Long,
    val relatedUsers: Map<String, List<Long>>, // following, followers, mutual
    val conversations: List<MessageThreadDto> = emptyList(), // 消息线程列表
    val chattingUserIds: List<Long> = emptyList(), // 有聊天记录的用户ID列表
    val filteredRelatedUserIds: List<Long>, // 过滤后的相关用户ID，按优先级排序
    val chatStatuses: List<Any> = emptyList(), // 聊天状态列表（保留兼容性）
    val userInfos: Map<Long, UserInfoDto> = emptyMap() // 用户信息映射
)

/**
 * 消息线程数据传输对象
 */
data class MessageThreadDto(
    val threadId: Long,
    val userId: Long,
    val lastMessage: String,
    val timestamp: String,
    val unreadCount: Int,
    val isMuted: Boolean,
    val chatStatus: String,
    val isRejectInitiator: Boolean = false,
    val isBlockInitiator: Boolean = false
)