package com.tiktok.ai.repository

import com.tiktok.ai.entity.AiChatSession
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.List

/**
 * AI聊天会话仓库
 */
@Repository
interface AiChatSessionRepository : JpaRepository<AiChatSession, Long> {
    /**
     * 根据用户ID获取所有会话，按更新时间倒序
     */
    fun findByUserIdOrderByUpdatedAtDesc(userId: Long): List<AiChatSession>
}
