package com.tiktok.android_app.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.http.*

/**
 * 视频上传API服务
 */
interface VideoUploadApiService {

    /**
     * 获取标签列表
     */
    @GET("tags")
    fun getTags(): Call<TagsResponse>

    /**
     * 搜索标签
     */
    @GET("tags")
    fun searchTags(@Query("keyword") keyword: String): Call<TagsResponse>

    /**
     * 获取视频上传凭证
     */
    @GET("videos/upload/token")
    fun getUploadToken(): Call<UploadTokenResponse>

    /**
     * 分片上传 - 初始化
     */
    @POST("videos/upload/init")
    @Multipart
    fun initUpload(
        @Part("file_name") fileName: RequestBody,
        @Part("file_hash") fileHash: RequestBody?,
        @Part("file_size") fileSize: RequestBody,
        @Part("chunk_size") chunkSize: RequestBody,
        @Part("title") title: RequestBody,
        @Part("description") description: RequestBody,
        @Part("tags") tags: RequestBody,
        @Part("privacy") privacy: RequestBody,
        @Part("duration") duration: RequestBody,
        @Part("width") width: RequestBody,
        @Part("height") height: RequestBody,
        @Part("fps") fps: RequestBody,
        @Part("bitrate") bitrate: RequestBody,
        @Part("format") format: RequestBody
    ): Call<InitUploadResponse>

    /**
     * 分片上传 - 上传分片
     */
    @POST("videos/upload/chunk")
    @Multipart
    fun uploadChunk(
        @Part("upload_id") uploadId: RequestBody,
        @Part("chunk_index") chunkIndex: RequestBody,
        @Part chunk: MultipartBody.Part
    ): Call<ChunkUploadResponse>

    /**
     * 分片上传 - 完成上传
     */
    @POST("videos/upload/complete")
    @Multipart
    fun completeUpload(
        @Part("upload_id") uploadId: RequestBody
    ): Call<VideoUploadResponse>

    /**
     * 分片上传 - 获取已上传的分片列表
     */
    @GET("videos/upload/chunks")
    fun getUploadedChunks(
        @Query("upload_id") uploadId: String
    ): Call<UploadedChunksResponse>

    /**
     * 检查是否可以恢复上传（通过视频哈希值）
     */
    @GET("videos/upload/check")
    fun checkResume(
        @Query("file_hash") fileHash: String,
        @Query("file_size") fileSize: Long
    ): Call<CheckResumeResponse>

    /**
     * 上传视频信息（完成后回调）
     */
    @POST("videos/upload")
    @Multipart
    fun uploadVideo(
        @Part("title") title: RequestBody,
        @Part("description") description: RequestBody,
        @Part("tags") tags: RequestBody,
        @Part("privacy") privacy: RequestBody,
        @Part("duration") duration: RequestBody,
        @Part("width") width: RequestBody,
        @Part("height") height: RequestBody,
        @Part("fps") fps: RequestBody,
        @Part("bitrate") bitrate: RequestBody,
        @Part("format") format: RequestBody,
        @Part video: MultipartBody.Part,
        @Part cover: MultipartBody.Part?
    ): Call<VideoUploadResponse>

    /**
     * 获取视频列表
     */
    @GET("videos")
    fun getVideos(
        @Query("type") type: String = "recommend",
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10
    ): Call<VideosResponse>

    /**
     * 获取视频详情
     */
    @GET("videos/{video_id}")
    fun getVideoDetail(@Path("video_id") videoId: Long): Call<VideoDetailResponse>

    /**
     * 删除视频
     */
    @DELETE("videos/{video_id}")
    fun deleteVideo(@Path("video_id") videoId: Long): Call<BaseResponse>

    /**
     * 获取用户视频列表
     */
    @GET("users/{user_id}/videos")
    fun getUserVideos(
        @Path("user_id") userId: Long,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10
    ): Call<VideosResponse>

    /**
     * 记录观看行为
     */
    @POST("videos/{video_id}/watch")
    fun recordWatch(
        @Path("video_id") videoId: Long,
        @Body request: WatchRequest
    ): Call<BaseResponse>

    /**
     * 点赞视频
     */
    @POST("videos/{video_id}/like")
    fun likeVideo(
        @Path("video_id") videoId: Long,
        @Body request: LikeRequest
    ): Call<LikeResponseV2>

    /**
     * 获取推荐视频
     */
    @GET("recommend/feed")
    fun getRecommendVideos(
        @Query("user_id") userId: Long? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10
    ): Call<RecommendVideosResponse>
}

