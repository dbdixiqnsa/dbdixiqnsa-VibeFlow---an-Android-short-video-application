package com.tiktok.android_app.model

import com.fasterxml.jackson.annotation.JsonProperty

/**
 * 分享类型枚举
 */
enum class ShareType(val value: Int, val desc: String) {
    FRIEND(1, "分享给好友"),
    LINK(2, "生成分享链接"),
    PLATFORM(3, "分享到其他平台");

    companion object {
        fun fromValue(value: Int): ShareType {
            return entries.find { it.value == value } ?: FRIEND
        }
    }
}

/**
 * 分享请求体
 */
data class ShareRequest(
    @JsonProperty("sender_id")
    val senderId: Long,
    
    @JsonProperty("video_id")
    val videoId: Long,
    
    @JsonProperty("share_type")
    val shareType: Int,
    
    @JsonProperty("friend_user_id")
    val friendUserId: Long? = null,
    
    val message: String? = null,
    
    val platform: String? = null
)

/**
 * 分享响应体
 */
data class ShareResponse(
    @JsonProperty("share_id")
    val shareId: Long,

    @JsonProperty("video_id")
    val videoId: Long,

    @JsonProperty("friend_user_id")
    val friendUserId: Long?,

    val message: String? = null,

    @JsonProperty("share_url")
    val shareUrl: String? = null,

    @JsonProperty("share_code")
    val shareCode: String? = null,

    @JsonProperty("share_count")
    val shareCount: Long = 0
)

/**
 * 分享记录
 */
data class ShareRecord(
    val id: Long,
    
    @JsonProperty("user_id")
    val userId: Long,
    
    @JsonProperty("video_id")
    val videoId: Long,
    
    @JsonProperty("share_type")
    val shareType: Int,
    
    @JsonProperty("friend_user_id")
    val friendUserId: Long? = null,
    
    val message: String? = null,
    
    val platform: String? = null,
    
    @JsonProperty("share_url")
    val shareUrl: String? = null,
    
    @JsonProperty("share_code")
    val shareCode: String? = null,
    
    @JsonProperty("created_at")
    val createdAt: String
)

/**
 * 好友列表项（用于分享给好友）
 */
data class FriendItem(
    @JsonProperty("user_id")
    val userId: Long,
    
    val username: String,
    
    val nickname: String?,
    
    val avatar: String?,
    
    @JsonProperty("follow_status")
    val followStatus: String? = null,
    
    @JsonProperty("is_mutual")
    val isMutual: Boolean = false
)

/**
 * 好友列表响应
 */
data class FriendListResponse(
    val friends: List<FriendItem>,
    val total: Int
)

/**
 * 分享链接响应
 */
data class ShareLinkResponse(
    @JsonProperty("share_url")
    val shareUrl: String,
    
    @JsonProperty("share_code")
    val shareCode: String,
    
    @JsonProperty("qr_code_url")
    val qrCodeUrl: String? = null
)

/**
 * 消息类型常量
 */
object MessageType {
    const val TEXT = 1           // 文本消息
    const val VIDEO_SHARE = 2    // 视频分享消息
    const val IMAGE = 3         // 图片消息
    const val VOICE = 4         // 语音消息
}

/**
 * 分享好友DTO（用于可分享好友列表）
 */
data class ShareFriendDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val relationType: String // "following" - 单向关注, "mutual" - 互关
)

/**
 * 视频分享消息（用于聊天中显示）
 */
data class VideoShareMessage(
    @JsonProperty("message_id")
    val messageId: Long,
    
    @JsonProperty("sender_id")
    val senderId: Long,
    
    @JsonProperty("receiver_id")
    val receiverId: Long,
    
    @JsonProperty("video_id")
    val videoId: Long,
    
    @JsonProperty("video_title")
    val videoTitle: String?,
    
    @JsonProperty("video_cover")
    val videoCover: String?,
    
    @JsonProperty("video_url")
    val videoUrl: String?,
    
    @JsonProperty("sender_nickname")
    val senderNickname: String?,
    
    @JsonProperty("sender_avatar")
    val senderAvatar: String?,
    
    @JsonProperty("created_at")
    val createdAt: String
)
