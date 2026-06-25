package com.tiktok.chat.repository

import com.tiktok.chat.entity.ChatStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 聊天状态数据访问层
 */
@Repository
interface ChatStatusRepository : JpaRepository<ChatStatus, Long> {

    /**
     * 根据用户ID和其他用户ID查找聊天状态
     */
    fun findByUserIdAndOtherUserId(userId: Long, otherUserId: Long): ChatStatus?
}