/**
 * 上传凭证响应
 */
data class UploadTokenResponse(
    val code: Int,
    val message: String,
    val data: UploadTokenData?
)

data class UploadTokenData(
    val upload_url: String,
    val token: String,
    val oss_bucket: String,
    val oss_endpoint: String
)

/**
 * 视频列表响应
 */
data class VideosResponse(
    val code: Int,
    val message: String,
    val data: VideosData?
)

data class VideosData(
    val videos: List<VideoInfo>,
    val total: Long,
    val page: Int,
    val page_size: Int,
    val has_more: Boolean
)

/**
 * 视频详情响应
 */
data class VideoDetailResponse(
    val code: Int,
    val message: String,
    val data: VideoDetailData?
)

data class VideoDetailData(
    val video_id: Long,
    val title: String,
    val description: String,
    val cover: String,
    val video_url: String,
    val duration: Int,
    val view_count: Long,
    val like_count: Long,
    val comment_count: Long,
    val is_liked: Boolean,
    val author: VideoAuthor,
    val tags: List<String>?
)

data class VideoAuthor(
    val user_id: Long,
    val username: String,
    val nickname: String,
    val avatar: String,
    val is_followed: Boolean
)

/**
 * 视频信息
 */
data class VideoInfo(
    val video_id: Long,
    val title: String,
    val cover: String,
    val video_url: String,
    val duration: Long,
    val view_count: Long,
    val like_count: Long,
    val comment_count: Long,
    val author: VideoAuthor?
)

/**
 * 推荐视频响应
 */
data class RecommendVideosResponse(
    val code: Int,
    val message: String,
    val data: RecommendVideosData?
)

data class RecommendVideosData(
    val videos: List<VideoInfo>,
    val total: Long,
    val page: Int,
    val has_more: Boolean
)

/**
 * 基础响应
 */
data class BaseResponse(
    val code: Int,
    val message: String
)

/**
 * 观看请求
 */
data class WatchRequest(
    val watch_time: Int,
    val is_completed: Boolean
)

/**
 * 点赞请求
 */
data class LikeRequest(
    val action: Int  // 1-点赞，0-取消点赞
)

/**
 * 点赞响应 - Kotlin Spring后端格式
 */
data class LikeResponseV2(
    val code: Int,
    val message: String,
    val data: LikeData?
)

data class LikeData(
    val video_id: Long,
    val like_count: Long,
    val is_liked: Boolean
)

/**
 * 视频上传请求
 */
data class VideoUploadRequest(
    val title: String,
    val description: String,
    val tags: List<String>,
    val privacy: Int = 0,
    val cover: String? = null,
    val videoUrl: String? = null,
    val duration: Long = 0,
    val size: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val bitrate: Long = 0,
    val format: String = "mp4"
)

/**
 * 视频上传响应
 */
data class VideoUploadResponse(
    val code: Int,
    val message: String,
    val data: VideoUploadData?
)

data class VideoUploadData(
    val video_id: Long?,
    val upload_url: String?,
    val status: Int?,
    val missing_chunks: List<Int>?  // 缺少的分片列表
)

/**
 * 标签列表响应
 */
data class TagsResponse(
    val code: Int,
    val message: String,
    val data: TagsData?
)

data class TagsData(
    val tags: List<String>
)

/**
 * 初始化上传响应
 */
data class InitUploadResponse(
    val code: Int,
    val message: String,
    val data: InitUploadData?
)

data class InitUploadData(
    val upload_id: String,
    val chunk_size: Int
)

/**
 * 分片上传响应
 */
data class ChunkUploadResponse(
    val code: Int,
    val message: String,
    val data: ChunkUploadData?
)

data class ChunkUploadData(
    val chunk_index: Int,
    val uploaded: Boolean
)

/**
 * 已上传分片列表响应
 */
data class UploadedChunksResponse(
    val code: Int,
    val message: String,
    val data: UploadedChunksData?
)

data class UploadedChunksData(
    val upload_id: String,
    val uploaded_chunks: List<Int>
)

/**
 * 检查是否可以恢复上传响应
 */
data class CheckResumeResponse(
    val code: Int,
    val message: String,
    val data: CheckResumeData?
)

data class CheckResumeData(
    val upload_id: String?,
    val uploaded_chunks: List<Int>?,
    val file_size: Long? = null,
    val total_chunks: Int? = null
)
