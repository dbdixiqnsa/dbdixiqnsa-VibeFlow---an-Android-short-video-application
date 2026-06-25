package com.tiktok.android_app.network

import com.tiktok.android_app.model.Message
import com.tiktok.android_app.model.MessagePageResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 消息页面API服务
 * 处理消息页面的好友列表和聊天记录相关接口
 */
interface MessagePageApiService {

    /**
     * 获取消息页面的完整数据
     * 包括用户关系和聊天记录
     */
    @GET("message-page/data/{userId}")
    suspend fun getMessagePageData(
        @Path("userId") userId: Long,
        @Query("limit") limit: Int = 15
    ): Response<ApiResponse<MessagePageResponse>>

    /**
     * 获取用户的关注列表
     */
    @GET("users/{userId}/following")
    suspend fun getFollowingUsers(
        @Path("userId") userId: Long,
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 20
    ): Response<ApiResponse<List<Long>>>

    /**
     * 获取用户的粉丝列表
     */
    @GET("users/{userId}/followers")
    suspend fun getFollowerUsers(
        @Path("userId") userId: Long,
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 20
    ): Response<ApiResponse<List<Long>>>

    /**
     * 获取用户的互关列表
     */
    @GET("users/{userId}/mutual-follows")
    suspend fun getMutualFollowUsers(@Path("userId") userId: Long): Response<ApiResponse<List<Long>>>

    /**
     * 获取用户的所有相关用户
     */
    @GET("users/{userId}/related-users")
    suspend fun getAllRelatedUsers(@Path("userId") userId: Long): Response<ApiResponse<Map<String, List<Long>>>>

    /**
     * 获取用户的所有对话
     */
    @GET("messages/conversations/{userId}")
    suspend fun getUserConversations(
        @Path("userId") userId: Long,
        @Query("limit") limit: Int = 15
    ): Response<ApiResponse<List<Message>>>

    /**
     * 确认聊天请求
     */
    @POST("message-page/confirm-chat")
    suspend fun confirmChat(
        @Query("userId") userId: Long,
        @Query("otherUserId") otherUserId: Long
    ): Response<ApiResponse<Any>>

    /**
     * 拒绝聊天请求
     */
    @POST("message-page/reject-chat")
    suspend fun rejectChat(
        @Query("userId") userId: Long,
        @Query("otherUserId") otherUserId: Long
    ): Response<ApiResponse<Any>>

    /**
     * 检查是否可以发送消息
     */
    @GET("message-page/can-send-message")
    suspend fun canSendMessage(
        @Query("senderId") senderId: Long,
        @Query("receiverId") receiverId: Long
    ): Response<ApiResponse<Boolean>>

    /**
     * 发送消息请求
     * 后端在收到请求时会根据聊天状态决定是否允许发送（例如：非互关用户允许发送一次）
     */
    @POST("messages/send")
    suspend fun sendMessage(
        @retrofit2.http.Body request: SendMessageRequest
    ): Response<ApiResponse<Message>>
}

/**
 * 发送消息请求体
 */
data class SendMessageRequest(
    val senderId: Long,
    val receiverId: Long,
    val content: String,
    val messageType: Int = 1
)