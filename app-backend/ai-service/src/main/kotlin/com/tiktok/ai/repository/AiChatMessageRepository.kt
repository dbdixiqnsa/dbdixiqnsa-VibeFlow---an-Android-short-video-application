package com.tiktok.ai.repository

import com.tiktok.ai.entity.AiChatMessage
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.List

/**
 * AI聊天消息仓库
 */
@Repository
interface AiChatMessageRepository : JpaRepository<AiChatMessage, Long> {
    /**
     * 根据会话ID获取所有消息，按创建时间升序
     */
    fun findBySessionIdOrderByCreatedAtAsc(sessionId: Long): List<AiChatMessage>

    /**
     * 根据会话ID删除所有消息
     */
    fun deleteBySessionId(sessionId: Long)
}
