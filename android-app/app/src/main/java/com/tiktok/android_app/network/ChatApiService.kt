package com.tiktok.android_app.network

import com.tiktok.android_app.model.Message
import retrofit2.Response
import retrofit2.http.*

/**
 * 聊天服务API接口
 */
interface ChatApiService {

    /**
     * 发送消息
     */
    @POST("chat/messages")
    suspend fun sendMessage(@Body request: SendMessageRequest): Response<ApiResponse<Message>>

    /**
     * 获取对话历史
     */
    @GET("chat/conversations/{userId1}/{userId2}")
    suspend fun getConversation(
        @Path("userId1") userId1: Long,
        @Path("userId2") userId2: Long,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiResponse<MessagesResponse>>

    /**
     * 标记消息已读
     */
    @POST("chat/messages/read")
    suspend fun markMessagesAsRead(@Body request: MarkMessagesAsReadRequest): Response<ApiResponse<Map<String, Any>>>

    /**
     * 获取未读消息
     */
    @GET("chat/messages/unread/{userId}")
    suspend fun getUnreadMessages(@Path("userId") userId: Long): Response<ApiResponse<List<Message>>>

    /**
     * 获取未读消息数量
     */
    @GET("chat/messages/unread/{userId}/count")
    suspend fun getUnreadMessageCount(@Path("userId") userId: Long): Response<ApiResponse<Map<String, Long>>>

    /**
     * 获取用户聊天会话列表
     */
    @GET("chat/sessions/{userId}")
    suspend fun getUserSessions(
        @Path("userId") userId: Long,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiResponse<Map<String, Any>>>

    /**
     * 获取在线状态
     */
    @GET("chat/online-status/{userId}")
    suspend fun getOnlineStatus(@Path("userId") userId: Long): Response<ApiResponse<Map<String, Any>>>

    /**
     * 获取在线用户统计
     */
    @GET("chat/online-stats")
    suspend fun getOnlineStats(): Response<ApiResponse<Map<String, Any>>>

    /**
     * 确认聊天请求
     */
    @POST("chat/chat/confirm/{userId}/{otherUserId}")
    suspend fun confirmChat(
        @Path("userId") userId: Long,
        @Path("otherUserId") otherUserId: Long
    ): Response<ApiResponse<String>>

    /**
     * 拒绝聊天请求
     */
    @POST("chat/chat/reject/{userId}/{otherUserId}")
    suspend fun rejectChat(
        @Path("userId") userId: Long,
        @Path("otherUserId") otherUserId: Long
    ): Response<ApiResponse<String>>

    /**
     * 拉黑用户
     */
    @POST("chat/chat/block/{userId}/{otherUserId}")
    suspend fun blockUser(
        @Path("userId") userId: Long,
        @Path("otherUserId") otherUserId: Long
    ): Response<ApiResponse<String>>

    /**
     * 批量获取聊天状态
     */
    @GET("chat/status/batch")
    suspend fun getChatStatusesBatch(
        @Query("userId") userId: Long,
        @Query("otherUserIds") otherUserIds: List<Long>
    ): Response<ApiResponse<Map<Long, Map<String, Any>>>>

    /**
     * 获取商家-用户会话的消息（移动端调用 chat-service）
     */
    @GET("chat/merchant/messages")
    suspend fun getMerchantMessages(@Query("userId") userId: Long,
                                    @Query("merchantUserId") merchantUserId: Long,
                                    @Query("limit") limit: Int = 50,
                                    @Query("offset") offset: Int = 0): Response<ApiResponse<List<Map<String, Any>>>>

    /**
     * 根据 storeId 查询店铺所属商家用户 user_id（用于移动端路由）
     */
    @GET("chat/store/{storeId}/owner")
    suspend fun getStoreOwner(@Path("storeId") storeId: Long): Response<ApiResponse<Map<String, Any>>>

    /**
     * 获取店铺详情（名称与 logo），用于聊天标题展示
     */
    @GET("chat/store/{storeId}")
    suspend fun getStoreDetails(@Path("storeId") storeId: Long): Response<ApiResponse<Map<String, Any>>>

    /**
     * 获取两个用户之间的未读消息数量
     */
    @GET("chat/unread-count/{userId}/{otherUserId}")
    suspend fun getUnreadCountBetweenUsers(@Path("userId") userId: Long, @Path("otherUserId") otherUserId: Long): Response<ApiResponse<Int>>

    /**
     * 获取商家->用户 的未读计数（merchant_messages）
     */
    @GET("chat/merchant/unread-count/{userId}/{merchantUserId}")
    suspend fun getMerchantUnreadCount(@Path("userId") userId: Long, @Path("merchantUserId") merchantUserId: Long): Response<ApiResponse<Int>>

    /**
     * 标记商家-用户会话中的消息为已读（仅作用于 merchant_messages 表）
     */
    @POST("chat/merchant/messages/read")
    suspend fun markMerchantMessagesAsRead(@Body request: MarkMessagesAsReadRequest): Response<ApiResponse<Map<String, Any>>>
}

/**
 * 标记消息已读请求
 */
data class MarkMessagesAsReadRequest(
    val userId: Long,
    val messageIds: List<Long>
)

/**
 * 消息列表响应
 */
data class MessagesResponse(
    val messages: List<Message>,
    val totalCount: Long,
    val hasMore: Boolean
)