package com.tiktok.chat.repository

import com.tiktok.chat.entity.ChatSession
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 聊天会话数据访问层
 */
@Repository
interface ChatSessionRepository : JpaRepository<ChatSession, Long> {

    /**
     * 根据用户ID查找会话
     */
    fun findByUser1IdOrUser2Id(user1Id: Long, user2Id: Long): List<ChatSession>

    /**
     * 根据用户ID查找活跃会话
     */
    fun findByUser1IdAndIsActiveOrUser2IdAndIsActive(
        user1Id: Long, isActive1: Boolean,
        user2Id: Long, isActive2: Boolean
    ): List<ChatSession>

    /**
     * 根据用户ID查找单个会话
     */
    fun findByUser1IdAndUser2Id(user1Id: Long, user2Id: Long): ChatSession?
}