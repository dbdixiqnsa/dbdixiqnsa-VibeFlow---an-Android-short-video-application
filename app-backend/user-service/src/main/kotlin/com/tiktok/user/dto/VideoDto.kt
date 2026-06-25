package com.tiktok.user.dto

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty

/**
 * 视频上传结果
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VideoUploadResult(
    val videoId: Long,
    val videoUrl: String?,
    val coverUrl: String?,
    val status: Int
)

/**
 * 视频详情DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VideoDetailDto(
    val videoId: Long,
    val title: String?,
    val description: String?,
    val cover: String?,
    val videoUrl: String,
    val duration: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Long,
    val format: String,
    val size: Long,
    val tags: List<String>?,
    val privacy: Int,
    val status: Int? = null,           // 视频状态: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除
    val auditStatus: Int? = null,   // 审核状态: 0-待审核, 1-审核中, 2-通过, 3-拒绝
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
    @JsonProperty("share_count")
    val shareCount: Long,
    @JsonProperty("favorite_count")
    val favoriteCount: Long = 0,
    val author: VideoAuthorDto?,
    @JsonProperty("is_liked")
    val isLiked: Boolean = false,
    @JsonProperty("is_collected")
    val isCollected: Boolean = false,
    val isFollowed: Boolean = false,
    val createdAt: String
)

/**
 * 视频作者信息DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VideoAuthorDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val isFollowed: Boolean = false
)

/**
 * 视频列表结果
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VideoListResult(
    val videos: List<VideoDto>,
    val total: Long,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean
)

/**
 * 视频信息DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VideoDto(
    val videoId: Long,
    val title: String?,
    val cover: String?,
    val videoUrl: String?,
    val duration: Long,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
    val author: VideoAuthorDto?,
    val createdAt: String,
    val auditStatus: Int? = null,      // 审核状态: 0-待审核, 1-审核中, 2-通过, 3-拒绝
    val rateLimitLevel: Double? = null, // 限流等级: 1.0-10.0
    val privacy: Int? = null,            // 隐私设置: 0-公开, 1-私密
    val isLiked: Boolean = false,        // 是否已点赞
    val isCollected: Boolean = false     // 是否已收藏
)

/**
 * 视频列表请求（推荐）
 */
data class VideoListRequest(
    val type: String = "recommend",
    val page: Int = 1,
    val pageSize: Int = 10
)

/**
 * 用户视频列表请求
 */
data class UserVideoListRequest(
    val userId: Long,
    val page: Int = 1,
    val pageSize: Int = 10
)

/**
 * 视频搜索请求
 */
data class VideoSearchRequest(
    val keyword: String,
    val page: Int = 1,
    val pageSize: Int = 10
)

/**
 * 视频删除请求
 */
data class VideoDeleteRequest(
    val videoId: Long
)

/**
 * 观看记录请求
 */
data class WatchHistoryRequest(
    val watchTime: Int,
    val isCompleted: Boolean
)

/**
 * 观看历史响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class WatchHistoryResponse(
    val code: Int = 200,
    val message: String = "success",
    val data: WatchHistoryData?
)

/**
 * 观看历史数据
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class WatchHistoryData(
    val videos: List<VideoDto> = emptyList(),
    val total: Long = 0,
    val page: Int = 1,
    val hasMore: Boolean = false
)

/**
 * 分片上传初始化请求
 */
data class ChunkUploadInitRequest(
    val fileName: String,
    val fileHash: String?,
    val fileSize: Long,
    val chunkSize: Int,
    val title: String?,
    val description: String?,
    val tags: String?,
    val privacy: Int = 0,
    val duration: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val bitrate: Long = 0,
    val format: String = "mp4"
)

/**
 * 分片上传初始化响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ChunkUploadInitResponse(
    @JsonProperty("upload_id") val uploadId: String,
    @JsonProperty("chunk_size") val chunkSize: Int
)

/**
 * 分片上传响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ChunkUploadResponse(
    @JsonProperty("chunk_index") val chunkIndex: Int,
    val uploaded: Boolean
)

/**
 * 已上传分片列表响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class UploadedChunksResponse(
    @JsonProperty("upload_id") val uploadId: String,
    @JsonProperty("uploaded_chunks") val uploadedChunks: List<Int>
)

/**
 * 分片上传完成响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ChunkUploadCompleteResponse(
    val videoId: Long?,
    val videoUrl: String?,
    val coverUrl: String?,
    val status: Int?,
    @JsonProperty("missing_chunks") val missingChunks: List<Int>? = null  // 缺少的分片列表
)

/**
 * 检查断点续传响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class CheckResumeResponse(
    @JsonProperty("upload_id") val uploadId: String?,
    @JsonProperty("uploaded_chunks") val uploadedChunks: List<Int>?,
    @JsonProperty("file_size") val fileSize: Long? = null,
    @JsonProperty("total_chunks") val totalChunks: Int? = null
)

/**
 * 常访的人用户信息DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VisitedUserDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val visitCount: Long,          // 访问次数
    val lastVisitTime: String?      // 最后访问时间
)

/**
 * 常访的人响应
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VisitedUsersResponse(
    val code: Int = 200,
    val message: String = "success",
    val data: VisitedUsersData?
)

/**
 * 常访的人数据
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class VisitedUsersData(
    val users: List<VisitedUserDto> = emptyList(),
    val total: Int = 0
)

/**
 * 批量查询视频请求
 */
data class VideoBatchRequest(
    val videoIds: List<Long>
)

/**
 * 视频简单信息（仅包含基本信息，不含用户相关状态）
 */
data class VideoSimpleDto(
    val videoId: Long,
    val status: Int?,           // 视频状态: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除
    val likeCount: Long,
    val cover: String?,
    val title: String?,
    val videoUrl: String?,
    val duration: Long
)

// ============ 评论相关 DTO ============

/**
 * 评论列表请求
 */
data class CommentListRequest(
    val page: Int = 1,
    val pageSize: Int = 10
)

/**
 * 评论添加请求
 */
data class CommentAddRequest(
    val content: String,
    val parent_id: Long = 0,           // 父评论ID，0表示顶级评论
    val reply_to_user_id: Long = 0     // 回复目标用户ID
)

/**
 * 评论DTO（用于API响应）
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class CommentDto(
    @JsonProperty("comment_id") val commentId: Long,
    @JsonProperty("video_id") val videoId: Long,
    @JsonProperty("user_id") val userId: Long,
    val content: String,
    @JsonProperty("parent_id") val parentId: Long,
    @JsonProperty("reply_to_user_id") val replyToUserId: Long?,
    @JsonProperty("like_count") val likeCount: Long,
    @JsonProperty("reply_count") val replyCount: Long,
    val status: Int,
    @JsonProperty("created_at") val createdAt: String,
    @JsonProperty("updated_at") val updatedAt: String,
    val username: String?,
    val nickname: String?,
    val avatar: String?,
    val location: String? = null,
    @JsonProperty("is_liked") val isLiked: Boolean = false,
    val replies: List<CommentDto>? = null  // 子评论列表
)

/**
 * 评论列表响应数据
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class CommentListData(
    val comments: List<CommentDto>,
    val total: Long,
    val page: Int,
    @JsonProperty("page_size") val pageSize: Int,
    @JsonProperty("has_more") val hasMore: Boolean
)

/**
 * 评论添加响应数据
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class CommentAddResult(
    @JsonProperty("comment_id") val commentId: Long,
    @JsonProperty("like_count") val likeCount: Long,
    @JsonProperty("reply_count") val replyCount: Long,
    @JsonProperty("comment_count") val commentCount: Long  // 视频总评论数
)
