package com.tiktok.ai.dto

import java.time.LocalDateTime

/**
 * AI聊天消息DTO
 */
data class ChatMessageDto(
    val id: Long,
    val sessionId: Long,
    val role: String,
    val content: String,
    val products: List<ProductCardDto>? = null,
    val createdAt: LocalDateTime
)
