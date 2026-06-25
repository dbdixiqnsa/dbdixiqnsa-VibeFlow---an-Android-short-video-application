package com.tiktok.ai.dto

import java.time.LocalDateTime

/**
 * AI聊天会话DTO
 */
data class ChatSessionDto(
    val id: Long,
    val userId: Long,
    val title: String,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)
