package com.tiktok.user.dto

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * 好友列表项DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class FriendDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val isBlocked: Boolean = false,
    val isMutual: Boolean = false
)

/**
 * 好友列表响应DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class FriendsResponse(
    val friends: List<FriendDto>,
    val total: Int,
    val blockedCount: Int
)
