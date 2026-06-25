package com.tiktok.android_app.network

import com.google.gson.annotations.SerializedName
import com.tiktok.android_app.model.LikeResponse
import retrofit2.Response
import retrofit2.http.*

/**
 * 视频API服务
 * 处理视频列表、详情等相关接口
 */
interface VideoApiService {

    /**
     * 获取当前用户的视频列表
     * @param page 页码，从1开始
     * @param pageSize 每页数量
     */
    @GET("videos/my")
    suspend fun getMyVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取指定用户的视频列表
     * @param userId 用户ID
     * @param page 页码，从1开始
     * @param pageSize 每页数量
     */
    @GET("videos/users/{userId}")
    suspend fun getUserVideos(
        @retrofit2.http.Path("userId") userId: Long,
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取视频详情（不传user_id，获取视频原始状态）
     * @param videoId 视频ID
     */
    @GET("videos/{videoId}")
    suspend fun getVideoDetailSimple(
        @retrofit2.http.Path("videoId") videoId: Long
    ): Response<ApiResponse<VideoItem>>

    /**
     * 批量获取视频简单信息
     * @param videoIds 视频ID列表
     */
    @POST("videos/batch/simple")
    suspend fun getVideoBatchSimple(
        @retrofit2.http.Body request: VideoBatchRequest
    ): Response<ApiResponse<List<VideoItem>>>

    /**
     * 获取视频详情
     * @param videoId 视频ID
     * @param userId 用户ID（用于返回点赞状态）
     */
    @GET("videos/{videoId}")
    suspend fun getVideoDetail(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("user_id") userId: Long = 0
    ): Response<ApiResponse<VideoItem>>

    /**
     * 点赞视频
     * @param videoId 视频ID
     * @param userId 用户ID
     */
    @POST("videos/{videoId}/like")
    suspend fun likeVideo(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("user_id") userId: Long
    ): Response<LikeResponse>

    /**
     * 收藏视频
     * @param videoId 视频ID
     * @param userId 用户ID
     */
    @POST("videos/{videoId}/collect")
    suspend fun collectVideo(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("user_id") userId: Long
    ): Response<CollectResult>

    /**
     * 分享视频
     * @param videoId 视频ID
     * @param userId 用户ID
     */
    @POST("videos/{videoId}/share")
    suspend fun shareVideo(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("user_id") userId: Long
    ): Response<ShareResult>

    /**
     * 更新视频信息
     * @param videoId 视频ID
     * @param title 标题
     * @param description 简介
     */
    @PUT("videos/{videoId}")
    suspend fun updateVideoInfo(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("title") title: String,
        @Query("description") description: String
    ): Response<ApiResponse<VideoItem>>

    /**
     * 更新视频隐私设置
     * @param videoId 视频ID
     * @param privacy 隐私设置 0-公开 1-私密
     */
    @PUT("videos/{videoId}/privacy")
    suspend fun updateVideoPrivacy(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("privacy") privacy: Int
    ): Response<ApiResponse<VideoItem>>

    /**
     * 删除视频
     * @param videoId 视频ID
     */
    @DELETE("videos/{videoId}")
    suspend fun deleteVideo(
        @retrofit2.http.Path("videoId") videoId: Long
    ): Response<ApiResponse<Unit>>

    /**
     * 重新提交视频审核（视频被拒绝后）
     * @param videoId 视频ID
     */
    @POST("videos/{videoId}/resubmit")
    suspend fun resubmitForReview(
        @retrofit2.http.Path("videoId") videoId: Long
    ): Response<ApiResponse<VideoItem>>

    /**
     * 获取推荐视频列表
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/recommend")
    suspend fun getRecommendVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取收藏视频列表
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/collections")
    suspend fun getCollectedVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取点赞视频列表
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/likes")
    suspend fun getLikedVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取审核视频列表（待审核或审核被拒绝的视频）
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/audit")
    suspend fun getAuditVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取作品视频列表（已审核通过且未删除的视频）
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/works")
    suspend fun getWorksVideos(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<VideoListResponse>>

    /**
     * 获取视频评论列表
     * @param videoId 视频ID
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/{videoId}/comments")
    suspend fun getComments(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): Response<ApiResponse<CommentListData>>

    /**
     * 添加评论
     * @param videoId 视频ID
     * @param commentRequest 评论请求
     */
    @POST("videos/{videoId}/comments")
    suspend fun addComment(
        @retrofit2.http.Path("videoId") videoId: Long,
        @Body commentRequest: CommentRequest
    ): Response<ApiResponse<CommentResult>>

    /**
     * 获取用户观看历史
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GET("videos/history")
    suspend fun getWatchHistory(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int
    ): WatchHistoryResponse

    /**
     * 获取常访的人列表
     * 从观看历史中获取访问过的用户，按访问次数从高到低排序
     */
    @GET("videos/visited-users")
    suspend fun getVisitedUsers(): VisitedUsersResponse
}

/**
 * 视频列表响应
 */
data class VideoListResponse(
    val videos: List<VideoItem>,
    val total: Long,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean
)

/**
 * 视频项
 */
data class VideoItem(
    val videoId: Long,
    val title: String?,
    val description: String?,  // 视频描述
    val cover: String?,
    val videoUrl: String?,
    val duration: Long,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long = 0,
    @SerializedName("share_count")
    val shareCount: Long = 0,     // 分享数
    @SerializedName("favorite_count")
    val favoriteCount: Long = 0,  // 收藏数
    val createdAt: String = "",
    val tags: List<String>? = null,  // 视频标签
    val status: Int? = null,       // 视频状态: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除, 5-已下架
    val auditStatus: Int? = null,    // 0-待审核, 1-审核中, 2-通过, 3-拒绝
    val rateLimitLevel: Double? = null,
    val privacy: Int? = null,          // 0-公开, 1-私密, 2-仅自己
    @SerializedName("is_liked")
    val isLiked: Boolean = false,   // 是否已点赞
    @SerializedName("is_collected")
    val isCollected: Boolean = false,  // 是否已收藏
    // 作者信息
    val userId: Long? = null,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
    val signature: String? = null,
    val gender: Int? = null,
    val followCount: Long? = null,
    val followerCount: Long? = null,
    val videoCount: Long? = null,
    val isFollowed: Boolean? = null,
    // 作者信息（嵌套结构，适配后端返回的 author 对象）
    val author: AuthorInfo? = null
)

/**
 * 视频作者信息（嵌套结构，适配后端 VideoAuthorDto）
 */
data class AuthorInfo(
    val userId: Long? = null,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
    val isFollowed: Boolean? = null
)

/**
 * 点赞结果 - Kotlin Spring后端格式（保留兼容性）
 */
@Deprecated("Use LikeResponse from model package", ReplaceWith("LikeResponse"))
data class LikeResult(
    val isLiked: Boolean,
    val likeCount: Long
)

/**
 * 收藏结果
 */
data class CollectResult(
    val isCollected: Boolean,
    val collectCount: Long
)

/**
 * 分享结果
 */
data class ShareResult(
    @SerializedName("share_count")
    val shareCount: Long
)

/**
 * 评论列表数据（对应后端 data 字段）
 */
data class CommentListData(
    val comments: List<CommentItem>,
    val total: Long,
    val page: Int,
    @SerializedName("page_size")
    val pageSize: Int,
    @SerializedName("has_more")
    val hasMore: Boolean
)

/**
 * 评论列表响应
 * 直接对应后端返回的 {code, message, data: {...}} 结构
 */
data class CommentListResponse(
    val code: Int,
    val message: String,
    val data: CommentListData?
)

/**
 * 评论项
 */
data class CommentItem(
    @SerializedName("comment_id")
    val commentId: Long,
    @SerializedName("video_id")
    val videoId: Long,
    @SerializedName("user_id")
    val userId: Long,
    val content: String,
    @SerializedName("parent_id")
    val parentId: Long,
    @SerializedName("reply_to_user_id")
    val replyToUserId: Long?,
    @SerializedName("like_count")
    val likeCount: Long,
    @SerializedName("reply_count")
    val replyCount: Long,
    val status: Int,
    @SerializedName("created_at")
    val createdAt: String,
    @SerializedName("updated_at")
    val updatedAt: String,
    val username: String,
    val nickname: String,
    val avatar: String,
    val location: String?,
    @SerializedName("is_liked")
    val isLiked: Boolean,
    val replies: List<CommentItem>?
)

/**
 * 评论请求
 */
data class CommentRequest(
    val content: String,
    val user_id: Long = 0,
    val parent_id: Long = 0,
    val reply_to_user_id: Long = 0
)

/**
 * 评论结果
 */
data class CommentResult(
    val comment_id: Long,
    val like_count: Long,
    val reply_count: Long,
    val comment_count: Long = 0
)

/**
 * 常访的人响应
 */
data class VisitedUsersResponse(
    val code: Int = 200,
    val message: String = "success",
    val data: VisitedUsersData?
)

/**
 * 常访的人数据
 */
data class VisitedUsersData(
    val users: List<VisitedUser> = emptyList(),
    val total: Int = 0
)

/**
 * 批量查询视频请求
 */
data class VideoBatchRequest(
    val videoIds: List<Long>
)

/**
 * 常访的用户项
 */
data class VisitedUser(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val visitCount: Long,
    val lastVisitTime: String?
)
