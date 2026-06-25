package com.tiktok.android_app.network

import com.tiktok.android_app.model.AiChatMessageDto
import com.tiktok.android_app.model.AiChatSessionDto
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.model.UpdateSessionTitleRequest
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface AiApiService {

    /**
     * 发送消息（流式响应）
     */
    @POST("api/v1/ai/chat")
    @FormUrlEncoded
    @Streaming
    fun sendMessage(
        @Field("message") message: String,
        @Field("userId") userId: Long,
        @Field("sessionId") sessionId: Long?
    ): Response<ResponseBody>

    /**
     * 获取用户的会话列表
     */
    @GET("api/v1/ai/sessions")
    suspend fun getSessions(
        @Query("userId") userId: Long
    ): Response<ApiResponse<List<AiChatSessionDto>>>

    /**
     * 获取会话的历史消息
     */
    @GET("api/v1/ai/sessions/{sessionId}/messages")
    suspend fun getMessages(
        @Path("sessionId") sessionId: Long,
        @Query("userId") userId: Long
    ): Response<ApiResponse<List<AiChatMessageDto>>>

    /**
     * 删除会话
     */
    @DELETE("api/v1/ai/sessions/{sessionId}")
    suspend fun deleteSession(
        @Path("sessionId") sessionId: Long,
        @Query("userId") userId: Long
    ): Response<ApiResponse<Unit>>

    /**
     * 创建新会话
     */
    @POST("api/v1/ai/sessions")
    suspend fun createSession(
        @Query("userId") userId: Long
    ): Response<ApiResponse<AiChatSessionDto>>

    /**
     * 添加商品到购物车（AI 助手功能）
     */
    @POST("api/v1/ai/cart")
    suspend fun addToCart(
        @Body req: AddCartRequest
    ): Response<ApiResponse<Any>>

    /**
     * 获取用户购物车（AI 助手功能）
     */
    @GET("api/v1/ai/cart/{userId}")
    suspend fun getCart(
        @Path("userId") userId: Long
    ): Response<ApiResponse<Any>>

    /**
     * 更新会话标题
     */
    @PUT("api/v1/ai/sessions/{sessionId}/title")
    suspend fun updateSessionTitle(
        @Path("sessionId") sessionId: Long,
        @Query("userId") userId: Long,
        @Body request: UpdateSessionTitleRequest
    ): Response<ApiResponse<AiChatSessionDto>>
}
