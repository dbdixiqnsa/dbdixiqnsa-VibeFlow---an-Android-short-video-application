package com.tiktok.android_app.model

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty

/**
 * 朋友页顶部故事条目
 */
data class FriendStory(
    val storyId: Long,
    val user: User,
    val badgeText: String,
    val isNew: Boolean,
    val isSelfStory: Boolean = false
)

/**
 * 朋友页动态数据
 */
data class FriendPost(
    val postId: Long,
    val user: User,
    val location: String,
    val description: String,
    val mediaUrl: String,
    val likeCount: Long,
    val commentCount: Long,
    val publishedTime: String,
    val tagLine: String
)

/**
 * 消息会话数据
 */
data class MessageThread(
    val threadId: Long,
    val user: User,
    val lastMessage: String,
    val timestamp: String,
    val unreadCount: Int,
    val isMuted: Boolean,
    val tag: String? = null,
    val chatStatus: String = "CONFIRMED", // PENDING, CONFIRMED, REJECTED, MUTUAL
    val isRejectInitiator: Boolean = false, // 是否是拒绝操作的发起者
    val isBlockInitiator: Boolean = false // 是否是拉黑操作的发起者
)

/**
 * 消息线程DTO（用于API响应）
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

/**
 * 聊天状态枚举
 */
enum class ChatStatus(val value: String) {
    PENDING("PENDING"),
    CONFIRMED("CONFIRMED"),
    REJECTED("REJECTED"),
    MUTUAL("MUTUAL")
}

/**
 * 个人主页概览数据
 */
data class ProfileSummary(
    val user: User,
    val favoriteCount: Long,
    val followerCount: Long,
    val followingCount: Long,
    val mutualFollowCount: Long = 0L,
    val bio: String,
    val city: String,
    val joinDays: Int,
    val topic: String
)

/**
 * 消息数据
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class Message @JsonCreator constructor(
    @JsonProperty("id") val id: Long,
    @JsonProperty("senderId") val senderId: Long,
    @JsonProperty("receiverId") val receiverId: Long,
    @JsonProperty("content") val content: String,
    @JsonProperty("senderIsMerchant") val senderIsMerchant: Boolean? = null,
    @JsonProperty("merchantUserId") val merchantUserId: Long? = null,
    @JsonProperty("messageType") val messageType: Int = 1, // 1-文本消息, 2-图片消息, 3-视频分享, 4-语音消息
    @JsonProperty("videoId") val videoId: Long? = null, // 视频ID（视频分享消息时使用）
    @JsonProperty("videoCover") val videoCover: String? = null, // 视频封面
    @JsonProperty("videoUrl") val videoUrl: String? = null, // 视频URL
    @JsonProperty("videoTitle") val videoTitle: String? = null, // 视频标题
    @JsonProperty("isRead") val isRead: Boolean = false,
    @JsonProperty("readAt") val readAt: String? = null,
    @JsonProperty("createdAt") val createdAt: String,
    @JsonProperty("updatedAt") val updatedAt: String,
    // 客户端本地消息 ID（用于本地回显匹配服务端回执），例如 UUID 字符串
    @JsonProperty("clientMessageId") val clientMessageId: String? = null,
    // 发送者头像（从服务器获取）
    @JsonProperty("senderAvatar") val senderAvatar: String? = null,
    // 发送者昵称（用于视频分享消息显示）
    @JsonProperty("senderNickname") val senderNickname: String? = null
)

/**
 * 用户基本信息
 */
data class UserInfo(
    val userId: Long,
    val username: String,
    val nickname: String,
    val avatar: String?
)

/**
 * 聊天状态数据
 */
data class ChatStatusData(
    val id: Long,
    val userId: Long,
    val otherUserId: Long,
    val status: String, // PENDING, CONFIRMED, REJECTED, MUTUAL
    val lastMessageTime: String?,
    val messageCount: Int,
    val createdAt: String,
    val updatedAt: String
)

/**
 * 消息页面响应数据
 */
data class MessagePageResponse(
    val userId: Long,
    val relatedUsers: Map<String, List<Long>>, // following, followers, mutual
    val conversations: List<MessageThreadDto>, // 消息线程列表（包含最新消息和未读数量）
    val chattingUserIds: List<Long>, // 有聊天记录的用户ID列表
    val filteredRelatedUserIds: List<Long>, // 过滤后的相关用户ID，按优先级排序
    val chatStatuses: List<ChatStatus> = emptyList(), // 聊天状态列表
    val userInfos: Map<Long, UserInfo> = emptyMap() // 用户信息映射
)
