package com.tiktok.android_app.network

import com.tiktok.android_app.model.Video
import retrofit2.Response
import retrofit2.http.*
import com.google.gson.annotations.SerializedName

/**
 * 推荐API服务
 * 严格按照开发文档中的推荐接口设计
 */
interface RecommendApiService {
    
    /**
     * 获取推荐视频
     * 接口：GET /api/v1/recommend/feed
     * 描述：获取个性化推荐视频列表
     * 参数：user_id, page, page_size, refresh
     */
    @GET("recommend/feed")
    suspend fun getRecommendVideos(
        @Query("user_id") userId: Long,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
        @Query("refresh") refresh: Boolean = false
    ): Response<RecommendResponse>
    
    /**
     * 获取热门视频
     * 接口：GET /api/v1/recommend/hot
     */
    @GET("recommend/hot")
    suspend fun getHotVideos(
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10
    ): Response<RecommendResponse>

    /**
     * 获取关注用户的视频
     * 接口：GET /api/v1/recommend/following
     * 描述：获取当前用户关注用户发布的视频列表
     * 参数：user_id, page, page_size
     */
    @GET("recommend/following")
    suspend fun getFollowingVideos(
        @Query("user_id") userId: Long,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10
    ): Response<RecommendResponse>
    
    /**
     * 记录观看行为
     * 接口：POST /api/v1/behavior/watch
     * 描述：记录用户观看视频的行为
     */
    @POST("behavior/watch")
    suspend fun recordWatchBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>
    
    /**
     * 记录点赞行为
     * 接口：POST /api/v1/behavior/like
     */
    @POST("behavior/like")
    suspend fun recordLikeBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>
    
    /**
     * 记录收藏行为
     * 接口：POST /api/v1/behavior/collect
     */
    @POST("behavior/collect")
    suspend fun recordCollectBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>
    
    /**
     * 记录分享行为
     * 接口：POST /api/v1/behavior/share
     */
    @POST("behavior/share")
    suspend fun recordShareBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>
    
    /**
     * 记录评论行为
     * 接口：POST /api/v1/behavior/comment
     */
    @POST("behavior/comment")
    suspend fun recordCommentBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>
    
    /**
     * 统一行为上报接口
     * 接口：POST /api/v1/behavior/report
     * 描述：统一上报用户行为，支持多种行为类型
     */
    @POST("behavior/report")
    suspend fun reportBehavior(
        @Body request: BehaviorRequest
    ): Response<BehaviorResponse>

    /**
     * 获取视频详情
     * 接口：GET /api/v1/videos/{videoId}
     */
    @GET("videos/{videoId}")
    suspend fun getVideoDetail(
        @Path("videoId") videoId: Long,
        @Query("user_id") userId: Long = 0
    ): Response<ApiResponse<Video>>

    /**
     * 通过分享码获取视频信息
     * 接口：GET /api/v1/shares/video/{shareCode}
     */
    @GET("shares/video/{shareCode}")
    suspend fun getVideoByShareCode(@Path("shareCode") shareCode: String): Response<ShareRecordResponse>

    /**
     * 获取用户观看历史
     * 接口：GET /api/v1/watch/history
     * 描述：获取当前用户的观看历史记录
     * 参数：user_id, page, page_size
     */
    @GET("watch/history")
    suspend fun getWatchHistory(
        @Query("user_id") userId: Long,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 15
    ): Response<WatchHistoryResponse>

    /**
     * 搜索视频
     * 接口：GET /api/v1/search
     * 描述：根据关键词搜索视频，模糊匹配标题、描述、标签
     */
    @GET("search")
    suspend fun searchVideos(
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 20,
        @Query("user_id") userId: Long? = null
    ): Response<SearchVideosResponse>

    /**
     * 获取热门搜索
     * 接口：GET /api/v1/search/hot
     * 描述：获取搜索量最高的关键词列表
     */
    @GET("search/hot")
    suspend fun getHotSearches(): Response<HotSearchResponse>
}

/**
 * 推荐响应数据结构
 */
data class RecommendResponse(
    val code: Int,                    // 状态码：200-成功
    val message: String,              // 响应消息
    val data: RecommendData?,         // 响应数据（可空）
    val timestamp: Long = 0           // 时间戳
)

/**
 * 推荐数据
 */
