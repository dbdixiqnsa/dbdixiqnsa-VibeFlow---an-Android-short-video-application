package com.tiktok.android_app.model

import com.google.gson.annotations.SerializedName
import java.io.Serializable

/**
 * 视频数据模型
 * 严格按照开发文档中的Video实体定义
 */
data class Video(
    val videoId: Long,                    // 视频ID
    val userId: Long = 0,                     // 作者ID
    val title: String = "",                    // 标题
    val description: String = "",              // 描述
    val cover: String? = null,                    // 封面图URL
    val videoUrl: String? = null,                 // 视频URL
    val duration: Long = 0,                   // 时长（秒）
    val size: Long = 0,                       // 文件大小（字节）
    val width: Int = 0,                       // 视频宽度（像素）
    val height: Int = 0,                      // 视频高度（像素）
    val fps: Int = 0,                         // 帧率（FPS）
    val bitrate: Long = 0,                    // 码率（bps）
    val format: String? = null,                  // 格式：mp4, avi等
    @SerializedName("tags")
    val tags: List<String> = emptyList(),              // 标签数组
    val privacy: Int = 0,                     // 隐私：0-公开，1-仅好友，2-私密
    val status: Int = 2,                      // 状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
    val viewCount: Long = 0,                  // 观看数
    var likeCount: Long = 0,                  // 点赞数（可变，用于实时更新）
    var commentCount: Long = 0,               // 评论数（可变，用于实时更新）
    var shareCount: Long = 0,                // 分享数（可变，用于实时更新）
    var favoriteCount: Long = 0,             // 收藏数（可变，用于实时更新）
    @SerializedName("is_liked")
    var isLiked: Boolean = false,                // 当前用户是否已点赞（可变，用于实时更新）
    @SerializedName("is_collected")
    var isFavorited: Boolean = false,            // 当前用户是否已收藏（可变，用于实时更新）
    val createdAt: String? = null,                // 创建时间：ISO 8601
    val author: User? = null                      // 作者信息
) : Serializable

/**
 * 用户数据模型
 * 根据开发文档中的User实体定义
 */
data class User(
    val userId: Long = 0,
    val username: String = "",
    val nickname: String = "",
    val avatar: String? = null,
    val gender: Int = 0,
    val birthday: String? = null,
    val signature: String? = null,
    val followCount: Long = 0,
    val followerCount: Long = 0,
    val videoCount: Long = 0,
    val likeCount: Long = 0,
    @SerializedName("is_followed")
    val isFollowed: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null
) : Serializable

/**
 * 评论数据模型
 * 严格按照数据库表结构定义，与后端 CommentDTO 完全匹配
 * 所有字段使用 @SerializedName 与后端蛇形命名一致
 */
data class Comment(
    @SerializedName("comment_id")
    var commentId: Long,                    // id - 评论唯一标识ID（可变，用于本地评论更新为真实ID）
    @SerializedName("video_id")
    val videoId: Long,                      // video_id - 视频ID，关联videos表
    @SerializedName("user_id")
    val userId: Long,                       // user_id - 评论用户ID，关联users表
    @SerializedName("content")
    val content: String,                    // content - 评论内容
    @SerializedName("parent_id")
    val parentId: Long,                    // parent_id - 父评论ID，0表示顶级评论，非0表示回复评论
    @SerializedName("reply_to_user_id")
    val replyToUserId: Long,               // reply_to_user_id - 回复目标用户ID，关联users表
    @SerializedName("like_count")
    val likeCount: Long,                    // like_count - 评论点赞数统计
    @SerializedName("reply_count")
    val replyCount: Long,                  // reply_count - 回复数统计
    @SerializedName("status")
    val status: Int,                        // status - 评论状态：0-已删除，1-正常显示，2-已隐藏
    @SerializedName("created_at")
    val createdAt: String,                  // created_at - 评论创建时间
    @SerializedName("updated_at")
    val updatedAt: String,                  // updated_at - 最后更新时间
    @SerializedName("user")
    val user: User,                         // 评论用户信息（关联查询）
    @SerializedName("reply_to_user")
    val replyToUser: User?,                 // 回复目标用户信息（关联查询）
    @SerializedName("is_liked")
    val isLiked: Boolean,                   // 当前用户是否已点赞
    @SerializedName("location")
    val location: String? = null,          // location - 评论发布地点
    var replies: MutableList<Comment> = mutableListOf(), // 回复列表（UI层级结构支持）
    var isLocal: Boolean = false           // 是否为本地临时评论（不参与序列化）
) : Serializable

/**
 * 点赞响应 - Go后端返回格式
 */
data class LikeResponse(
    val code: Int,
    val message: String,
    val isLiked: Boolean,
    val likeCount: Long
)
