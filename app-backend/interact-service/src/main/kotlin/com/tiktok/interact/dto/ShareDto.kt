package com.tiktok.interact.dto

/**
 * 分享好友列表项
 */
data class ShareFriendDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val relationType: String // "following" - 单向关注, "mutual" - 互关
)

/**
 * 分享请求
 */
data class ShareRequest(
    val senderId: Long,
    val videoId: Long,
    val shareType: Int? = 1,
    val friendUserId: Long?,
    val message: String? = null,
    val platform: String? = null
)

/**
 * 分享响应
 */
data class ShareResponse(
    val shareId: Long,
    val videoId: Long,
    val friendUserId: Long?,
    val message: String? = null,
    val shareCount: Long = 0
)

/**
 * 用户基本信息
 */
data class UserBasicInfoDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?
)
