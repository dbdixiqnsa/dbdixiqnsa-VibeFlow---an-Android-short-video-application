package com.tiktok.chat.service

import com.tiktok.chat.repository.ChatSessionRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service

/**
 * 聊天会话服务
 */
@Service
open class ChatSessionService(
    private val chatSessionRepository: ChatSessionRepository
) {

    private val logger = LoggerFactory.getLogger(ChatSessionService::class.java)

    /**
     * 获取用户的聊天会话列表
     */
    fun getUserSessions(userId: Long, page: Int, size: Int): Map<String, Any> {
        val sessions = chatSessionRepository.findByUser1IdAndIsActiveOrUser2IdAndIsActive(
            userId, true, userId, true
        ).sortedByDescending { it.lastMessageTime }

        // 手动分页
        val startIndex = page * size
        val endIndex = minOf(startIndex + size, sessions.size)
        val pageSessions = if (startIndex < sessions.size) {
            sessions.subList(startIndex, endIndex)
        } else {
            emptyList()
        }

        val sessionData = pageSessions.map { session ->
            mapOf(
                "sessionId" to session.id,
                "otherUserId" to if (session.user1Id == userId) session.user2Id else session.user1Id,
                "lastMessageContent" to session.lastMessageContent,
                "lastMessageTime" to session.lastMessageTime,
                "unreadCount" to if (session.user1Id == userId) session.unreadCountUser1 else session.unreadCountUser2,
                "isActive" to session.isActive
            )
        }

        return mapOf(
            "sessions" to sessionData,
            "totalCount" to sessions.size.toLong(),
            "hasMore" to (endIndex < sessions.size),
            "currentPage" to page,
            "totalPages" to ((sessions.size + size - 1) / size)
        )
    }

    /**
     * 获取用户的总未读消息数
     */
    fun getTotalUnreadCount(userId: Long): Long {
        return chatSessionRepository.findByUser1IdAndIsActiveOrUser2IdAndIsActive(
            userId, true, userId, true
        ).sumOf { session ->
            if (session.user1Id == userId) session.unreadCountUser1 else session.unreadCountUser2
        }.toLong()
    }
}