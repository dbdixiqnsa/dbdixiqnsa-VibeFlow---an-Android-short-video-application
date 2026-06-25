package com.tiktok.android_app.model

import com.google.gson.annotations.SerializedName

/**
 * 更新会话标题请求
 */
data class UpdateSessionTitleRequest(
    @SerializedName("title")
    val title: String
)

/**
 * AI 聊天消息 DTO（从后端API获取）
 */
data class AiChatMessageDto(
    @SerializedName("id")
    val id: Long,
    @SerializedName("sessionId")
    val sessionId: Long,
    @SerializedName("role")
    val role: String,
    @SerializedName("content")
    val content: String,
    @SerializedName("products")
    val products: List<ProductCard>? = null,
    @SerializedName("stores")
    val stores: List<StoreCard>? = null,
    @SerializedName("createdAt")
    val createdAt: String
)

/**
 * AI 聊天会话 DTO
 */
data class AiChatSessionDto(
    @SerializedName("id")
    val id: Long,
    @SerializedName("userId")
    val userId: Long,
    @SerializedName("title")
    val title: String,
    @SerializedName("createdAt")
    val createdAt: String,
    @SerializedName("updatedAt")
    val updatedAt: String
)

/**
 * AI 聊天完整响应 DTO（包含结构化数据）
 */
data class AiChatResponseDto(
    @SerializedName("data")
    val data: String,
    @SerializedName("products")
    val products: List<ProductCard>? = null,
    @SerializedName("stores")
    val stores: List<StoreCard>? = null
)
