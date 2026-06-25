package com.tiktok.ai.dto

/**
 * AI 聊天响应 DTO
 * 包含文本内容和可选的商品卡片数据
 */
data class AiChatResponseDto(
    val data: String,
    val sessionId: Long? = null,
    val products: List<ProductCardDto>? = null
)

/**
 * 商品卡片 DTO
 */
data class ProductCardDto(
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val price: String,
    val sales: String,
    val rating: String,
    val storeName: String,
    val storeId: Long,
    val imageUrl: String? = null
)