data class RecommendData(
    val videos: List<Video> = emptyList(),   // 视频列表
    val total: Long = 0,                     // 总数
    val page: Int = 1,                        // 当前页
    val hasMore: Boolean = false             // 是否有更多
)

/**
 * 行为请求数据结构
 * 用于上报用户行为
 */
data class BehaviorRequest(
    @SerializedName("user_id") val userId: Long,           // 用户ID
    @SerializedName("video_id") val videoId: Long,          // 视频ID
    @SerializedName("behavior_type") val behaviorType: Int, // 行为类型：1-观看,2-点赞,3-收藏,4-分享,5-评论
    @SerializedName("watch_duration") val watchDuration: Int = 0,   // 观看时长（秒）
    @SerializedName("watch_progress") val watchProgress: Float = 0f, // 观看进度（0.0-1.0）
    @SerializedName("is_completed") val isCompleted: Int = 0,       // 是否看完：0-未看完，1-已看完
    @SerializedName("session_id") val sessionId: String = "",          // 会话ID
    @SerializedName("source") val source: String = "app",              // 来源
    @SerializedName("device_info") val deviceInfo: String = "{}",      // 设备信息 JSON
    @SerializedName("location_info") val locationInfo: String = "{}",   // 位置信息 JSON
    @SerializedName("share_type") val shareType: Int = 0              // 分享类型：1-分享给好友，2-生成分享链接，3-分享到其他平台
)

/**
 * 行为响应数据结构
 */
data class BehaviorResponse(
    val code: Int,
    val message: String,
    val timestamp: Long = 0
)

/**
 * 观看行为响应数据结构
 */
data class WatchResponse(
    val code: Int,
    val message: String,
    val data: WatchData?,
    val timestamp: Long = 0
)

data class WatchData(
    val videoId: Long,
    val watchTime: Int,
    val isCompleted: Boolean
)

/**
 * 行为类型常量
 */
object BehaviorType {
    const val WATCH = 1
    const val LIKE = 2
    const val COLLECT = 3
    const val SHARE = 4
    const val COMMENT = 5
    const val COMPLETE = 6
}

/**
 * 观看历史响应
 */
data class WatchHistoryResponse(
    val code: Int,
    val message: String,
    val data: WatchHistoryData?
)

/**
 * 观看历史数据
 */
data class WatchHistoryData(
    val videos: List<Video> = emptyList(),
    val total: Long = 0,
    val page: Int = 1,
    val hasMore: Boolean = false
)

/**
 * 分享记录响应
 */
data class ShareRecordResponse(
    val code: Int,
    val message: String,
    val data: ShareRecordData?
)

data class ShareRecordData(
    val id: Long,
    @SerializedName("user_id") val userId: Long,
    @SerializedName("video_id") val videoId: Long,
    @SerializedName("share_type") val shareType: Int,
    @SerializedName("friend_user_id") val friendUserId: Long?,
    val message: String?,
    val platform: String?,
    @SerializedName("share_url") val shareUrl: String?,
    @SerializedName("share_code") val shareCode: String?,
    @SerializedName("created_at") val createdAt: String
)

/**
 * 搜索视频响应
 */
data class SearchVideosResponse(
    val code: Int,
    val message: String,
    val data: SearchVideosData?
)

data class SearchVideosData(
    val list: List<SearchVideoItem>,
    val total: Long,
    val page: Int,
    @SerializedName("page_size") val pageSize: Int,
    @SerializedName("has_more") val hasMore: Boolean
)

data class SearchVideoItem(
    val id: Long,
    val title: String,
    val description: String,
    val cover: String,
    @SerializedName("video_url") val videoUrl: String,
    @SerializedName("user_id") val userId: Long,
    @SerializedName("user_name") val userName: String,
    @SerializedName("user_avatar") val userAvatar: String,
    @SerializedName("view_count") val viewCount: Long,
    @SerializedName("like_count") val likeCount: Long,
    @SerializedName("comment_count") val commentCount: Long,
    @SerializedName("share_count") val shareCount: Long,
    val duration: Long,
    val tags: List<String>?,
    @SerializedName("created_at") val createdAt: String
)

/**
 * 热门搜索响应
 */
data class HotSearchResponse(
    val code: Int,
    val message: String,
    val data: HotSearchData?
)

data class HotSearchData(
    val keywords: List<String>
)

