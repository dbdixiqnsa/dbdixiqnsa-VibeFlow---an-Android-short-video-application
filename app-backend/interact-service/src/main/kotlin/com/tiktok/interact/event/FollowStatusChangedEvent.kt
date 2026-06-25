package com.tiktok.interact.event

/**
 * 关注关系改变事件
 */
data class FollowStatusChangedEvent(
    val userId: Long,
    val otherUserId: Long,
    val action: FollowAction
)

enum class FollowAction {
    FOLLOW,
    UNFOLLOW
}