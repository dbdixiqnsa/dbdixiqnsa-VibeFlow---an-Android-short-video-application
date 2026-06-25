package com.tiktok.ai.dto

/**
 * AI聊天请求DTO
 */
data class ChatRequest(
    val sessionId: Long? = null,
    val message: String,
    val userId: Long
)
