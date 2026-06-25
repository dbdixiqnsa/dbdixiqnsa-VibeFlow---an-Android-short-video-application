package com.tiktok.android_app.network

import com.tiktok.android_app.model.FriendItem
import com.tiktok.android_app.model.ShareFriendDto
import com.tiktok.android_app.model.ShareLinkResponse
import com.tiktok.android_app.model.ShareRecord
import com.tiktok.android_app.model.ShareRequest
import com.tiktok.android_app.model.ShareResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 分享服务 API 接口
 */
interface ShareApiService {

    /**
     * 保存分享记录
     */
    @POST("shares")
    suspend fun saveShare(@Body request: ShareRequest): Response<ApiResponse<ShareResponse>>

    /**
     * 获取分享链接
     */
    @POST("shares/link")
    suspend fun getShareLink(@Body request: ShareRequest): Response<ApiResponse<ShareLinkResponse>>

    /**
     * 通过分享码获取视频信息
     */
    @GET("shares/video/{shareCode}")
    suspend fun getVideoByShareCode(
        @Path("shareCode") shareCode: String
    ): Response<ApiResponse<ShareRecord>>

    /**
     * 获取分享记录列表
     */
    @GET("shares")
    suspend fun getShareRecords(
        @Query("videoId") videoId: Long? = null,
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 20
    ): Response<ApiResponse<List<ShareRecord>>>

    /**
     * 获取可分享好友列表（单向关注+互关，排除黑名单）
     */
    @GET("shares/friends/{userId}")
    suspend fun getShareableFriends(
        @Path("userId") userId: Long
    ): Response<ApiResponse<List<ShareFriendDto>>>
}

/**
 * 好友服务 API 接口（用于获取可分享的好友列表）
 */
interface FriendApiService {

    /**
     * 获取当前用户的好友列表（关注的人）
     */
    @GET("users/following")
    suspend fun getFollowingList(
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 50
    ): Response<ApiResponse<List<FriendItem>>>

    /**
     * 获取用户的关注列表
     */
    @GET("users/{userId}/following")
    suspend fun getFollowingUsers(
        @Path("userId") userId: Long,
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 50
    ): Response<ApiResponse<List<FriendItem>>>

    /**
     * 获取互关好友列表
     */
    @GET("users/{userId}/mutual-follows")
    suspend fun getMutualFollowUsers(
        @Path("userId") userId: Long
    ): Response<ApiResponse<List<FriendItem>>>

    /**
     * 获取用户详情（批量）
     */
    @GET("users/batch")
    suspend fun getUsersBatch(
        @Query("userIds") userIds: String
    ): Response<ApiResponse<List<FriendItem>>>
}
