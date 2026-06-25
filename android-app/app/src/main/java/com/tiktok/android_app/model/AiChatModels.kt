package com.tiktok.android_app.model

import com.google.gson.annotations.SerializedName

/**
 * AI 聊天展示用的数据模型
 * 与后端 Message 区分，用于 UI 展示层
 */
sealed class AiChatItem {
    abstract val id: Long
    abstract val timestamp: String
}

/**
 * 用户发送的消息
 */
data class UserChatItem(
    override val id: Long,
    override val timestamp: String,
    val content: String
) : AiChatItem()

/**
 * AI 助手回复的消息
 */
data class AssistantChatItem(
    override val id: Long,
    override val timestamp: String,
    val content: String,
    val products: List<ProductCard> = emptyList(),
    val stores: List<StoreCard> = emptyList()
) : AiChatItem()

/**
 * 商品卡片数据（用于 UI 展示）
 */
data class ProductCard(
    @SerializedName("id")
    val id: Long = 0,
    @SerializedName("title")
    val title: String,
    @SerializedName("subtitle")
    val subtitle: String? = null,
    @SerializedName("price")
    val price: String,
    @SerializedName("sales")
    val sales: String = "0",
    @SerializedName("rating")
    val rating: String = "0.0",
    @SerializedName("storeName")
    val storeName: String,
    @SerializedName("storeId")
    val storeId: Long = 0,
    @SerializedName("imageUrl")
    val imageUrl: String? = null,
    // 商品是否可用（默认 true，商品不存在或下架时为 false）
    val isAvailable: Boolean = true
)

/**
 * 商家卡片数据（用于 UI 展示）
 */
data class StoreCard(
    @SerializedName("id")
    val id: Long = 0,
    @SerializedName("name")
    val name: String,
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("logoUrl")
    val logoUrl: String? = null
)

/**
 * 后端 API 响应 - AI 聊天响应（带结构化数据）
 */
data class AiChatResponse(
    @SerializedName("data")
    val content: String,
    @SerializedName("products")
    val products: List<ProductCard>? = null,
    @SerializedName("stores")
    val stores: List<StoreCard>? = null
)
