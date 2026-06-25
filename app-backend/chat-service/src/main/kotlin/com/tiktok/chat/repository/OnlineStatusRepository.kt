package com.tiktok.chat.repository

import com.tiktok.chat.entity.OnlineStatus
import com.tiktok.chat.entity.OnlineStatusType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 在线状态数据访问层
 */
@Repository
interface OnlineStatusRepository : JpaRepository<OnlineStatus, Long> {

    /**
     * 根据用户ID查找在线状态
     */
    fun findByUserId(userId: Long): OnlineStatus?

    /**
     * 根据状态查找用户
     */
    fun findByStatus(status: OnlineStatusType): List<OnlineStatus>

    /**
     * 根据用户ID列表查找在线状态
     */
    fun findByUserIdInAndStatus(userIds: List<Long>, status: OnlineStatusType): List<OnlineStatus>
}